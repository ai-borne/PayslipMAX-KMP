package com.payslipmax.pdfparser.subscription

/**
 * Single source of truth for the app's public store listings: the Friend Offer message and the rule card share caption both
 * print these, so a changed id is changed here once. Plain constants only; no regex, no platform code.
 */
object StoreListing {
    const val PLAY_HOST = "play.google.com"
    const val APP_STORE_HOST = "apps.apple.com"
    const val ANDROID_PACKAGE = "in.aiborne.payslipmax"
    const val APPLE_APP_ID = "6809181013"

    const val PLAY_URL = "https://$PLAY_HOST/store/apps/details?id=$ANDROID_PACKAGE"
    const val APP_STORE_URL = "https://$APP_STORE_HOST/app/id$APPLE_APP_ID"
}
