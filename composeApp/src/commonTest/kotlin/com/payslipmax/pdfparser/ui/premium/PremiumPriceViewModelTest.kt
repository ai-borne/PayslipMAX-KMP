package com.payslipmax.pdfparser.ui.premium

import com.payslipmax.pdfparser.billing.BillingManager
import com.payslipmax.pdfparser.billing.NoStoreBillingManager
import com.payslipmax.pdfparser.testing.FakeBillingManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The store is the only source of the price. WHY: a made-up price showed a product that could not be sold as a healthy paywall, and a price read
 * once too early was in the wrong currency ("$9.99" shown, "₹ 999" charged: TestFlight 1.2 (5)) for the rest of the session.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PremiumPriceViewModelTest {
    private var store: BillingManager = NoStoreBillingManager()
    private val prices = PremiumPriceViewModel { store }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun priceAfterReading(manager: BillingManager): String? {
        store = manager
        prices.refresh()
        return prices.price.value
    }

    private fun storeWith(price: String?) = FakeBillingManager().apply { fakeFormattedPrice = price }

    @Test
    fun thereIsNoPriceUntilTheStoreGivesOne() {
        assertNull(prices.price.value)
        assertNull(priceAfterReading(store), "the stand-in")
        assertNull(priceAfterReading(storeWith(null)))
        assertEquals("₹199 / year", priceAfterReading(storeWith("₹199 / year")), "asked of the real store as soon as there is one")
    }

    @Test
    fun aLateStorefrontReplacesTheFirstPrice() {
        assertEquals("$9.99", priceAfterReading(storeWith("$9.99")))
        assertEquals("₹999.00", priceAfterReading(storeWith("₹999.00")))
    }

    /** A price that vanished would switch Unlock off while the officer is deciding. */
    @Test
    fun aReadThatGivesNothingOrFailsKeepsTheLastPrice() {
        priceAfterReading(storeWith("₹999.00"))

        assertEquals("₹999.00", priceAfterReading(storeWith(null)))
        assertEquals("₹999.00", priceAfterReading(BrokenPrice()))
    }

    private class BrokenPrice : BillingManager by FakeBillingManager() {
        override suspend fun getFormattedPrice(): String? = error("store text that nobody may see")
    }
}
