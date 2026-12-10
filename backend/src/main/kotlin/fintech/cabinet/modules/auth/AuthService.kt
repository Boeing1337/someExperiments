package fintech.cabinet.modules.auth

import fintech.cabinet.common.BadRequestException
import fintech.cabinet.common.ConflictException
import fintech.cabinet.common.NotFoundException
import fintech.cabinet.common.TooManyRequestsException
import fintech.cabinet.common.UnauthorizedException
import fintech.cabinet.config.AppProperties
import fintech.cabinet.config.JwtUtil
import fintech.cabinet.db.entities.OtpCodeEntity
import fintech.cabinet.db.entities.RefreshTokenEntity
import fintech.cabinet.db.entities.UserEntity
import fintech.cabinet.db.repositories.OtpCodeRepository
import fintech.cabinet.db.repositories.RefreshTokenRepository
import fintech.cabinet.db.repositories.UserRepository
import fintech.cabinet.modules.auth.dto.AuthResponse
import fintech.cabinet.modules.auth.dto.LoginRequest
import fintech.cabinet.modules.auth.dto.OtpRequiredResponse
import fintech.cabinet.modules.auth.dto.OtpVerifyRequest
import fintech.cabinet.modules.auth.dto.RegisterRequest
import fintech.cabinet.modules.auth.dto.UserDto
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.core.env.Environment
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.UUID

private val log = KotlinLogging.logger {}

