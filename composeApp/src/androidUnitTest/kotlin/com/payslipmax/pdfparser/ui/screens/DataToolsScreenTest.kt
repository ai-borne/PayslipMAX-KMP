package com.payslipmax.pdfparser.ui.screens

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Wipe and re-parse in Settings, on Android (docs/Plan/17 P10). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataToolsScreenTest : DataToolsScreenContract()
