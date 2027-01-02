package com.payslipmax.pdfparser.nav

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** WHY (docs/Plan/17 P9): each tab has a place of its own, and scrolling one may never move another. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TabScrollMemoryTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var memory: TabScrollMemory
    private var shown by mutableStateOf(0)

    @Composable
    private fun Column(state: ScrollState) = Column(Modifier.height(100.dp).verticalScroll(state)) { repeat(ROWS) { Row(it) } }

    @Composable
    private fun List(state: LazyListState) = LazyColumn(Modifier.height(100.dp), state) { items(ROWS) { Row(it) } }

    @Composable
    private fun Row(index: Int) = Text("$index", Modifier.height(50.dp))

    @Composable
    private fun Tabs() {
        memory = rememberTabScrollMemory()
        when (shown) {
            0 -> Column(memory.dashboard)
            1 -> List(memory.history)
            2 -> List(memory.insights)
            3 -> Column(memory.settings)
        }
    }

    private fun show(tab: Int) {
        shown = tab
        composeRule.waitForIdle()
    }

    private fun places() =
        composeRule.runOnIdle {
            listOf(
                memory.dashboard.value,
                memory.history.firstVisibleItemIndex to memory.history.firstVisibleItemScrollOffset,
                memory.insights.firstVisibleItemIndex to memory.insights.firstVisibleItemScrollOffset,
                memory.settings.value,
            )
        }

    @Test
    fun eachTabHasItsOwnPlaceAlsoWhenNoneIsShownAndAfterAndroidRestoresThem() {
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent { Tabs() }
        show(0)
        composeRule.runOnIdle { runBlocking { memory.dashboard.scrollTo(11) } }
        show(1)
        composeRule.runOnIdle { runBlocking { memory.history.scrollToItem(3, 12) } }
        show(2)
        composeRule.runOnIdle { runBlocking { memory.insights.scrollToItem(5, 13) } }
        show(3)
        composeRule.runOnIdle { runBlocking { memory.settings.scrollTo(14) } }
        show(LOCKED)
        val expected = listOf(11, 3 to 12, 5 to 13, 14)
        assertEquals(expected, places())

        restoration.emulateSavedInstanceStateRestore()
        assertEquals(expected, places())
        (0..3).forEach(::show)
        assertEquals(expected, places())
    }

    private companion object {
        const val ROWS = 20
        const val LOCKED = 9
    }
}
