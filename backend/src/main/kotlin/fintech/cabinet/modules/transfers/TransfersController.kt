package fintech.cabinet.modules.transfers

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@RestController
@RequestMapping("/api/transfers")
@Tag(name = "Transfers", description = "Переводы между счетами и P2P по телефону (идемпотентные)")
class TransfersController(
    private val transfersService: TransfersService,
    private val userRepository: fintech.cabinet.db.repositories.UserRepository,
) {
    @GetMapping("/recipients")
    @Operation(summary = "Поиск получателей P2P по префиксу телефона (top-10, пустой prefix — первые 10)")
    fun recipients(
        @RequestParam(required = false, defaultValue = "") prefix: String,
    ): Map<String, Any> {
        val users =
            userRepository.findTop10ByPhoneStartingWithOrderByPhone(prefix)
                .map { mapOf("phone" to it.phone, "firstName" to it.firstName, "lastName" to it.lastName) }
        return mapOf("recipients" to users)
    }

    @PostMapping
    @Operation(summary = "Выполнить перевод (заголовок Idempotency-Key)")
    fun transfer(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestBody req: TransferRequest,
        @RequestHeader(value = "Idempotency-Key", required = false) idempotencyKey: String?,
    ): Map<String, Any> {
        val userId = UUID.fromString(jwt.subject)
        val result = transfersService.executeTransfer(userId, req, idempotencyKey)
        return mapOf("transfer" to result)
    }

    @GetMapping("/history")
    @Operation(summary = "История операций с фильтрами и пагинацией")
    fun history(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) from: Instant?,
        @RequestParam(required = false) to: Instant?,
        @RequestParam(required = false) minAmount: BigDecimal?,
        @RequestParam(required = false) maxAmount: BigDecimal?,
        @RequestParam(required = false) category: UUID?,
        @RequestParam(defaultValue = "50") limit: Int,
        @RequestParam(defaultValue = "0") offset: Int,
    ): HistoryPage {
        val userId = UUID.fromString(jwt.subject)
        val filter = HistoryFilter(from, to, minAmount, maxAmount, category, limit, offset)
        return transfersService.history(userId, filter)
    }
}
