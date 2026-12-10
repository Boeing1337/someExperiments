package fintech.cabinet.modules.transfers

import fintech.cabinet.common.BadRequestException
import fintech.cabinet.common.ConflictException
import fintech.cabinet.common.ForbiddenException
import fintech.cabinet.common.NotFoundException
import fintech.cabinet.config.RabbitConfig
import fintech.cabinet.db.entities.TransactionEntity
import fintech.cabinet.db.repositories.AccountRepository
import fintech.cabinet.db.repositories.TransactionRepository
import fintech.cabinet.db.repositories.UserRepository
import fintech.cabinet.modules.accounts.AccountsService
import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.persistence.OptimisticLockException
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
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

@Service
class TransfersService(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val userRepository: UserRepository,
    private val accountsService: AccountsService,
    private val rabbitTemplate: RabbitTemplate,
) {

    /**
     * Идемпотентный перевод.
     * - Header "Idempotency-Key" передаётся через TransferRequest.idempotencyKey.
     * - Оптимистичная блокировка через version в accounts.
     */
    @Transactional
    fun executeTransfer(userId: UUID, req: TransferRequest, idempotencyKey: String?): TransferResponse {
        if (req.amount <= BigDecimal.ZERO) {
            throw BadRequestException("invalid_amount", "Amount must be positive")
        }
        if (req.amount > BigDecimal(1_000_000)) {
            throw BadRequestException("limit_exceeded", "Amount exceeds per-transfer limit (1 000 000 RUB)")
        }
        if (req.toAccountId == null && req.counterpartyPhone == null) {
            throw BadRequestException("invalid_input", "Either toAccountId or counterpartyPhone must be provided")
        }

        // Idempotency check
        if (idempotencyKey != null) {
            val existingOpt = transactionRepository.findByIdempotencyKeyAndUserId(idempotencyKey, userId)
            if (existingOpt.isPresent) {
                val existing = existingOpt.get()
                return TransferResponse(
                    id = existing.id,
                    status = existing.status,
                    amount = existing.amount,
                    currency = existing.currency,
                    createdAt = existing.createdAt,
                )
            }
        }

        // Resolve counterparty for P2P
        var toAccountId: UUID? = req.toAccountId
        var counterpartyUserId: UUID? = null
        if (toAccountId == null && req.counterpartyPhone != null) {
            val counterparty = userRepository.findByPhone(req.counterpartyPhone)
                .orElseThrow { NotFoundException("counterparty", req.counterpartyPhone) }
            val counterpartyAccounts = accountRepository
                .findByUserIdAndStatusNotOrderByCreatedAtAsc(counterparty.id, "closed")
            val counterpartyAccount = counterpartyAccounts.firstOrNull { it.type == "debit" }
                ?: throw NotFoundException("counterparty_account")
            toAccountId = counterpartyAccount.id
            counterpartyUserId = counterparty.id
        }

        // Lock sender account
        val senderAccount = accountsService.getForUpdate(req.fromAccountId)
        if (senderAccount.userId != userId) {
            throw ForbiddenException("You do not own this account")
        }
        val recipientAccount = accountsService.getForUpdate(toAccountId!!)

        // Apply balance changes with optimistic lock
        runCatching {
            accountsService.adjustBalanceWithLock(req.fromAccountId, req.amount.negate(), senderAccount.version)
            accountsService.adjustBalanceWithLock(toAccountId, req.amount, recipientAccount.version)
        }.onFailure { ex ->
            if (ex is OptimisticLockException) {
                throw ConflictException("concurrent_modification", "Account was modified by another transaction. Retry.")
            }
            throw ex
        }

        // Record transaction
        val transaction = transactionRepository.save(
            TransactionEntity(
                fromAccountId = req.fromAccountId,
                toAccountId = toAccountId,
                userId = userId,
                type = if (req.counterpartyPhone != null) "p2p" else "transfer",
                amount = req.amount,
                currency = req.currency,
                description = req.description,
                counterpartyPhone = req.counterpartyPhone,
                status = "completed",
                idempotencyKey = idempotencyKey,
            ),
        )

        // Async notifications (fire-and-forget)
        sendNotification(userId, "push", "Перевод выполнен", "Списано ${req.amount} ${req.currency}${req.counterpartyPhone?.let { " → $it" } ?: ""}")
        counterpartyUserId?.let {
            sendNotification(it, "push", "Входящий перевод", "Получено ${req.amount} ${req.currency}")
        }

        return TransferResponse(
            id = transaction.id,
            status = transaction.status,
            amount = transaction.amount,
            currency = transaction.currency,
            createdAt = transaction.createdAt,
        )
    }

    @Transactional(readOnly = true)
    fun history(userId: UUID, filter: HistoryFilter): HistoryPage {
        val limit = minOf(filter.limit.coerceAtLeast(1), 200)
        val offset = filter.offset.coerceAtLeast(0)
        val pageable = PageRequest.of(offset / limit, limit, Sort.by(Sort.Direction.DESC, "createdAt"))
        val page = transactionRepository.search(
            userId = userId,
            from = filter.from,
            to = filter.to,
            minAmount = filter.minAmount,
            maxAmount = filter.maxAmount,
            categoryId = filter.categoryId,
            pageable = pageable,
        )
        return HistoryPage(
            items = page.content.map { it.toDto() },
            total = page.totalElements,
        )
    }

    private fun TransactionEntity.toDto() = TransactionDto(
        id, type, amount, currency, description, counterpartyPhone, status, createdAt,
    )

    private fun sendNotification(userId: UUID, channel: String, title: String, body: String) {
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
