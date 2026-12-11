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

    fun existsByEmailOrPhone(
        email: String,
        phone: String,
    ): Boolean

    /** Поиск получателей P2P по префиксу телефона; пустой префикс — первые 10. */
    fun findTop10ByPhoneStartingWithOrderByPhone(phone: String): List<UserEntity>
}

interface RefreshTokenRepository : JpaRepository<RefreshTokenEntity, UUID> {
    fun findByTokenHashAndRevokedAtIsNullAndExpiresAtAfter(
        tokenHash: String,
        now: Instant,
    ): Optional<RefreshTokenEntity>
}

interface OtpCodeRepository : JpaRepository<OtpCodeEntity, UUID> {
    @Query(
        """
        SELECT o FROM OtpCodeEntity o
        WHERE o.userId = :userId AND o.codeHash = :codeHash AND o.purpose = :purpose
        ORDER BY o.createdAt DESC
        LIMIT 1
    """,
    )
    fun findLast(
        @Param("userId") userId: UUID,
        @Param("codeHash") codeHash: String,
        @Param("purpose") purpose: String,
    ): Optional<OtpCodeEntity>

    @Query(
        """
        SELECT o FROM OtpCodeEntity o
        WHERE o.userId = :userId AND o.purpose = :purpose
        ORDER BY o.createdAt DESC
        LIMIT 1
    """,
    )
    fun findLastForUser(
        @Param("userId") userId: UUID,
        @Param("purpose") purpose: String,
    ): Optional<OtpCodeEntity>
}

interface AccountRepository : JpaRepository<AccountEntity, UUID> {
    fun findByUserIdAndStatusNotOrderByCreatedAtAsc(
        userId: UUID,
        status: String,
    ): List<AccountEntity>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AccountEntity a WHERE a.id = :id")
    fun findByIdForUpdate(
        @Param("id") id: UUID,
    ): Optional<AccountEntity>
}

interface TransactionRepository : JpaRepository<TransactionEntity, UUID> {
    fun findByIdempotencyKeyAndUserId(
        key: String,
        userId: UUID,
    ): Optional<TransactionEntity>

    @Query(
        value = """
        SELECT te.* FROM fintech.transactions te
        WHERE te.user_id = :userId
          AND (CAST(:from AS timestamptz) IS NULL OR te.created_at >= CAST(:from AS timestamptz))
          AND (CAST(:to AS timestamptz) IS NULL OR te.created_at < CAST(:to AS timestamptz))
          AND (CAST(:minAmount AS numeric) IS NULL OR te.amount >= CAST(:minAmount AS numeric))
          AND (CAST(:maxAmount AS numeric) IS NULL OR te.amount <= CAST(:maxAmount AS numeric))
          AND (CAST(:categoryId AS uuid) IS NULL OR te.category_id = CAST(:categoryId AS uuid))
        ORDER BY te.created_at DESC
    """,
        countQuery = """
        SELECT count(*) FROM fintech.transactions te
        WHERE te.user_id = :userId
          AND (CAST(:from AS timestamptz) IS NULL OR te.created_at >= CAST(:from AS timestamptz))
          AND (CAST(:to AS timestamptz) IS NULL OR te.created_at < CAST(:to AS timestamptz))
          AND (CAST(:minAmount AS numeric) IS NULL OR te.amount >= CAST(:minAmount AS numeric))
          AND (CAST(:maxAmount AS numeric) IS NULL OR te.amount <= CAST(:maxAmount AS numeric))
          AND (CAST(:categoryId AS uuid) IS NULL OR te.category_id = CAST(:categoryId AS uuid))
    """,
        nativeQuery = true,
    )
    fun search(
        @Param("userId") userId: UUID,
        @Param("from") from: Instant?,
        @Param("to") to: Instant?,
        @Param("minAmount") minAmount: java.math.BigDecimal?,
        @Param("maxAmount") maxAmount: java.math.BigDecimal?,
        @Param("categoryId") categoryId: UUID?,
        pageable: Pageable,
    ): Page<TransactionEntity>

    @Query(
        """
        SELECT COALESCE(SUM(t.amount), 0) AS total, COALESCE(COUNT(t), 0) AS itemCount, COALESCE(c.name, 'Прочее') AS categoryName
        FROM TransactionEntity t
        LEFT JOIN CategoryEntity c ON c.id = t.categoryId
        WHERE t.userId = :userId
          AND t.createdAt >= :from
          AND t.createdAt < :to
          AND t.type IN ('transfer','withdrawal','p2p')
        GROUP BY t.categoryId, c.name
        ORDER BY SUM(t.amount) DESC
    """,
    )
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
