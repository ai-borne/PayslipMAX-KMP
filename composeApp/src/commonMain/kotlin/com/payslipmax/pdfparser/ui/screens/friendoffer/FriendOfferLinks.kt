package com.payslipmax.pdfparser.ui.screens.friendoffer

/** Finds the store link inside a shared message so the sheet preview can style it. Plain regex, no lookaround (Kotlin/Native safe). */
object FriendOfferLinks {
    private val url = Regex("https?://\\S+")

    fun urlRanges(message: String): List<IntRange> = url.findAll(message).map { it.range }.toList()

    /**
     * Preview-only copy of [message]: invisible break hints after `?` and `&` inside links, so a long store link wraps at its query
     * instead of mid-word. Sharing and copying use the original [message], never this.
     */
    fun previewText(message: String): String = url.replace(message) { m -> m.value.replace("?", "?$BREAK").replace("&", "&$BREAK") }

    private const val BREAK = "\u200B"
}
