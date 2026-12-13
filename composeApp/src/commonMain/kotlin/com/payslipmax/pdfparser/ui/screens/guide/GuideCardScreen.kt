package com.payslipmax.pdfparser.ui.screens.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.GuideStrings

/**
 * One rule card: breadcrumb and title, the answer with its trust chips, then the body sections (or the unlock panel in
 * the free preview), the user's own note, and a closing note that the card is guidance, not a sanction. [actions] (pin, share, copy cite)
 * and [notes] are null for a locked card. [imageShare] (plan 25) turns Share into the image preview sheet, and gives a locked card
 * a Share of its own (the lite image); null while the flag is off, so Share is then the claim note alone, as before.
 */
@Composable
internal fun GuideCardScreen(
    card: GuideCardContent,
    crumbs: List<GuideCrumb>,
    onCrumb: (path: List<GuideDestination>) -> Unit,
    onBack: () -> Unit,
    onUnlock: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
    actions: GuideCardActions? = null,
    onOpenCard: (cardId: String) -> Unit = {},
    notes: GuideNoteControls? = null,
    /** "Prepare this claim", for a card that leads to a TA/DA worksheet; null for every other card and while the flag is off. */
    prepareClaim: PrepareClaim? = null,
    imageShare: GuideImageShareOffer? = null,
) {
    // Local and unsaved: a history link (a new card), the lock screen or process death drops a half-open share.
    var previewing by remember(card.id) { mutableStateOf(false) }
    val openPreview = { previewing = true }
    Column(modifier = Modifier.fillMaxSize()) {
        GuideLevelHeader(crumbs, onCrumb, title = card.title, subtitle = null, onBack = onBack)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(AppDimensions.PaddingMedium),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingMedium),
        ) {
            item(key = "header") { GuideCardHeader(card) }
            if (card.history != GuideCardHistory.None || card.trust.replacedUntil != null) {
                item(key = "history") { GuideCardHistoryLinks(card, onOpenCard) }
            }
            if (actions != null) {
                item(key = "actions") { GuideCardActionRow(actions, onShare = if (imageShare != null) openPreview else actions.onShare) }
            } else if (imageShare != null) {
                item(key = "actions") { GuideShareButton(openPreview) }
            }
            prepareClaim?.let { item(key = "prepare-claim") { PrepareClaimButton(it) } }
            guideCardSections(card, onUnlock, actions?.onCopyCite)
            notes?.let { guideNoteItems(it) }
            item(key = "disclaimer") {
                Text(
                    GuideStrings.cardDisclaimer,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (previewing && imageShare != null) GuideShareSheet(imageShare, onDismiss = { previewing = false })
}
