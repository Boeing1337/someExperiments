package fintech.cabinet.config

import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.Instant
import java.util.Date
import javax.crypto.SecretKey

/**
 * JWT utility: HS256 issue/verify for access and refresh tokens.
 *
 * For production, switch to RS256 with a JWK set served by an external IdP.
 */
@Component
class JwtUtil(
    private val jwtProperties: JwtProperties,
) {
    private val accessKey: SecretKey = Keys.hmacShaKeyFor(jwtProperties.secretKey.toByteArray())
    private val refreshKey: SecretKey = Keys.hmacShaKeyFor(jwtProperties.refreshSecretKey.toByteArray())

    data class TokenPair(
        val accessToken: String,
        val refreshToken: String,
        val expiresIn: Long,
    )

    data class Claims(
        val subject: String,
        val email: String,
        val phone: String,
    )

    /** Выпустить пару access + refresh tokens. */
    fun issue(
        userId: String,
        email: String,
        phone: String,
    ): TokenPair {
        val now = Instant.now()
        val accessExp = now.plus(jwtProperties.accessTtl)
        val refreshExp = now.plus(jwtProperties.refreshTtl)

        val access =
            Jwts.builder()
                .subject(userId)
                .claim("email", email)
                .claim("phone", phone)
                .issuedAt(Date.from(now))
                .expiration(Date.from(accessExp))
                .signWith(accessKey)
                .compact()

        val refresh =
            Jwts.builder()
                .subject(userId)
                .claim("email", email)
                .claim("phone", phone)
                .issuedAt(Date.from(now))
                .expiration(Date.from(refreshExp))
                .signWith(refreshKey)
                .compact()

        return TokenPair(access, refresh, jwtProperties.accessTtl.seconds)
    }

    fun parseAccess(token: String): Claims {
        val jws =
            Jwts.parser()
                .verifyWith(accessKey)
                .build()
                .parseSignedClaims(token)
        val payload = jws.payload
        return Claims(
            subject = payload.subject,
            email = payload.get("email", String::class.java),
            phone = payload.get("phone", String::class.java),
        )
    }

    fun parseRefresh(token: String): Claims {
        val jws =
            Jwts.parser()
                .verifyWith(refreshKey)
                .build()
                .parseSignedClaims(token)
        val payload = jws.payload
        return Claims(
            subject = payload.subject,
            email = payload.get("email", String::class.java),
            phone = payload.get("phone", String::class.java),
        )
    }

    fun refreshTtl(): Duration = jwtProperties.refreshTtl
}
