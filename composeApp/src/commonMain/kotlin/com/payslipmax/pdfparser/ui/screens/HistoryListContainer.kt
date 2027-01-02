package com.payslipmax.pdfparser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.payslipmax.pdfparser.database.LedgerRecordEntity
import com.payslipmax.pdfparser.domain.ParsedPayslip
import com.payslipmax.pdfparser.ui.theme.AppDimensions

@Composable
internal fun HistoryListContainer(
    payslips: List<ParsedPayslip>,
    ledgerRecords: List<LedgerRecordEntity>,
    isLoading: Boolean,
    onPayslipClick: (ParsedPayslip) -> Unit,
    onLongPress: (ParsedPayslip) -> Unit,
    onSwipeDelete: (ParsedPayslip) -> Unit,
    onNavigateToInsights: () -> Unit,
    expandedYears: Set<Int>,
    onToggleYear: (Int) -> Unit,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(AppDimensions.PaddingMedium),
    ) {
        HistoryHeader()
        Spacer(modifier = Modifier.height(AppDimensions.SpacingLarge))

        HistoryActiveList(
            isLoading = isLoading,
            payslips = payslips,
            ledgerRecords = ledgerRecords,
            onPayslipClick = onPayslipClick,
            onLongPress = onLongPress,
            onSwipeDelete = onSwipeDelete,
            expandedYears = expandedYears,
            onToggleYear = onToggleYear,
            listState = listState,
        )
    }
}

@Composable
internal fun HistoryActiveList(
    isLoading: Boolean,
    payslips: List<ParsedPayslip>,
    ledgerRecords: List<LedgerRecordEntity>,
    onPayslipClick: (ParsedPayslip) -> Unit,
    onLongPress: (ParsedPayslip) -> Unit,
    onSwipeDelete: (ParsedPayslip) -> Unit,
    expandedYears: Set<Int>,
    onToggleYear: (Int) -> Unit,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    if (isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else if (payslips.isEmpty()) {
        EmptyHistoryView()
    } else {
        HistoryLazyList(
            payslips = payslips,
            ledgerRecords = ledgerRecords,
            onPayslipClick = onPayslipClick,
            onLongPress = onLongPress,
            onSwipeDelete = onSwipeDelete,
            expandedYears = expandedYears,
            onToggleYear = onToggleYear,
            listState = listState,
        )
    }
}
