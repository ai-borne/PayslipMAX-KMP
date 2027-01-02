package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.part2.data.AddedPage
import com.payslipmax.pdfparser.part2.data.Part2Bounds
import com.payslipmax.pdfparser.part2.data.Part2Repository
import com.payslipmax.pdfparser.part2.data.Part2WriteResult
import com.payslipmax.pdfparser.part2.data.StoredPart2
import com.payslipmax.pdfparser.part2.domain.BankEntry
import com.payslipmax.pdfparser.part2.domain.Part2Limits
import com.payslipmax.pdfparser.part2.domain.VaultOrder
import com.payslipmax.pdfparser.part2.domain.VaultPageRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * In-memory [Part2Repository] with the same caps as the Room one (they are `Part2Limits`'); nothing is encrypted. Run against the same
 * contract test as the Room repository, so the two cannot drift.
 */
class FakePart2Repository(
    private val vaultBytesMax: Long = Part2Limits.VAULT_BYTES_MAX,
) : Part2Repository {
    private var counter = 1
    private val entries = MutableStateFlow<Map<String, BankEntry>>(emptyMap())
    private val orders = MutableStateFlow<Map<String, VaultOrder>>(emptyMap())
    private val pages = MutableStateFlow<Map<String, Pair<VaultPageRef, ByteArray>>>(emptyMap())

    /** When set, [saveOrder] answers this and stores nothing, as a full device would. */
    var orderWriteResult: Part2WriteResult? = null

    /** Runs while an order is being saved, so a test can act in the middle of it. */
    var onSaveOrder: suspend () -> Unit = {}

    /** How many orders [observeOrders] reports as unreadable (on disk, never listed), as after the device key was lost. */
    var unreadableOrders = 0

    override fun observeEntries(): Flow<StoredPart2<BankEntry>> = entries.map { StoredPart2(it.values.sortedByDescending(BankEntry::updatedAt)) }

    override suspend fun entry(id: String): BankEntry? = entries.value[id]

    override suspend fun saveEntry(entry: BankEntry): Part2WriteResult {
        Part2Bounds.check(entry)?.let { return it }
        if (entry.id !in entries.value && entries.value.size >= Part2Limits.ENTRIES_MAX) return Part2WriteResult.TOO_MANY
        entries.value = entries.value + (entry.id to entry)
        return Part2WriteResult.SAVED
    }

    override suspend fun deleteEntry(id: String) {
        entries.value = entries.value - id
    }

    override fun observeOrders(): Flow<StoredPart2<VaultOrder>> = orders.map { StoredPart2(it.values.sortedByDescending(VaultOrder::updatedAt), unreadableOrders) }

    override suspend fun order(id: String): VaultOrder? = orders.value[id]

    override suspend fun saveOrder(order: VaultOrder): Part2WriteResult {
        onSaveOrder()
        orderWriteResult?.let { return it }
        Part2Bounds.check(order)?.let { return it }
        if (order.id !in orders.value && orders.value.size >= Part2Limits.ORDERS_MAX) return Part2WriteResult.TOO_MANY
        orders.value = orders.value + (order.id to order)
        return Part2WriteResult.SAVED
    }

    override suspend fun deleteOrder(id: String) {
        orders.value = orders.value - id
        pages.value = pages.value.filterValues { it.first.orderId != id }
    }

    override suspend fun pages(orderId: String): List<VaultPageRef> = pages.value.values.map { it.first }.filter { it.orderId == orderId }.sortedBy { it.position }

    override suspend fun addPage(
        orderId: String,
        jpeg: ByteArray,
    ): AddedPage {
        val held = pages(orderId)
        val result =
            when {
                jpeg.isEmpty() || jpeg.size > Part2Limits.PAGE_MAX_BYTES -> Part2WriteResult.TOO_LARGE
                orderId !in orders.value -> Part2WriteResult.NO_SUCH_ORDER
                held.size >= Part2Limits.PAGES_PER_ORDER_MAX -> Part2WriteResult.TOO_MANY
                vaultBytes() + jpeg.size > vaultBytesMax -> Part2WriteResult.VAULT_FULL
                else -> Part2WriteResult.SAVED
            }
        if (result != Part2WriteResult.SAVED) return AddedPage(result)
        val ref = VaultPageRef("page-${counter++}", orderId, (held.maxOfOrNull { it.position } ?: -1) + 1)
        pages.value = pages.value + (ref.id to Pair(ref, jpeg.copyOf()))
        return AddedPage(Part2WriteResult.SAVED, ref.id)
    }

    override suspend fun <T> readPage(
        pageId: String,
        use: (ByteArray) -> T,
    ): T? {
        val copy = pages.value[pageId]?.second?.copyOf() ?: return null
        return try {
            use(copy)
        } finally {
            copy.fill(0)
        }
    }

    override suspend fun deletePage(pageId: String) {
        pages.value = pages.value - pageId
    }

    override suspend fun vaultBytes(): Long = pages.value.values.sumOf { it.second.size.toLong() }

    override fun observeVaultBytes(): Flow<Long> = pages.map { rows -> rows.values.sumOf { it.second.size.toLong() } }
}
