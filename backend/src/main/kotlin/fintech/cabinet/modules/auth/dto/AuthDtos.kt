package fintech.cabinet.modules.auth.dto

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class RegisterRequest(
    @field:NotBlank @field:Email val email: String,
    @field:NotBlank @field:Pattern(regexp = "^\\+\\d{10,15}$", message = "Phone must be in international format") val phone: String,
    @field:NotBlank @field:Size(min = 8, max = 72)
    @field:Pattern(regexp = ".*[A-Z].*", message = "At least one uppercase letter required")
    @field:Pattern(regexp = ".*[a-z].*", message = "At least one lowercase letter required")
    @field:Pattern(regexp = ".*\\d.*", message = "At least one digit required")
    val password: String,
    @field:NotBlank @field:Size(max = 100) val firstName: String,
    @field:NotBlank @field:Size(max = 100) val lastName: String,
    @field:Size(max = 100) val middleName: String? = null,
)

data class LoginRequest(
    @field:NotBlank @field:Email val email: String,
    @field:NotBlank val password: String,
)

data class OtpVerifyRequest(
    val userId: java.util.UUID,
    @field:Pattern(regexp = "^\\d{6}$", message = "Code must be 6 digits") val code: String,
    val purpose: String = "login",
)

data class RefreshRequest(
    @field:NotBlank val refreshToken: String,
)

data class UserDto(val id: java.util.UUID, val email: String, val phone: String)

data class AuthResponse(
    val user: UserDto,
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Long,
)

data class OtpRequiredResponse(
    val otpRequired: Boolean = true,
    val userId: java.util.UUID,
    val message: String = "OTP code sent to your phone",
    /**
     * Демо-канал доставки: код прямо в теле ответа (SMS-шлюза в проекте нет).
     * Заполняется ТОЛЬКО при активном профиле development.
     */
    val devOtp: String? = null,
)
