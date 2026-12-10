package fintech.cabinet.common

import org.springframework.http.HttpStatus

/**
 * Доменное исключение с HTTP-статусом и кодом ошибки.
 */
open class AppException(
    val status: HttpStatus,
    val code: String,
    message: String,
    val details: Map<String, Any?> = emptyMap(),
) : RuntimeException(message)

class NotFoundException(entity: String, id: Any? = null) :
    AppException(HttpStatus.NOT_FOUND, "${entity.lowercase()}_not_found", if (id != null) "$entity not found: $id" else "$entity not found")

class ConflictException(code: String, message: String, details: Map<String, Any?> = emptyMap()) :
    AppException(HttpStatus.CONFLICT, code, message, details)

class BadRequestException(code: String, message: String, details: Map<String, Any?> = emptyMap()) :
    AppException(HttpStatus.BAD_REQUEST, code, message, details)

class UnauthorizedException(code: String, message: String) :
    AppException(HttpStatus.UNAUTHORIZED, code, message)

class ForbiddenException(message: String) :
    AppException(HttpStatus.FORBIDDEN, "forbidden", message)

class TooManyRequestsException(code: String, message: String) :
    AppException(HttpStatus.TOO_MANY_REQUESTS, code, message)
