package fintech.cabinet.modules.auth

import fintech.cabinet.common.ConflictException
import fintech.cabinet.common.UnauthorizedException
import fintech.cabinet.config.AppProperties
import fintech.cabinet.config.JwtProperties
import fintech.cabinet.config.JwtUtil
import fintech.cabinet.db.entities.UserEntity
import fintech.cabinet.db.repositories.OtpCodeRepository
import fintech.cabinet.db.repositories.RefreshTokenRepository
import fintech.cabinet.db.repositories.UserRepository
import fintech.cabinet.modules.auth.dto.LoginRequest
import fintech.cabinet.modules.auth.dto.OtpRequiredResponse
import fintech.cabinet.modules.auth.dto.RegisterRequest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.springframework.core.env.StandardEnvironment
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import java.time.Duration
import java.util.Optional
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AuthServiceTest {
    private val userRepository: UserRepository = mock()
    private val otpCodeRepository: OtpCodeRepository = mock()
    private val otpAttemptService: OtpAttemptService = mock()
    private val refreshTokenRepository: RefreshTokenRepository = mock()
    private val passwordEncoder = BCryptPasswordEncoder(4)
    private val jwtProperties =
        JwtProperties().apply {
            secretKey = "test_access_secret_min_32_chars_long_dummy"
            refreshSecretKey = "test_refresh_secret_min_32_chars_long_dummy"
            accessTtl = Duration.ofMinutes(15)
            refreshTtl = Duration.ofDays(30)
        }
    private val jwtUtil = JwtUtil(jwtProperties)
    private val appProperties = AppProperties()

    private val service =
        AuthService(
            userRepository,
            otpCodeRepository,
            otpAttemptService,
            refreshTokenRepository,
            passwordEncoder,
            jwtUtil,
            appProperties,
            StandardEnvironment(),
        )

    @Test
    fun `register with existing email should throw ConflictException`() {
        whenever(userRepository.existsByEmailOrPhone(any(), any())).thenReturn(true)
        assertThrows<ConflictException> {
            service.register(
                RegisterRequest(
                    email = "test@example.com",
                    phone = "+79991234567",
                    password = "Test12345!",
                    firstName = "Ivan",
                    lastName = "Ivanov",
                ),
            )
        }
    }

    @Test
    fun `login with unknown email should throw UnauthorizedException`() {
        whenever(userRepository.findByEmail(any())).thenReturn(Optional.empty())
        assertThrows<UnauthorizedException> {
            service.login(LoginRequest("unknown@example.com", "Test12345!"))
        }
    }

    @Test
    fun `login with valid credentials but 2FA enabled should return OtpRequiredResponse`() {
        val user =
            UserEntity(
                email = "demo@example.com",
                phone = "+79991234567",
                passwordHash = passwordEncoder.encode("Test12345!"),
                firstName = "Demo",
                lastName = "User",
                twoFactorEnabled = true,
            )
        whenever(userRepository.findByEmail("demo@example.com")).thenReturn(Optional.of(user))
        whenever(userRepository.save(any())).thenReturn(user)
        val result = service.login(LoginRequest("demo@example.com", "Test12345!"))
        assertTrue(result is OtpRequiredResponse)
        assertEquals(user.id, result.userId)
    }

    @Test
    fun `JWT issue and parse access token`() {
        val userId = UUID.randomUUID()
        val tokens = jwtUtil.issue(userId.toString(), "user@example.com", "+79991234567")
        val claims = jwtUtil.parseAccess(tokens.accessToken)
        assertEquals(userId.toString(), claims.subject)
        assertEquals("user@example.com", claims.email)
    }
}
