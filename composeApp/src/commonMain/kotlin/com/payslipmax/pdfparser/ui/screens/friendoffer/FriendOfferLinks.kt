package com.payslipmax.pdfparser.ui.screens.friendoffer

/** Finds the store link inside a shared message so the sheet preview can style it. Plain regex, no lookaround (Kotlin/Native safe). */
object FriendOfferLinks {
    private val url = Regex("https?://\\S+")

    fun urlRanges(message: String): List<IntRange> = url.findAll(message).map { it.range }.toList()
}
