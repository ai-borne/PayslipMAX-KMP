package com.payslipmax.pdfparser.ui.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.ui.theme.AppStrings
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Characterization of the D6 fix: App.kt shows this screen with no onOpenStore, so "Get Official App" always opens one store URL.
 * Why: a sideloaded user must land on a listing that exists, i.e. the real applicationId (in.aiborne.payslipmax).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SideloadBlockedScreenTest {
    @OptIn(ExperimentalTestApi::class)
    private fun openedUrls(): List<String> {
        val opened = mutableListOf<String>()
        runComposeUiTest {
            val handler =
                object : UriHandler {
                    override fun openUri(uri: String) {
                        opened += uri
                    }
                }
            setContent { CompositionLocalProvider(LocalUriHandler provides handler) { SideloadBlockedScreen() } }
            onNodeWithText(AppStrings.sideloadGetOfficialAppButton).performClick()
        }
        return opened
    }

    @Test
    fun getOfficialAppOpensExactlyOneValidPlayListingUrl() {
        val urls = openedUrls()
        assertEquals(1, urls.size)
        assertTrue(urls.single().startsWith("https://play.google.com/store/apps/details?id="), urls.single())
    }

    @Test
    fun getOfficialAppTargetsTheRealApplicationId() {
        assertEquals("https://play.google.com/store/apps/details?id=in.aiborne.payslipmax", openedUrls().single())
    }
}
