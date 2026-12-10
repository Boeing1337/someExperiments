package fintech.cabinet.modules.transfers

import fintech.cabinet.common.BadRequestException
import fintech.cabinet.common.ConflictException
import fintech.cabinet.common.NotFoundException
import fintech.cabinet.common.OffsetPageRequest
import fintech.cabinet.config.RabbitConfig
import fintech.cabinet.db.entities.TransactionEntity
import fintech.cabinet.db.repositories.AccountRepository
import fintech.cabinet.db.repositories.TransactionRepository
import fintech.cabinet.db.repositories.UserRepository
import fintech.cabinet.modules.accounts.AccountsService
import fintech.cabinet.modules.analytics.AnalyticsService
import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.persistence.OptimisticLockException
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

private val log = KotlinLogging.logger {}

data class TransferRequest(
    val fromAccountId: UUID,
    val toAccountId: UUID? = null,
    val counterpartyPhone: String? = null,
    val amount: BigDecimal,
    val currency: String = "RUB",
    val description: String? = null,
)

data class TransferResponse(
    val id: UUID,
    val status: String,
    val amount: BigDecimal,
    val currency: String,
    val createdAt: Instant,
)

data class TransactionDto(
    val id: UUID,
    val type: String,
    val amount: BigDecimal,
    val currency: String,
    val description: String?,
    val counterpartyPhone: String?,
    val status: String,
    val createdAt: Instant,
)

data class HistoryFilter(
    val from: Instant? = null,
    val to: Instant? = null,
    val minAmount: BigDecimal? = null,
    val maxAmount: BigDecimal? = null,
    val categoryId: UUID? = null,
    val limit: Int = 50,
    val offset: Int = 0,
)

data class HistoryPage(
    val items: List<TransactionDto>,
    val total: Long,
)

/**
 * Идемпотентный перевод.
 * Транзакция открывается через TransactionTemplate: при конкурентном дубликате
 * (UNIQUE idx по (user_id, idempotency_key) на партициях) DataIntegrityViolation
 * откатывает второе списание целиком, а клиенту возвращается ранее созданная
 * транзакция.
 */
