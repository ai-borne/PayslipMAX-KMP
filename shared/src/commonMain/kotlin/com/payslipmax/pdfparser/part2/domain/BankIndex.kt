package com.payslipmax.pdfparser.part2.domain

import com.payslipmax.pdfparser.guide.preclaim.CalendarDate
import com.payslipmax.pdfparser.guide.preclaim.DutyDays

/** The chips on the Bank list. [UNREGULARISED] lists the hospital admissions whose stay ended with no regularising entry (see [HospitalStays]). */
enum class BankFilter { ALL, NOT_ATTACHED, ATTACHED, UNREGULARISED }

/** How long an entry has waited, as numbers; the words are UI copy. */
sealed interface WaitingAge {
    data class Days(val count: Int) : WaitingAge

    data class Months(val count: Int) : WaitingAge

    data class YearsMonths(val years: Int, val months: Int) : WaitingAge
}

/** [orderNo] is the number of the attached order, null while waiting or when that order has no number typed yet. */
data class BankRow(val entry: BankEntry, val status: BankStatus, val age: WaitingAge?, val orderNo: String? = null)

data class BankYear(val year: Int, val rows: List<BankRow>)

/** The two groups of the Bank list: casualties still waiting for an order copy, then those attached to one. */
enum class BankSectionKind { WAITING, ATTACHED }

data class BankSection(val kind: BankSectionKind, val rows: List<BankRow>)

/** The list for one chip, plus the count behind each chip (always over the whole Bank). The stay counts default to 0 for older callers. */
data class BankView(
    val years: List<BankYear>,
    val all: Int,
    val notAttached: Int,
    val attached: Int,
    val unregularised: Int = 0,
    val timeBarred: Int = 0,
    val sections: List<BankSection> = emptyList(),
)

/**
 * The Bank list. [BankView.sections] is what the screen shows: waiting casualties (newest From first, each with its waiting age), then
 * attached ones by order number, newest on top. [BankView.years] keeps the newest-From-by-year view the printed index reads. Pure, with the
 * day passed in: nothing here reads a clock or stores anything.
 */
object BankIndex {
    private const val DAYS_ONLY_BELOW = 30
    private const val MONTHS_IN_YEAR = 12

    fun view(
        entries: List<BankEntry>,
        orderIds: Set<String>,
        filter: BankFilter,
        today: CalendarDate,
        orderNos: Map<String, String?> = emptyMap(),
    ): BankView {
        val rows = entries.map { BankRow(it, BankStatus.of(it, orderIds), null) }
        val waiting = rows.count { it.status == BankStatus.NOT_ATTACHED }
        val stays = HospitalStays.check(entries, today)
        val shown =
            rows
                .filter {
                    when (filter) {
                        BankFilter.ALL -> true
                        BankFilter.NOT_ATTACHED -> it.status == BankStatus.NOT_ATTACHED
                        BankFilter.ATTACHED -> it.status == BankStatus.ATTACHED
                        BankFilter.UNREGULARISED -> it.entry.id in stays.unregularised
                    }
                }
                .sortedWith(compareByDescending<BankRow> { DutyDays.dayNumber(it.entry.from) }.thenByDescending { it.entry.createdAt }.thenBy { it.entry.id })
                .map { if (it.status == BankStatus.NOT_ATTACHED) it.copy(age = ageOf(it.entry.from, today)) else it.copy(orderNo = it.entry.orderId?.let(orderNos::get)) }
        val years = shown.groupBy { it.entry.from.year }.map { (year, group) -> BankYear(year, group) }
        val sections = sectionsOf(shown)
        return BankView(years, rows.size, waiting, rows.size - waiting, stays.unregularised.size, stays.timeBarred.size, sections)
    }

    // [shown] is already newest-From first, and a stable sort keeps that order among the casualties of one order number.
    private fun sectionsOf(shown: List<BankRow>): List<BankSection> {
        val waiting = shown.filter { it.status == BankStatus.NOT_ATTACHED }
        val attached = shown.filter { it.status == BankStatus.ATTACHED }.sortedWith(compareBy(OrderNumberOrder) { it.orderNo })
        return listOfNotNull(
            waiting.takeIf { it.isNotEmpty() }?.let { BankSection(BankSectionKind.WAITING, it) },
            attached.takeIf { it.isNotEmpty() }?.let { BankSection(BankSectionKind.ATTACHED, it) },
        )
    }

    /** Days under 30, then whole calendar months, then years and months; null while the From date is still ahead. */
    fun ageOf(
        from: CalendarDate,
        today: CalendarDate,
    ): WaitingAge? {
        val days = DutyDays.dayNumber(today) - DutyDays.dayNumber(from)
        if (days < 0) return null
        if (days < DAYS_ONLY_BELOW) return WaitingAge.Days(days.toInt())
        val whole = (today.year - from.year) * MONTHS_IN_YEAR + (today.month - from.month) - if (today.day < from.day) 1 else 0
        val months = whole.coerceAtLeast(1)
        return if (months < MONTHS_IN_YEAR) WaitingAge.Months(months) else WaitingAge.YearsMonths(months / MONTHS_IN_YEAR, months % MONTHS_IN_YEAR)
    }
}
