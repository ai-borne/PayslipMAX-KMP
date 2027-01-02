package com.payslipmax.pdfparser.repository

import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID

/** On iOS's file system (docs/Plan/17 P10). */
class PrivatePdfIosTest : PrivatePdfContract() {
    override fun newFolder(): String = "${NSTemporaryDirectory().trimEnd('/')}/private-pdf-${NSUUID().UUIDString}"
}
