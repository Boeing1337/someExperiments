package fintech.cabinet.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Configuration
import java.time.Duration

/**
 * Настройки приложения, биндятся из application.yml.
 */
@Configuration
@ConfigurationProperties(prefix = "app")
class AppProperties {
    var cors: Cors = Cors()
    var rateLimit: RateLimit = RateLimit()
    var otp: Otp = Otp()
    var bcrypt: Bcrypt = Bcrypt()
    var sms: Sms = Sms()

    data class Cors(var allowedOrigins: List<String> = listOf("http://localhost:3000"))

    data class RateLimit(
        var windowMs: Long = 60_000,
        var maxRequests: Int = 100,
        var authWindowMs: Long = 900_000,
        var authMaxRequests: Int = 10,
    )

    data class Otp(
        var ttl: Duration = Duration.ofMinutes(5),
        var maxAttempts: Int = 3,
    )

    data class Bcrypt(var rounds: Int = 12)

    data class Sms(var apiKey: String = "", var sender: String = "FINTECH")
}

/**
 * Настройки JWT (HMAC-SHA256 для dev; RS256 для production).
 */
@Configuration
@ConfigurationProperties(prefix = "spring.security.oauth2.resourceserver.jwt")
class JwtProperties {
    var secretKey: String = ""
    var refreshSecretKey: String = ""
    var accessTtl: Duration = Duration.ofMinutes(15)
    var refreshTtl: Duration = Duration.ofDays(30)
}
