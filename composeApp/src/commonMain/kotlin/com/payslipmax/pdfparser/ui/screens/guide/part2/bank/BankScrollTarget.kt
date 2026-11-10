package com.payslipmax.pdfparser.ui.screens.guide.part2.bank

import com.payslipmax.pdfparser.ui.screens.guide.part2.orders.VaultSize

/**
 * The index of [entryId]'s row in the Bank's list, or null while the list does not hold it yet. It counts the items [BankScreen] adds, in
 * the order it adds them (the actions panel, the lens and chips panel, the optional notes, then a heading per group before its rows), so it
 * must change with that function; `Part2AddLandsOnBankUiTest` fails when the two drift apart.
 */
internal fun bankRowIndex(
    state: BankUiState,
    canAdd: Boolean,
    entryId: String,
): Int? {
    if (!state.loaded || state.view.all == 0) return null
    var index = 2 // the actions panel, the lens and chips panel
    if (VaultSize.warning(state.vaultBytes) != null) index++
    if (!canAdd) index++ // the lapsed officer's note
    if (state.unreadable > 0) index++
    if (state.view.sections.isEmpty()) index++ // "nothing under this chip"
    state.view.sections.forEach { section ->
        index++ // the group heading
        section.rows.forEach { row ->
            if (row.entry.id == entryId) return index
            index++
        }
    }
    return null
}
