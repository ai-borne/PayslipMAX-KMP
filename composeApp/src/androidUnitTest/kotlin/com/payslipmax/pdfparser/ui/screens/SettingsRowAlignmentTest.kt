package com.payslipmax.pdfparser.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.payslipmax.pdfparser.ui.theme.AppStrings
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

private const val ROW_TITLE = "plain row title"

/**
 * Rows in one settings card must read as one column: the premium status row used a bigger icon and its own padding, so its title
 * started further right than every other row's (seen on the iPhone, Account & Subscription).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsRowAlignmentTest {
    @Test
    fun premiumStatusTitleStartsWhereOtherRowTitlesStart() =
        runComposeUiTest {
            setContent {
                Column {
                    SettingsRow(icon = "✨", title = ROW_TITLE, subtitle = "sub")
                    PremiumSettingsCardContentRow(isPremiumEnabled = true, onUpgradePrompt = {})
                }
            }
            val plain = onNodeWithText(ROW_TITLE, useUnmergedTree = true).getBoundsInRoot().left
            val premium = onNodeWithText(AppStrings.settingsPremiumPlanActive, useUnmergedTree = true).getBoundsInRoot().left
            assertEquals(plain, premium)
        }

    @Test
    fun upgradeTitleAlsoAligns() =
        runComposeUiTest {
            setContent {
                Column {
                    SettingsRow(icon = "✨", title = ROW_TITLE, subtitle = "sub")
                    PremiumSettingsCardContentRow(isPremiumEnabled = false, onUpgradePrompt = {})
                }
            }
            val plain = onNodeWithText(ROW_TITLE, useUnmergedTree = true).getBoundsInRoot().left
            val premium = onNodeWithText(AppStrings.settingsPremiumPlanUpgradeTitle, useUnmergedTree = true).getBoundsInRoot().left
            assertEquals(plain, premium)
        }
}
