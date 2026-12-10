package fintech.cabinet.modules.auth

import fintech.cabinet.modules.auth.dto.LoginRequest
import fintech.cabinet.modules.auth.dto.OtpVerifyRequest
import fintech.cabinet.modules.auth.dto.RefreshRequest
import fintech.cabinet.modules.auth.dto.RegisterRequest
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "Регистрация, вход, 2FA, refresh token rotation")
class AuthController(
    private val authService: AuthService,
) {
    @PostMapping("/register")
    @Operation(summary = "Регистрация пользователя")
    fun register(
        @Valid @RequestBody req: RegisterRequest,
    ): ResponseEntity<Any> {
        val res = authService.register(req)
        return ResponseEntity.status(201).body(res)
    }

    @PostMapping("/login")
    @Operation(summary = "Вход (email + пароль)")
    fun login(
        @Valid @RequestBody req: LoginRequest,
    ): Any {
        return authService.login(req)
    }

    @PostMapping("/otp/verify")
    @Operation(summary = "Подтверждение OTP (2FA)")
    fun verifyOtp(
        @Valid @RequestBody req: OtpVerifyRequest,
    ): Any {
        return authService.verifyOtp(req)
    }

    @PostMapping("/refresh")
    @Operation(summary = "Обновление пары токенов (rotation)")
    fun refresh(
        @Valid @RequestBody req: RefreshRequest,
    ): Any {
        return authService.refresh(req.refreshToken)
    }
}
