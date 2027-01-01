package com.payslipmax.pdfparser

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** On Android (docs/Plan/17 P7). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppStartsLockedTest : AppStartsLockedContract()
