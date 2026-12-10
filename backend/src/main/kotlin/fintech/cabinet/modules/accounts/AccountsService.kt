package fintech.cabinet.modules.accounts

import fintech.cabinet.common.NotFoundException
import fintech.cabinet.db.entities.AccountEntity
import fintech.cabinet.db.repositories.AccountRepository
import fintech.cabinet.db.repositories.UserRepository
import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.persistence.OptimisticLockException
import org.springframework.cache.annotation.CacheEvict
import org.springframework.cache.annotation.Cacheable
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.util.UUID

private val log = KotlinLogging.logger {}

data class AccountDto(
    val id: UUID,
    val name: String,
    val type: String,
    val currency: String,
    val balance: BigDecimal,
    val status: String,
)

data class BalanceDto(
    val accountId: UUID,
    val balance: BigDecimal,
    val currency: String,
    val cached: Boolean = false,
)

data class CreateAccountRequest(
    val name: String,
    // Тип счёта: debit, credit, savings
    val type: String,
    val currency: String = "RUB",
)

@Service
class AccountsService(
    private val accountRepository: AccountRepository,
    private val userRepository: UserRepository,
) {
    @Transactional(readOnly = true)
    fun listForUser(userId: UUID): List<AccountDto> =
        accountRepository
            .findByUserIdAndStatusNotOrderByCreatedAtAsc(userId, "closed")
            .map { it.toDto() }

    @Transactional
    fun create(
        userId: UUID,
        req: CreateAccountRequest,
    ): AccountDto {
        val saved =
            accountRepository.save(
                AccountEntity(
                    userId = userId,
                    name = req.name,
                    type = req.type,
                    currency = req.currency,
                ),
            )
        return saved.toDto()
    }

    @Cacheable(value = ["balances"], key = "#userId + ':' + #accountId")
    @Transactional(readOnly = true)
    fun getBalance(
        userId: UUID,
        accountId: UUID,
    ): BalanceDto {
        val account =
            accountRepository.findByIdOrNull(accountId)
                ?: throw NotFoundException("Account", accountId)
        // IDOR: чужой счёт не отличаем от несуществующего — 404
        if (account.userId != userId) throw NotFoundException("Account", accountId)
        return BalanceDto(accountId, account.balance, account.currency, cached = false)
    }

    /**
     * Internal: debit/credit account with pessimistic lock.
     * Used by transfers service.
     */
    @Transactional
    @CacheEvict(value = ["balances"], key = "#userId + ':' + #accountId")
    fun adjustBalanceWithLock(
        userId: UUID,
        accountId: UUID,
        delta: BigDecimal,
        expectedVersion: Int,
    ): BalanceAdjustmentResult {
        val account =
            accountRepository.findByIdForUpdate(accountId)
                .orElseThrow { NotFoundException("Account", accountId) }
        if (account.version != expectedVersion) {
            throw OptimisticLockException("Account version mismatch")
        }
        val newBalance = account.balance.add(delta)
        if (newBalance < BigDecimal.ZERO) {
            throw IllegalArgumentException("Insufficient funds on account $accountId")
        }
        account.balance = newBalance
        account.version = expectedVersion + 1
        account.updatedAt = java.time.Instant.now()
        accountRepository.save(account)
        log.debug { "Adjusted account=$accountId delta=$delta newBalance=$newBalance version=${account.version}" }
        return BalanceAdjustmentResult(newBalance, account.version)
    }

    data class BalanceAdjustmentResult(val newBalance: BigDecimal, val newVersion: Int)

    @Transactional(readOnly = true)
    fun getForUpdate(accountId: UUID): AccountEntity =
        accountRepository.findByIdForUpdate(accountId)
            .orElseThrow { NotFoundException("Account", accountId) }

    private fun AccountEntity.toDto() = AccountDto(id, name, type, currency, balance, status)
}
