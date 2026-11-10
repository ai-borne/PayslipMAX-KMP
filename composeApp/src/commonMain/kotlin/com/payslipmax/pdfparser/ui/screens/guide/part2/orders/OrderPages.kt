package com.payslipmax.pdfparser.ui.screens.guide.part2.orders

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.payslipmax.pdfparser.part2.domain.VaultPageRef
import com.payslipmax.pdfparser.ui.theme.AppDimensions
import com.payslipmax.pdfparser.ui.theme.OrderStrings

/** Reads one stored page and turns it into a picture; the bytes are zeroed by the repository once this returns. */
internal fun interface PageReader {
    suspend fun read(pageId: String): ImageBitmap?
}

/** The pages of one order, one under another, with the notes a share, a low-space or a capture can leave, and Add pages. Sits inside a panel. */
@Composable
internal fun PagesBody(
    state: OrderState,
    actions: OrderActions,
) {
    state.pages.forEachIndexed { index, page ->
        if (index > 0) HorizontalDivider()
        key(page.id) { PageRow(page, state.pages.size, actions) }
    }
    actions.shareMessage?.let { note -> Text(note, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    if (state.lowSpace) Text(OrderStrings.lowSpace(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    OrderNotices.of(state.capture)?.let { note -> Text(note, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    if (actions.canEdit) Button(onClick = actions.onAddPages, modifier = Modifier.fillMaxWidth()) { Text(OrderStrings.addPages) }
}

/** One page: shown only while the officer asks to see it, and dropped from memory when hidden. */
@Composable
private fun PageRow(
    ref: VaultPageRef,
    total: Int,
    actions: OrderActions,
) {
    var shown by remember(ref.id) { mutableStateOf(false) }
    var confirming by remember(ref.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall)) {
        Text(OrderStrings.page(ref.position + 1, total), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpacingSmall)) {
            TextButton(onClick = { shown = !shown }) { Text(if (shown) OrderStrings.hidePage else OrderStrings.showPage) }
            // Only the officer's own tap sends a page anywhere: the share sheet (gallery, Files, Drive) is theirs to choose from.
            actions.onSharePage?.let { share -> TextButton(onClick = { share(ref.id) }) { Text(OrderStrings.sharePage) } }
            // A delete, like Delete order: a lapsed officer may still view, delete and back up.
            TextButton(onClick = { confirming = true }) { Text(OrderStrings.deletePage) }
        }
        if (shown) PageImage(ref, actions)
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(OrderStrings.deletePage) },
            text = { Text(OrderStrings.deletePageBody) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    actions.onDeletePage(ref.id)
                }) { Text(OrderStrings.confirm) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(OrderStrings.cancel) } },
        )
    }
}

@Composable
private fun PageImage(
    ref: VaultPageRef,
    actions: OrderActions,
) {
    val image by produceState<ImageBitmap?>(null, ref.id) { value = actions.readPage.read(ref.id) }
    val bitmap = image
    if (bitmap == null) {
        Text(OrderStrings.pageUnreadable, style = MaterialTheme.typography.bodySmall)
    } else {
        Image(bitmap = bitmap, contentDescription = OrderStrings.pageNumber(ref.position + 1), contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth())
    }
}
