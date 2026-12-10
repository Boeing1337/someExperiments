package fintech.cabinet.common

import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort

/**
 * Pageable с произвольным offset (не кратным pageSize).
 * PageRequest.of(pageIndex, size) режет неверно: offset=10, limit=50 давал элементы 0..49.
 * Здесь firstResult/maxResults запроса берутся непосредственно из offset/limit.
 */
class OffsetPageRequest(
    private val startOffset: Long,
    private val limit: Int,
    private val sortSpec: Sort = Sort.unsorted(),
) : Pageable {
    init {
        require(limit >= 1) { "Page size must be greater than 0" }
        require(startOffset >= 0) { "Offset must be non-negative" }
    }

    override fun getPageNumber(): Int = (startOffset / limit).toInt() + 1

    override fun getPageSize(): Int = limit

    override fun getOffset(): Long = startOffset

    override fun getSort(): Sort = sortSpec

    override fun next(): Pageable = OffsetPageRequest(startOffset + limit, limit, sortSpec)

    override fun previousOrFirst(): Pageable = if (startOffset > 0) OffsetPageRequest(startOffset - limit, limit, sortSpec) else first()

    override fun hasPrevious(): Boolean = startOffset > 0

    override fun first(): Pageable = OffsetPageRequest(0, limit, sortSpec)

    override fun withPage(pageNumber: Int): Pageable = OffsetPageRequest(pageNumber.toLong() * limit, limit, sortSpec)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OffsetPageRequest) return false
        return startOffset == other.startOffset && limit == other.limit && sortSpec == other.sortSpec
    }

    override fun hashCode(): Int {
        var result = startOffset.hashCode()
        result = 31 * result + limit
        result = 31 * result + sortSpec.hashCode()
        return result
    }

    override fun toString(): String = "OffsetPageRequest [offset=$startOffset, size=$limit, sort=$sortSpec]"
}
