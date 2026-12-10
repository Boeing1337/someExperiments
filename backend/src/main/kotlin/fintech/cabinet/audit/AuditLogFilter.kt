package fintech.cabinet.audit

import fintech.cabinet.db.entities.AuditLogEntity
import fintech.cabinet.db.repositories.AuditLogRepository
import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

private val log = KotlinLogging.logger {}

/**
 * Фильтр аудита: фиксирует чувствительные операции (POST, PUT, PATCH, DELETE на api-эндпоинтах)
 * в append-only таблице audit_log. Запись — fire-and-forget, не блокирует ответ.
 *
 * Требования ФЗ-152 (журнал доступа к ПД) и ФЗ-115 (идентификация операций).
 */
@Component
class AuditLogFilter(
    private val auditLogRepository: AuditLogRepository,
) : OncePerRequestFilter() {
    private val sensitiveMethods = setOf("POST", "PUT", "PATCH", "DELETE")
    private val sensitivePathPrefixes =
        listOf("/api/transfers", "/api/accounts", "/api/auth/login", "/api/auth/register", "/api/auth/otp/verify")

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        // Tomcat рециклит request/response по завершении цепочки: считываем всё
        // нужное ДО doFilter и ДО старта виртуального потока.
        val method = request.method
        val requestUri = request.requestURI
        val remoteAddr = request.remoteAddr
        val userAgent = request.getHeader("User-Agent")?.take(500)

        filterChain.doFilter(request, response)

        if (!sensitiveMethods.contains(method)) return
        if (sensitivePathPrefixes.none { requestUri.startsWith(it) }) return

        val auth: Authentication? = SecurityContextHolder.getContext()?.authentication
        val userId: UUID? = (auth?.principal as? Jwt)?.subject?.let { runCatching { UUID.fromString(it) }.getOrNull() }
        val status = response.status

        Thread.startVirtualThread {
            runCatching {
                auditLogRepository.save(
                    AuditLogEntity(
                        userId = userId,
                        action = "$method $requestUri",
                        entityType = "http_request",
                        ipAddress = remoteAddr,
                        userAgent = userAgent,
                        metadata = """{"status":$status}""",
                    ),
                )
            }.onFailure { log.error(it) { "Failed to write audit log" } }
        }
    }
}