@Service
class AuthService(
    private val userRepository: UserRepository,
    private val otpCodeRepository: OtpCodeRepository,
    private val otpAttemptService: OtpAttemptService,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val passwordEncoder: PasswordEncoder,
    private val jwtUtil: JwtUtil,
    private val appProperties: AppProperties,
    private val environment: Environment,
) {
    companion object {
        /** OTP-purpose, для которых разрешено выдавать access/refresh токены. */
        private val TOKEN_ISSUING_PURPOSES = setOf("login")
    }

    /** Демо-канал OTP в теле ответа — только под development-профилем. */
    private val isDev
        get() = "development" in environment.activeProfiles

    @Transactional
    fun register(req: RegisterRequest): OtpRequiredResponse {
        if (userRepository.existsByEmailOrPhone(req.email.lowercase(), req.phone)) {
            throw ConflictException("already_exists", "User with this email or phone already exists")
        }
        val user =
            userRepository.save(
                UserEntity(
                    email = req.email.lowercase(),
                    phone = req.phone,
                    passwordHash = passwordEncoder.encode(req.password),
                    firstName = req.firstName,
                    lastName = req.lastName,
                    middleName = req.middleName,
                ),
            )
        val code = issueOtp(user.id, "login", user.phone)
        return OtpRequiredResponse(userId = user.id, devOtp = code.takeIf { isDev })
    }

    @Transactional
    fun login(req: LoginRequest): Any {
        val user =
            userRepository.findByEmail(req.email.lowercase())
                .orElseThrow {
                    // Constant-time: still hash a dummy password
                    passwordEncoder.encode(req.password)
                    UnauthorizedException("invalid_credentials", "Invalid email or password")
                }
        if (!passwordEncoder.matches(req.password, user.passwordHash)) {
            throw UnauthorizedException("invalid_credentials", "Invalid email or password")
        }
        if (!user.isActive) {
            throw UnauthorizedException("account_disabled", "Account is deactivated")
        }
        user.lastLoginAt = Instant.now()
        userRepository.save(user)

        if (user.twoFactorEnabled) {
            val code = issueOtp(user.id, "login", user.phone)
            return OtpRequiredResponse(userId = user.id, devOtp = code.takeIf { isDev })
        }
        return issueTokenPair(user)
    }

    @Transactional
    fun verifyOtp(req: OtpVerifyRequest): AuthResponse {
        // Токены выдаём только для login-purpose; прочие purpose (transaction/reset и т.п.) отклоняем.
        if (req.purpose !in TOKEN_ISSUING_PURPOSES) {
            throw BadRequestException("unsupported_purpose", "OTP purpose '${req.purpose}' is not allowed here")
        }
        val codeHash = sha256(req.code)
        val otp =
            otpCodeRepository.findLast(req.userId, codeHash, req.purpose)
                .orElseThrow {
                    otpAttemptService.incrementAttempts(req.userId, req.purpose)
                    BadRequestException("invalid_otp", "OTP code is invalid")
                }
        if (otp.usedAt != null) {
            throw BadRequestException("otp_already_used", "OTP code already used")
        }
        if (otp.attempts >= otp.maxAttempts) {
            throw TooManyRequestsException("otp_max_attempts", "Max attempts reached")
        }
        if (otp.expiresAt.isBefore(Instant.now())) {
            throw BadRequestException("otp_expired", "OTP code expired")
        }
        otp.usedAt = Instant.now()
        otpCodeRepository.save(otp)

        val user = userRepository.findById(req.userId).orElseThrow { NotFoundException("User") }
        user.isVerified = true
        userRepository.save(user)

        return issueTokenPair(user)
    }

    @Transactional
    fun refresh(refreshToken: String): AuthResponse {
        val claims =
            runCatching { jwtUtil.parseRefresh(refreshToken) }
                .getOrElse { throw UnauthorizedException("invalid_refresh_token", "Refresh token is invalid or expired") }
        val tokenHash = sha256(refreshToken)
        val stored =
            refreshTokenRepository.findByTokenHashAndRevokedAtIsNullAndExpiresAtAfter(
                tokenHash,
                Instant.now(),
            ).orElseThrow {
                UnauthorizedException("invalid_refresh_token", "Refresh token is invalid or already used")
            }
        // Revoke the old token (rotation)
        stored.revokedAt = Instant.now()
        refreshTokenRepository.save(stored)
        val user = userRepository.findById(UUID.fromString(claims.subject)).orElseThrow { NotFoundException("User") }
        return issueTokenPair(user)
    }

    /**
     * Выпустить пару токенов и ПЕРСИСТИТЬ refresh-токен (SHA-256 hash) в БД,
     * иначе /auth/refresh не найдёт его и будет всегда 401.
     */
    private fun issueTokenPair(user: UserEntity): AuthResponse {
        val tokens = jwtUtil.issue(user.id.toString(), user.email, user.phone)
        refreshTokenRepository.save(
            RefreshTokenEntity(
                userId = user.id,
                tokenHash = sha256(tokens.refreshToken),
                expiresAt = Instant.now().plus(jwtUtil.refreshTtl()),
            ),
        )
        return AuthResponse(
            user = UserDto(user.id, user.email, user.phone),
            accessToken = tokens.accessToken,
            refreshToken = tokens.refreshToken,
            expiresIn = tokens.expiresIn,
        )
    }

    /**
     * Issue 6-digit OTP, hash with SHA-256, persist; in dev mode — log the code.
     */
    fun issueOtp(
        userId: UUID,
        purpose: String,
        phone: String,
    ): String {
        // Честный 6-значный код: 100000..999999 (без ведущих нулей)
        val code = (SecureRandom().nextInt(900_000) + 100_000).toString()
        val codeHash = sha256(code)
        otpCodeRepository.save(
            OtpCodeEntity(
                userId = userId,
                codeHash = codeHash,
                purpose = purpose,
                expiresAt = Instant.now().plus(appProperties.otp.ttl),
                maxAttempts = appProperties.otp.maxAttempts,
            ),
        )
        log.info { "OTP issued purpose=$purpose userId=$userId" }
        // In production: send via SMS provider (configured via appProperties.sms).
        // Demo-канал получения OTP: grep-friendly строка, формат строго `OTP for <phone>: <code>`.
        log.info { "OTP for $phone: $code" }
        return code
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return Base64.getEncoder().encodeToString(bytes)
    }
}