@Service
class TransfersService(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val userRepository: UserRepository,
    private val accountsService: AccountsService,
    private val analyticsService: AnalyticsService,
    private val rabbitTemplate: RabbitTemplate,
    private val transactionTemplate: TransactionTemplate,
) {
    fun executeTransfer(
        userId: UUID,
        req: TransferRequest,
        idempotencyKey: String?,
    ): TransferResponse {
        return try {
            transactionTemplate.execute {
                doExecuteTransfer(userId, req, idempotencyKey)
            } ?: throw ConflictException("transfer_failed", "Transfer execution returned no result")
        } catch (ex: DataIntegrityViolationException) {
            if (idempotencyKey == null) throw ex
            // Гонка: параллельный запрос с тем же ключом уже записал транзакцию
            transactionRepository.findByIdempotencyKeyAndUserId(idempotencyKey, userId)
                .map { it.toTransferResponse() }
                .orElseThrow {
                    ConflictException(
                        "idempotency_in_progress",
                        "A transaction with this idempotency key is being processed, retry shortly",
                    )
                }
        }
    }

    private fun doExecuteTransfer(
        userId: UUID,
        req: TransferRequest,
        idempotencyKey: String?,
    ): TransferResponse {
        if (req.amount <= BigDecimal.ZERO) {
            throw BadRequestException("invalid_amount", "Amount must be positive")
        }
        if (req.amount > BigDecimal(1_000_000)) {
            throw BadRequestException("limit_exceeded", "Amount exceeds per-transfer limit (1 000 000 RUB)")
        }
        if (req.toAccountId == null && req.counterpartyPhone == null) {
            throw BadRequestException("invalid_input", "Either toAccountId or counterpartyPhone must be provided")
        }

        // Idempotency check (fast path; конкурентные дубли ловит UNIQUE-индекс)
        if (idempotencyKey != null) {
            val existingOpt = transactionRepository.findByIdempotencyKeyAndUserId(idempotencyKey, userId)
            if (existingOpt.isPresent) {
                return existingOpt.get().toTransferResponse()
            }
        }

        // Resolve counterparty for P2P
        var resolvedToAccountId: UUID? = req.toAccountId
        var counterpartyUserId: UUID? = null
        if (resolvedToAccountId == null && req.counterpartyPhone != null) {
            val counterparty =
                userRepository.findByPhone(req.counterpartyPhone)
                    .orElseThrow { NotFoundException("counterparty", req.counterpartyPhone) }
            val counterpartyAccounts =
                accountRepository
                    .findByUserIdAndStatusNotOrderByCreatedAtAsc(counterparty.id, "closed")
            val counterpartyAccount =
                counterpartyAccounts.firstOrNull { it.type == "debit" }
                    ?: throw NotFoundException("counterparty_account")
            resolvedToAccountId = counterpartyAccount.id
            counterpartyUserId = counterparty.id
        }
        val toAccountId: UUID =
            resolvedToAccountId
                ?: throw BadRequestException("invalid_input", "Either toAccountId or counterpartyPhone must be provided")

        if (toAccountId == req.fromAccountId) {
            throw BadRequestException("invalid_account", "fromAccountId and toAccountId must be different accounts")
        }

        // Пессимистичные локи в детерминированном порядке по id —
        // устраняет дедлок встречных переводов A→B / B→A.
        val lockedAccounts =
            listOf(req.fromAccountId, toAccountId)
                .distinct()
                .sorted()
                .associateWith { accountsService.getForUpdate(it) }
        val senderAccount = lockedAccounts.getValue(req.fromAccountId)
        val recipientAccount = lockedAccounts.getValue(toAccountId)

        // Ownership: from-счёт и явно указанный to-счёт должны принадлежать юзеру
        // (P2P по телефону — целевой счёт контрагента, это легитимный cross-user путь).
        // Чужой счёт не отличаем от несуществующего — 404.
        if (senderAccount.userId != userId) {
            throw NotFoundException("Account", req.fromAccountId)
        }
        if (req.toAccountId != null && recipientAccount.userId != userId) {
            throw NotFoundException("Account", toAccountId)
        }

        // Валюты обоих счетов должны совпадать с валютой запроса
        if (senderAccount.currency != req.currency) {
            throw BadRequestException(
                "currency_mismatch",
                "Account ${req.fromAccountId} currency ${senderAccount.currency} does not match requested ${req.currency}",
            )
        }
        if (recipientAccount.currency != req.currency) {
            throw BadRequestException(
                "currency_mismatch",
                "Recipient account $toAccountId currency ${recipientAccount.currency} does not match requested ${req.currency}",
            )
        }

        // Apply balance changes (кэш балансов инвалидируется под ключ владельца)
        runCatching {
            accountsService.adjustBalanceWithLock(senderAccount.userId, req.fromAccountId, req.amount.negate(), senderAccount.version)
            accountsService.adjustBalanceWithLock(recipientAccount.userId, toAccountId, req.amount, recipientAccount.version)
        }.onFailure { ex ->
            if (ex is OptimisticLockException) {
                throw ConflictException("concurrent_modification", "Account was modified by another transaction. Retry.")
            }
            throw ex
        }

        // Категория для аналитики: правило по description/counterparty
        val categoryName =
            if (req.counterpartyPhone != null) {
                "Переводы"
            } else {
                analyticsService.categorize(req.description)
            }
        val categoryId = analyticsService.categoryIdByName(categoryName)

        // Record transaction (UNIQUE idx служит последним рубежом идемпотентности)
        val transaction =
            transactionRepository.save(
                TransactionEntity(
                    fromAccountId = req.fromAccountId,
                    toAccountId = toAccountId,
                    userId = userId,
                    type = if (req.counterpartyPhone != null) "p2p" else "transfer",
                    amount = req.amount,
                    currency = req.currency,
                    description = req.description,
                    categoryId = categoryId,
                    counterpartyPhone = req.counterpartyPhone,
                    status = "completed",
                    idempotencyKey = idempotencyKey,
                ),
            )

        // Async notifications (fire-and-forget)
        sendNotification(
            userId,
            "push",
            "Перевод выполнен",
            "Списано ${req.amount} ${req.currency}${req.counterpartyPhone?.let { " → $it" } ?: ""}",
        )
        counterpartyUserId?.let {
            sendNotification(it, "push", "Входящий перевод", "Получено ${req.amount} ${req.currency}")
        }

        return transaction.toTransferResponse()
    }

    @Transactional(readOnly = true)
    fun history(
        userId: UUID,
        filter: HistoryFilter,
    ): HistoryPage {
        val limit = minOf(filter.limit.coerceAtLeast(1), 200)
        val offset = filter.offset.coerceAtLeast(0)
        val page =
            transactionRepository.search(
                userId = userId,
                from = filter.from,
                to = filter.to,
                minAmount = filter.minAmount,
                maxAmount = filter.maxAmount,
                categoryId = filter.categoryId,
                pageable = OffsetPageRequest(offset.toLong(), limit, Sort.unsorted()),
            )
        return HistoryPage(
            items = page.content.map { it.toDto() },
            total = page.totalElements,
        )
    }

    /**
     * Выписка на экспорт: без капа history в 200 записей,
     * лимит берётся из параметров экспорта (по умолчанию 10000).
     */
    @Transactional(readOnly = true)
    fun historyForExport(
        userId: UUID,
        filter: HistoryFilter,
    ): List<TransactionDto> {
        val limit = filter.limit.coerceIn(1, 10_000)
        val offset = filter.offset.coerceAtLeast(0)
        val page =
            transactionRepository.search(
                userId = userId,
                from = filter.from,
                to = filter.to,
                minAmount = filter.minAmount,
                maxAmount = filter.maxAmount,
                categoryId = filter.categoryId,
                pageable = OffsetPageRequest(offset.toLong(), limit, Sort.unsorted()),
            )
        return page.content.map { it.toDto() }
    }

    private fun TransactionEntity.toTransferResponse() =
        TransferResponse(
            id = id,
            status = status,
            amount = amount,
            currency = currency,
            createdAt = createdAt,
        )

    private fun TransactionEntity.toDto() =
        TransactionDto(
            id,
            type,
            amount,
            currency,
            description,
            counterpartyPhone,
            status,
            createdAt,
        )

    private fun sendNotification(
        userId: UUID,
        channel: String,
        title: String,
        body: String,
    ) {
        runCatching {
            rabbitTemplate.convertAndSend(
                RabbitConfig.EXCHANGE,
                RabbitConfig.ROUTING_KEY,
                mapOf(
                    "userId" to userId.toString(),
                    "channel" to channel,
                    "title" to title,
                    "body" to body,
                ),
            )
        }.onFailure { log.warn { "Failed to publish notification: ${it.message}" } }
    }
}
