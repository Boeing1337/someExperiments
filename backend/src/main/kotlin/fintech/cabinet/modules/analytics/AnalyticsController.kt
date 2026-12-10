package fintech.cabinet.modules.analytics

import fintech.cabinet.modules.transfers.HistoryFilter
import fintech.cabinet.modules.transfers.TransfersService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Duration
import java.time.Instant
import java.util.UUID

@RestController
@RequestMapping("/api/analytics")
@Tag(name = "Analytics", description = "Аналитика расходов и экспорт выписки")
class AnalyticsController(
    private val analyticsService: AnalyticsService,
    private val transfersService: TransfersService,
) {
    @GetMapping("/spending")
    @Operation(summary = "Расходы по категориям за период")
    fun spending(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) from: Instant?,
        @RequestParam(required = false) to: Instant?,
    ): SpendingReport {
        val now = Instant.now()
        return analyticsService.spendingByCategory(
            UUID.fromString(jwt.subject),
            from ?: now.minus(Duration.ofDays(30)),
            to ?: now,
        )
    }

    @GetMapping("/export")
    @Operation(summary = "Экспорт выписки (CSV)")
    fun export(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) from: Instant?,
        @RequestParam(required = false) to: Instant?,
        @RequestParam(defaultValue = "csv") format: String,
        @RequestParam(defaultValue = "10000") limit: Int,
        response: HttpServletResponse,
    ) {
        if (format != "csv") {
            response.status = 501
            return
        }
        val userId = UUID.fromString(jwt.subject)
        // Отдельный путь без капа history в 200 записей: полный объём выписки
        val items = transfersService.historyForExport(userId, HistoryFilter(from = from, to = to, limit = limit, offset = 0))
        val rows =
            items.map { tx ->
                mapOf(
                    "id" to tx.id,
                    "type" to tx.type,
                    "amount" to tx.amount,
                    "currency" to tx.currency,
                    "counterparty_phone" to (tx.counterpartyPhone ?: ""),
                    "status" to tx.status,
                    "created_at" to tx.createdAt,
                    "description" to (tx.description ?: ""),
                )
            }
        val csv = analyticsService.exportCsv(rows)
        response.contentType = "text/csv; charset=utf-8"
        response.setHeader("Content-Disposition", "attachment; filename=\"statement.csv\"")
        response.outputStream.write("\uFEFF".toByteArray()) // BOM for Excel
        response.outputStream.write(csv.toByteArray())
        response.outputStream.flush()
    }
}
