package fintech.cabinet.modules.accounts

import fintech.cabinet.modules.accounts.AccountsService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/accounts")
@Tag(name = "Accounts", description = "CRUD счетов и кэшированные балансы (Redis)")
class AccountsController(
    private val accountsService: AccountsService,
) {

    @GetMapping
    @Operation(summary = "Список счетов текущего пользователя")
    fun list(@AuthenticationPrincipal jwt: Jwt): Map<String, Any> {
        val userId = UUID.fromString(jwt.subject)
        return mapOf("accounts" to accountsService.listForUser(userId))
    }

    @PostMapping
    @Operation(summary = "Создать новый счёт")
    fun create(
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody req: CreateAccountRequest,
    ): Map<String, Any> {
        val userId = UUID.fromString(jwt.subject)
        return mapOf("account" to accountsService.create(userId, req))
    }

    @GetMapping("/{id}/balance")
    @Operation(summary = "Баланс счёта (с кэшем Redis, TTL 5 сек)")
    fun balance(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID,
    ): BalanceDto = accountsService.getBalance(UUID.fromString(jwt.subject), id)
}
