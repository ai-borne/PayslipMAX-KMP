package com.payslipmax.pdfparser.testing

import com.payslipmax.pdfparser.database.*
import com.payslipmax.pdfparser.part2.data.Part2EntryEntity
import com.payslipmax.pdfparser.part2.data.Part2OrderEntity
import com.payslipmax.pdfparser.part2.data.Part2PageEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakePayslipDao(
    /** The Part II rows; pass the one a [com.payslipmax.pdfparser.part2.data.Part2Backup] reads so both see the same tables, as in Room. */
    val part2: FakePart2Dao = FakePart2Dao(),
) : PayslipDao {
    private val database = MutableStateFlow<Map<String, EncryptedPayslipEntity>>(emptyMap())
    private val pdfDatabase = MutableStateFlow<Map<String, PayslipPdfEntity>>(emptyMap())

    override suspend fun insertPayslip(payslip: EncryptedPayslipEntity) {
        database.value = database.value + (payslip.dateStr to payslip)
    }

    override suspend fun insertPayslips(payslips: List<EncryptedPayslipEntity>) {
        database.value = database.value + payslips.associateBy { it.dateStr }
    }

    /** When set, the payslip stream fails with it: a read that breaks, with whatever message the failure carries. */
    var failGetAllPayslipsWith: Exception? = null

    override fun getAllPayslips(): Flow<List<EncryptedPayslipEntity>> {
        failGetAllPayslipsWith?.let { failure -> return kotlinx.coroutines.flow.flow { throw failure } }
        return database.map {
            it.values.toList().sortedWith(
                compareBy<EncryptedPayslipEntity> { it.year }.thenBy { it.monthNum },
            )
        }
    }

    override suspend fun getPayslipByDate(dateStr: String): EncryptedPayslipEntity? {
        return database.value[dateStr]
    }

    override suspend fun deletePayslip(dateStr: String) {
        database.value = database.value - dateStr
    }

    /** When set, [clearAll] throws it: a delete that fails, with whatever message the failure carries. */
    var failClearAllWith: Exception? = null

    // Like the Room query it stands in for, this empties the payslip table only (PDFs have clearAllPdfs).
    override suspend fun clearAll() {
        failClearAllWith?.let { throw it }
        database.value = emptyMap()
    }

    private val correctionsDatabase = MutableStateFlow<Map<String, PayslipCorrectionEntity>>(emptyMap())

    override suspend fun insertCorrection(correction: PayslipCorrectionEntity) {
        correctionsDatabase.value = correctionsDatabase.value + (correction.dateStr to correction)
    }

    override fun getAllCorrections(): Flow<List<PayslipCorrectionEntity>> {
        return correctionsDatabase.map { it.values.toList() }
    }

    override suspend fun getCorrectionByDate(dateStr: String): PayslipCorrectionEntity? {
        return correctionsDatabase.value[dateStr]
    }

    override suspend fun deleteCorrection(dateStr: String) {
        correctionsDatabase.value = correctionsDatabase.value - dateStr
    }

    override suspend fun clearAllCorrections() {
        correctionsDatabase.value = emptyMap()
    }

    private val guideNotesDatabase = MutableStateFlow<Map<String, GuideNoteEntity>>(emptyMap())

    override suspend fun insertGuideNote(note: GuideNoteEntity) {
        guideNotesDatabase.value = guideNotesDatabase.value + (note.cardId to note)
    }

    override suspend fun insertGuideNotes(notes: List<GuideNoteEntity>) {
        guideNotesDatabase.value = guideNotesDatabase.value + notes.associateBy { it.cardId }
    }

    override fun getAllGuideNotes(): Flow<List<GuideNoteEntity>> = guideNotesDatabase.map { it.values.toList() }

    override suspend fun deleteGuideNote(cardId: String) {
        guideNotesDatabase.value = guideNotesDatabase.value - cardId
    }

    override suspend fun clearAllGuideNotes() {
        guideNotesDatabase.value = emptyMap()
    }

    // Part II bulk writes: PayslipDao's in Room, because a restore is one transaction; the rows themselves live in [part2].
    override suspend fun insertPart2Entries(rows: List<Part2EntryEntity>) = part2.putAll(rows, emptyList(), emptyList())

    override suspend fun insertPart2Orders(rows: List<Part2OrderEntity>) = part2.putAll(emptyList(), rows, emptyList())

    override suspend fun insertPart2Pages(rows: List<Part2PageEntity>) = part2.putAll(emptyList(), emptyList(), rows)

    override suspend fun clearAllPart2Entries() = part2.clearEntries()

    override suspend fun clearAllPart2Orders() = part2.clearOrders()

    override suspend fun clearAllPart2Pages() = part2.clearPages()

    override suspend fun insertPayslipPdf(pdf: PayslipPdfEntity) {
        pdfDatabase.value = pdfDatabase.value + (pdf.dateStr to pdf)
    }

    override suspend fun getPayslipPdfByDate(dateStr: String): PayslipPdfEntity? {
        return pdfDatabase.value[dateStr]
    }

    /** When set, [getAllPdfs] throws it: the first thing a re-parse reads. */
    var failGetAllPdfsWith: Exception? = null

    override suspend fun getAllPdfs(): List<PayslipPdfEntity> {
        failGetAllPdfsWith?.let { throw it }
        return pdfDatabase.value.values.toList()
    }

    override suspend fun countPdfs(dateStr: String): Int = if (dateStr in pdfDatabase.value) 1 else 0

    override suspend fun deletePayslipPdf(dateStr: String) {
        pdfDatabase.value = pdfDatabase.value - dateStr
    }

    override suspend fun clearAllPdfs() {
        pdfDatabase.value = emptyMap()
    }

    private val settingsDatabase = MutableStateFlow<com.payslipmax.pdfparser.database.AppSettingsEntity?>(null)

    override fun getSettingsFlow(): Flow<com.payslipmax.pdfparser.database.AppSettingsEntity?> {
        return settingsDatabase
    }

    override suspend fun getSettings(): com.payslipmax.pdfparser.database.AppSettingsEntity? {
        return settingsDatabase.value
    }

    /**
     * When this predicate returns true for the entity being written, [insertSettings] throws —
     * lets tests exercise fail-loud settings-write paths (e.g. only fail the sanitizing write).
     */
    var failInsertSettingsWhen: (com.payslipmax.pdfparser.database.AppSettingsEntity) -> Boolean = { false }

    override suspend fun insertSettings(settings: com.payslipmax.pdfparser.database.AppSettingsEntity) {
        if (failInsertSettingsWhen(settings)) throw RuntimeException("Simulated settings write failure")
        settingsDatabase.value = settings
    }

    override suspend fun clearSettings() {
        settingsDatabase.value = null
    }

    private val ledgerDatabase = MutableStateFlow<Map<String, LedgerRecordEntity>>(emptyMap())
    private val insightsDatabase = MutableStateFlow<Map<String, FinancialInsightEntity>>(emptyMap())
    private val draftsDatabase = MutableStateFlow<Map<String, RepresentationDraftEntity>>(emptyMap())

    override suspend fun insertLedgerRecord(record: LedgerRecordEntity) {
        ledgerDatabase.value = ledgerDatabase.value + (record.dateStr to record)
    }

    override suspend fun insertLedgerRecords(records: List<LedgerRecordEntity>) {
        ledgerDatabase.value = ledgerDatabase.value + records.associateBy { it.dateStr }
    }

    override fun getAllLedgerRecords(): Flow<List<LedgerRecordEntity>> {
        return ledgerDatabase.map {
            it.values.toList().sortedWith(
                compareBy<LedgerRecordEntity> { it.year }.thenBy { it.monthNum },
            )
        }
    }

    override suspend fun getLedgerRecordByDate(dateStr: String): LedgerRecordEntity? {
        return ledgerDatabase.value[dateStr]
    }

    override suspend fun deleteLedgerRecord(dateStr: String) {
        ledgerDatabase.value = ledgerDatabase.value - dateStr
    }

    override suspend fun clearAllLedgerRecords() {
        ledgerDatabase.value = emptyMap()
    }

    override suspend fun insertFinancialInsight(insight: FinancialInsightEntity) {
        insightsDatabase.value = insightsDatabase.value + (insight.id to insight)
    }

    override suspend fun insertFinancialInsights(insights: List<FinancialInsightEntity>) {
        insightsDatabase.value = insightsDatabase.value + insights.associateBy { it.id }
    }

    override fun getAllFinancialInsights(): Flow<List<FinancialInsightEntity>> {
        return insightsDatabase.map {
            it.values.toList().sortedByDescending { it.createdAt }
        }
    }

    override suspend fun getFinancialInsightsByMonth(monthStr: String): List<FinancialInsightEntity> {
        return insightsDatabase.value.values.filter { it.monthStr == monthStr }
    }

    override suspend fun deleteFinancialInsight(id: String) {
        insightsDatabase.value = insightsDatabase.value - id
    }

    override suspend fun deleteFinancialInsightsByMonth(monthStr: String) {
        insightsDatabase.value = insightsDatabase.value.filter { it.value.monthStr != monthStr }
    }

    override suspend fun clearAllFinancialInsights() {
        insightsDatabase.value = emptyMap()
    }

    override suspend fun insertRepresentationDraft(draft: RepresentationDraftEntity) {
        draftsDatabase.value = draftsDatabase.value + (draft.id to draft)
    }

    override fun getAllRepresentationDrafts(): Flow<List<RepresentationDraftEntity>> {
        return draftsDatabase.map {
            it.values.toList().sortedByDescending { it.createdAt }
        }
    }

    override suspend fun getRepresentationDraftById(id: String): RepresentationDraftEntity? {
        return draftsDatabase.value[id]
    }

    override suspend fun deleteRepresentationDraft(id: String) {
        draftsDatabase.value = draftsDatabase.value - id
    }

    override suspend fun clearAllRepresentationDrafts() {
        draftsDatabase.value = emptyMap()
    }

    private val dismissedDrafts = MutableStateFlow<Set<DismissedDraftEntity>>(emptySet())

    override suspend fun insertDismissedDraft(dismissed: DismissedDraftEntity) {
        dismissedDrafts.value = dismissedDrafts.value + dismissed
    }

    override suspend fun getAllDismissedDrafts(): List<DismissedDraftEntity> = dismissedDrafts.value.toList()

    override suspend fun deleteDismissedDraft(
        disputeMonth: String,
        disputeType: String,
    ) {
        dismissedDrafts.value = dismissedDrafts.value - DismissedDraftEntity(disputeMonth, disputeType)
    }

    override suspend fun clearAllDismissedDrafts() {
        dismissedDrafts.value = emptySet()
    }
}
