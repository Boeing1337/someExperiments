package fintech.cabinet.audit

import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import fintech.cabinet.db.repositories.AuditLogRepository
import fintech.cabinet.db.entities.AuditLogEntity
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
    private val sensitivePathPrefixes = listOf("/api/transfers", "/api/accounts", "/api/auth/login", "/api/auth/register", "/api/auth/otp/verify")

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        filterChain.doFilter(request, response)
        if (!sensitiveMethods.contains(request.method)) return
        if (sensitivePathPrefixes.none { request.requestURI.startsWith(it) }) return

        val auth: Authentication? = SecurityContextHolder.getContext()?.authentication
        val userId: UUID? = (auth?.principal as? Jwt)?.subject?.let { runCatching { UUID.fromString(it) }.getOrNull() }

        Thread.startVirtualThread {
            runCatching {
                auditLogRepository.save(
                    AuditLogEntity(
                        userId = userId,
                        action = "${request.method} ${request.requestURI}",
                        entityType = "http_request",
                        ipAddress = request.remoteAddr,
                        userAgent = request.getHeader("User-Agent")?.take(500),
                        metadata = """{"status":${response.status}}""",
                    ),
                )
            }.onFailure { log.error(it) { "Failed to write audit log" } }
        }
    }
}
