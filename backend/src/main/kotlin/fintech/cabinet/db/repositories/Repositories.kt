package fintech.cabinet.db.repositories

import fintech.cabinet.db.entities.AccountEntity
import fintech.cabinet.db.entities.AuditLogEntity
import fintech.cabinet.db.entities.OtpCodeEntity
import fintech.cabinet.db.entities.RefreshTokenEntity
import fintech.cabinet.db.entities.TransactionEntity
import fintech.cabinet.db.entities.UserEntity
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.Optional
import java.util.UUID

interface UserRepository : JpaRepository<UserEntity, UUID> {
    fun findByEmail(email: String): Optional<UserEntity>
    fun findByPhone(phone: String): Optional<UserEntity>
    fun existsByEmailOrPhone(email: String, phone: String): Boolean
}

interface RefreshTokenRepository : JpaRepository<RefreshTokenEntity, UUID> {
    fun findByTokenHashAndRevokedAtIsNullAndExpiresAtAfter(
        tokenHash: String,
        now: Instant,
    ): Optional<RefreshTokenEntity>
}

interface OtpCodeRepository : JpaRepository<OtpCodeEntity, UUID> {
    @Query("""
        SELECT o FROM OtpCodeEntity o
        WHERE o.userId = :userId AND o.codeHash = :codeHash AND o.purpose = :purpose
        ORDER BY o.createdAt DESC
        LIMIT 1
    """)
    fun findLast(
        @Param("userId") userId: UUID,
        @Param("codeHash") codeHash: String,
        @Param("purpose") purpose: String,
    ): Optional<OtpCodeEntity>

    @Query("""
        SELECT o FROM OtpCodeEntity o
        WHERE o.userId = :userId AND o.purpose = :purpose
        ORDER BY o.createdAt DESC
        LIMIT 1
    """)
    fun findLastForUser(
        @Param("userId") userId: UUID,
        @Param("purpose") purpose: String,
    ): Optional<OtpCodeEntity>
}

interface AccountRepository : JpaRepository<AccountEntity, UUID> {
    fun findByUserIdAndStatusNotOrderByCreatedAtAsc(userId: UUID, status: String): List<AccountEntity>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AccountEntity a WHERE a.id = :id")
    fun findByIdForUpdate(@Param("id") id: UUID): Optional<AccountEntity>
}

interface TransactionRepository : JpaRepository<TransactionEntity, UUID> {
    fun findByIdempotencyKeyAndUserId(key: String, userId: UUID): Optional<TransactionEntity>

    @Query("""
        SELECT t FROM TransactionEntity t
        WHERE t.userId = :userId
          AND (:from IS NULL OR t.createdAt >= :from)
          AND (:to IS NULL OR t.createdAt < :to)
          AND (:minAmount IS NULL OR t.amount >= :minAmount)
          AND (:maxAmount IS NULL OR t.amount <= :maxAmount)
          AND (:categoryId IS NULL OR t.categoryId = :categoryId)
        ORDER BY t.createdAt DESC
    """)
    fun search(
        @Param("userId") userId: UUID,
        @Param("from") from: Instant?,
        @Param("to") to: Instant?,
        @Param("minAmount") minAmount: java.math.BigDecimal?,
        @Param("maxAmount") maxAmount: java.math.BigDecimal?,
        @Param("categoryId") categoryId: UUID?,
        pageable: Pageable,
    ): Page<TransactionEntity>

    @Query("""
        SELECT COALESCE(SUM(t.amount), 0), COALESCE(COUNT(t), 0), COALESCE(c.name, 'Прочее') AS categoryName
        FROM TransactionEntity t
        LEFT JOIN CategoryEntity c ON c.id = t.categoryId
        WHERE t.userId = :userId
          AND t.createdAt >= :from
          AND t.createdAt < :to
          AND t.type IN ('transfer','withdrawal','p2p')
        GROUP BY t.categoryId, c.name
        ORDER BY SUM(t.amount) DESC
    """)
    fun spendingByCategory(
        @Param("userId") userId: UUID,
        @Param("from") from: Instant,
        @Param("to") to: Instant,
    ): List<SpendingRow>
}

interface CategoryRepository : JpaRepository<fintech.cabinet.db.entities.CategoryEntity, UUID> {
    fun findByName(name: String): Optional<fintech.cabinet.db.entities.CategoryEntity>
}

interface AuditLogRepository : JpaRepository<AuditLogEntity, Long>
