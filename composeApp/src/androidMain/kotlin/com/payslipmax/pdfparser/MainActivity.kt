package com.payslipmax.pdfparser

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.payslipmax.pdfparser.insights.gemma.AndroidGemmaBaseModelInstaller
import com.payslipmax.pdfparser.logging.Logger
import com.payslipmax.pdfparser.rating.ReviewActivityBridge
import com.payslipmax.pdfparser.repository.OpenedPdfCopies
import com.payslipmax.pdfparser.repository.StoredPayslips
import com.payslipmax.pdfparser.repository.copyPickedBackup
import com.payslipmax.pdfparser.subscription.SubscriptionManager
import com.payslipmax.pdfparser.subscription.isDebugBuild
import com.payslipmax.pdfparser.ui.PayslipUiState
import com.payslipmax.pdfparser.ui.PayslipViewModel
import com.payslipmax.pdfparser.ui.settings.PreferencesViewModel
import com.payslipmax.pdfparser.ui.theme.AppStrings
import org.koin.core.context.GlobalContext

/** Until the lock setting, who has Premium and the payslips are read. A failed read of the payslips ends the splash, so the Dashboard can say so. */
internal fun keepSplashOnScreen(
    uiState: PayslipUiState,
    stored: StoredPayslips,
    isPremiumRead: Boolean,
): Boolean = !uiState.isLockSettingRead || !isPremiumRead || !(stored.isLoaded || stored.hasReadFailed)

/**
 * Shipped builds usually block screenshots/screen-recording (FLAG_SECURE).
 * Temporarily disabled during testing so users can capture screenshots and report issues.
 */
internal fun shouldApplyFlagSecure(isDebug: Boolean): Boolean = false

class MainActivity : ComponentActivity() {
    private var filePickCallback: ((ByteArray, String) -> Unit)? = null
    private var backupPickCallback: ((String) -> Unit)? = null

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!shouldApplyFlagSecure(isDebugBuild())) {
            if (hasFocus) {
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    private val pickPdfLauncher =
        registerForActivityResult(
            ActivityResultContracts.GetContent(),
        ) { uri: Uri? ->
            uri?.let {
                val bytes = readBytes(uri)
                val filename = getFileName(uri) ?: "payslip.pdf"
                if (bytes != null) {
                    filePickCallback?.invoke(bytes, filename)
                }
            }
        }

    // Backup archives (.pcda) aren't a recognized document type, so the picker opens on "*/*"
    // rather than a MIME filter that would hide them.
    private val pickBackupLauncher =
        registerForActivityResult(
            ActivityResultContracts.GetContent(),
        ) { uri: Uri? ->
            uri?.let {
                val picked = copyPickedBackupOrNull(uri)
                if (picked != null) {
                    backupPickCallback?.invoke(picked)
                }
            }
        }

    // Play Asset Delivery's cellular-consent / unrecognized-app confirmation shows an IntentSender
    // the OS can only launch from an Activity — AndroidGemmaBaseModelInstaller lives outside any
    // Activity, so it calls back into this launcher via the confirmationHandler bridge instead. The
    // result itself needs no handling here: the next AssetPackStateUpdateListener callback reports
    // whatever the user decided.
    private val gemmaConfirmationLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult(),
        ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(false)
        }
        if (shouldApplyFlagSecure(isDebugBuild())) {
            window.setFlags(
                android.view.WindowManager.LayoutParams.FLAG_SECURE,
                android.view.WindowManager.LayoutParams.FLAG_SECURE,
            )
        }
        AndroidGemmaBaseModelInstaller.confirmationHandler = { assetPackManager ->
            assetPackManager.showConfirmationDialog(gemmaConfirmationLauncher)
        }
        ReviewActivityBridge.activityProvider = { this }
        // First, and here rather than when a screen asks for it: building it applies a stored telemetry opt-out (docs/Plan/17 P5).
        GlobalContext.get().get<PreferencesViewModel>()
        // PayslipViewModel is a Koin `factory`; resolve once and reuse below to keep one SSOT instance.
        val viewModel = GlobalContext.get().get<PayslipViewModel>()
        val subscriptions = GlobalContext.get().get<SubscriptionManager>()
        splashScreen.setKeepOnScreenCondition { keepSplashOnScreen(viewModel.uiState.value, viewModel.storedPayslips.value, subscriptions.isRead.value) }
        setContent {
            App(
                viewModel = viewModel,
                onPickPdf = { callback ->
                    filePickCallback = callback
                    pickPdfLauncher.launch("application/pdf")
                },
                onOpenPdf = { bytes, filename ->
                    openPdf(bytes, filename)
                },
                onPickBackup = { callback ->
                    backupPickCallback = callback
                    pickBackupLauncher.launch("*/*")
                },
            )
        }
    }

    private fun openPdf(
        bytes: ByteArray,
        filename: String,
    ) {
        try {
            val copy = GlobalContext.get().get<OpenedPdfCopies>().add(bytes, filename).getOrThrow()
            val uri =
                androidx.core.content.FileProvider.getUriForFile(
                    this,
                    "$packageName.fileprovider",
                    java.io.File(copy),
                )
            val intent =
                android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/pdf")
                    flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_ACTIVITY_NO_HISTORY or
                        android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                }
            startActivity(android.content.Intent.createChooser(intent, AppStrings.openPdfChooserTitle))
        } catch (e: Exception) {
            Logger.e("MainActivity", "Opening the PDF viewer failed: ${e::class.simpleName}")
        }
    }

    // The backup is copied into a private cache file by stream, never held as one array; null when it cannot be read.
    private fun copyPickedBackupOrNull(uri: Uri): String? =
        try {
            contentResolver.openInputStream(uri)?.use { copyPickedBackup(cacheDir, it) }
        } catch (e: Exception) {
            null
        }

    private fun readBytes(uri: Uri): ByteArray? {
        return try {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (e: Exception) {
            null
        }
    }

    private fun getFileName(uri: Uri): String? {
        var result: String? = null
        if (uri.scheme == "content") {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (index != -1) {
                        result = cursor.getString(index)
                    }
                }
            }
        }
        return result ?: uri.path?.substringAfterLast('/')
    }
}
