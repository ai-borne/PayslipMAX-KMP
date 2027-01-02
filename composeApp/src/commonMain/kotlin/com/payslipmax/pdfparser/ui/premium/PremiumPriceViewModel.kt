package com.payslipmax.pdfparser.ui.premium

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.payslipmax.pdfparser.billing.BillingSource
import com.payslipmax.pdfparser.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Keeps the last yearly price the store gave, for the upgrade sheet, the Settings card and Insights (docs/Plan/17 P11). One instance per process.
 *
 * The store is the only source: [price] stays null until it gives one, and the screens then say that there is none. There is deliberately no
 * built-in price, which made a product that could not be sold look like a healthy paywall (docs/Launch/08_ios_monetization_phaseplan.md).
 */
class PremiumPriceViewModel(
    private val billing: BillingSource,
) : ViewModel() {
    private val _price = MutableStateFlow<String?>(null)
    val price: StateFlow<String?> = _price.asStateFlow()

    /**
     * Reads the price again: at every start of the app's screens, and whenever the upgrade sheet opens. The first read can come before the store
     * knows the phone's country and give the wrong currency. A read that gives nothing keeps the last price, so Unlock is not switched off
     * while the officer is deciding.
     */
    fun refresh() {
        viewModelScope.launch {
            try {
                billing.current().getFormattedPrice()?.let { _price.value = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w("PremiumPriceViewModel", "The price could not be read: ${e::class.simpleName}")
            }
        }
    }
}
