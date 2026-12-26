package com.yoshi0311.sharedledger.data.export

import com.yoshi0311.sharedledger.data.db.entity.CategoryEntity
import com.yoshi0311.sharedledger.data.db.entity.TransactionEntity
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** 구분이 없는 거래를 고를 때 쓰는 가짜 구분 번호 */
const val NO_CATEGORY = -1L

/**
 * 내보낼 거래를 고르는 조건. 기본값은 전부.
 * @param type null=지출·수입 모두, "expense", "income"
 * @param from,to 기간의 첫날·끝날 "yyyy-MM-dd"(그 날 포함). null 이면 그쪽은 제한 없음
 * @param categories 비어 있으면 모든 구분. 구분 없는 거래는 [NO_CATEGORY]
 */
data class ExportFilter(val type: String? = null, val from: String? = null, val to: String? = null, val categories: Set<Long> = emptySet()) {
    fun matches(t: TransactionEntity, day: String): Boolean =
        (type == null || t.type == type) &&
            (from == null || day >= from) && (to == null || day <= to) &&
            (categories.isEmpty() || (t.categoryId ?: NO_CATEGORY) in categories)
}

object LedgerExport {
    val HEADER = listOf("날짜", "시간", "종류", "구분", "금액", "내용")
    val WIDTHS = listOf(12, 8, 8, 14, 12, 40)

    /** 화면에 보이는 날짜와 같게 폰의 시간대로 날짜를 적는다 */
    fun dayFormat(zone: TimeZone = TimeZone.getDefault()) = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }

    fun rows(all: List<TransactionEntity>, categories: List<CategoryEntity>, filter: ExportFilter, zone: TimeZone = TimeZone.getDefault()): List<List<Any?>> {
        val fmt = dayFormat(zone)
        val names = categories.associate { it.id to it.name }
        return all.mapNotNull { t ->
            val day = fmt.format(t.date)
            if (!filter.matches(t, day)) null
            else listOf(day, t.time, if (t.type == "income") "수입" else "지출", t.categoryId?.let { names[it] }.orEmpty(), t.amount, t.description)
        }
    }
}
