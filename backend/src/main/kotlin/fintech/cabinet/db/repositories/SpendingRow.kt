package fintech.cabinet.db.repositories

import java.math.BigDecimal

/**
 * Projection row for spending by category.
 *
 * Алиасы в @Query (total/itemCount/categoryName) обязаны совпадать с геттерами:
 * иначе Spring Data вернёт null при маппинге Tuple.
 * Типы nullable: SUM/COUNT по пустой группе дают NULL.
 */
interface SpendingRow {
    fun getCategoryName(): String?

    fun getTotal(): BigDecimal?

    fun getItemCount(): Long?
}
