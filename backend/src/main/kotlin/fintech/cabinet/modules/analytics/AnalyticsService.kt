package fintech.cabinet.modules.analytics

import fintech.cabinet.db.repositories.CategoryRepository
import fintech.cabinet.db.repositories.TransactionRepository
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

private val log = KotlinLogging.logger {}

data class SpendingByCategory(
    val categoryName: String,
    val totalSpent: BigDecimal,
    val count: Long,
    val percentage: Double,
)

data class SpendingReport(
    val total: BigDecimal,
    val categories: List<SpendingByCategory>,
)

@Service
class AnalyticsService(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
) {
    fun spendingByCategory(
        userId: UUID,
        from: Instant,
        to: Instant,
    ): SpendingReport {
        val rows = transactionRepository.spendingByCategory(userId, from, to)
        val spent = rows.map { it.getTotal() ?: BigDecimal.ZERO }
        val totalSum = spent.fold(BigDecimal.ZERO) { acc, v -> acc.add(v) }
        val categories =
            rows.mapIndexed { i, r ->
                SpendingByCategory(
                    categoryName = r.getCategoryName() ?: "Прочее",
                    totalSpent = spent[i],
                    count = r.getItemCount() ?: 0,
                    percentage =
                        if (totalSum > BigDecimal.ZERO) {
                            spent[i].toDouble() / totalSum.toDouble() * 100.0
                        } else {
                            0.0
                        },
                )
            }
        return SpendingReport(total = totalSum, categories = categories)
    }

    /**
     * Naive rule-based categorization (fallback for ML model in production).
     */
    fun categorize(description: String?): String {
        if (description.isNullOrBlank()) return "Прочее"
        val rules =
            listOf(
                Regex("(?i)(перекресток|магнит|пятерочка|ашан|продукт|супермаркет)") to "Продукты",
                Regex("(?i)(яндекс|такси|метро|автобус|транспорт|бензин|заправк)") to "Транспорт",
                Regex("(?i)(ресторан|кафе|кофе|пицц|бургер|вкусно)") to "Кафе и рестораны",
                Regex("(?i)(жкх|аренд|кварт|жиль|коммун)") to "Жильё",
                Regex("(?i)(аптек|клиник|больниц|врач|медицин|здоров)") to "Здоровье",
                Regex("(?i)(кино|театр|концерт|стади|развлекательн|игр)") to "Развлечения",
                Regex("(?i)(одежд|zara|h&m|спортмастер|обув)") to "Одежда",
                Regex("(?i)(мтс|билайн|мегафон|тел|связь|интернет|роутер)") to "Связь",
                Regex("(?i)(перевод|transfer|p2p)") to "Переводы",
            )
        for ((pattern, category) in rules) {
            if (pattern.containsMatchIn(description)) return category
        }
        return "Прочее"
    }

    fun categoryIdByName(name: String): UUID? = categoryRepository.findByName(name).map { it.id }.orElse(null)

    /**
     * CSV export (BOM for Excel).
     */
    fun exportCsv(rows: List<Map<String, Any?>>): String {
        if (rows.isEmpty()) return ""
        val headers = rows.first().keys.toList()
        val escape = { v: Any? ->
            val s = v?.toString() ?: ""
            if (s.contains(',') || s.contains('"') || s.contains('\n')) {
                "\"${s.replace("\"", "\"\"")}\""
            } else {
                s
            }
        }
        val lines = mutableListOf(headers.joinToString(","))
        rows.forEach { row -> lines += headers.joinToString(",") { escape(row[it]) } }
        return lines.joinToString("\n")
    }
}
