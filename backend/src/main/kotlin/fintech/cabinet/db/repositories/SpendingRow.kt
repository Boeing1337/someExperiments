package fintech.cabinet.db.repositories

import java.math.BigDecimal

/**
 * Projection row for spending by category.
 */
interface SpendingRow {
    fun getCategoryName(): String
    fun getTotal(): BigDecimal
    fun getCount(): Long
}
