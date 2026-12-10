package fintech.cabinet.config

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.jwk.source.ImmutableSecret
import com.nimbusds.jose.proc.JWSVerificationKeySelector
import com.nimbusds.jose.proc.SecurityContext
import com.nimbusds.jwt.proc.DefaultJWTProcessor
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import javax.crypto.SecretKey

/**
 * Конфигурация JwtDecoder для HMAC-SHA256 (симметричный ключ).
 *
 * Spring Boot по умолчанию ожидает JWK Set URI или RSA public key.
 * Здесь мы явно создаём NimbusJwtDecoder с нашим симметричным ключом.
 */
@Configuration
class JwtDecoderConfig(
    private val jwtProperties: JwtProperties,
) {
    private val accessKey: SecretKey =
        javax.crypto.spec.SecretKeySpec(
            jwtProperties.secretKey.toByteArray(Charsets.UTF_8),
            "HmacSHA256",
        )

    @Bean
    fun jwtDecoder(): JwtDecoder {
        val secret: ImmutableSecret<SecurityContext> = ImmutableSecret(accessKey)
        val processor = DefaultJWTProcessor<SecurityContext>()
        processor.jwsKeySelector = JWSVerificationKeySelector(JWSAlgorithm.HS256, secret)
        return NimbusJwtDecoder(processor)
    }
}
