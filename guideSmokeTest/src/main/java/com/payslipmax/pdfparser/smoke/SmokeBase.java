package com.payslipmax.pdfparser.smoke;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import android.content.Context;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;
import java.io.IOException;

/** What every minified-app smoke test shares: the device, launching the app, and waiting for or scrolling to text on screen. */
abstract class SmokeBase {
    protected static final String APP_ID = "in.aiborne.payslipmax";
    protected static final long LONG_MS = 15_000L;
    protected static final long SHORT_MS = 3_000L;
    protected static final long POLL_MS = 500L;
    // Google Play's own sheet, not app copy: installing with Play as installer can make Play offer the Gemma asset
    // pack ("Download additional files?") over the app. Dismissing it downloads nothing.
    protected static final String PLAY_ASSET_PACK_DISMISS = "Dismiss update dialogue";

    protected final UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    protected final Context context = InstrumentationRegistry.getInstrumentation().getContext();

    /** Starts the app from nothing. A sheet the test before left open would otherwise come back: the app remembers it while its process lives. */
    protected void launchApp() {
        try {
            device.executeShellCommand("am force-stop " + APP_ID);
        } catch (IOException e) {
            throw new AssertionError("could not close the app before the test", e);
        }
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(APP_ID);
        assertNotNull("the minifiedTest app is not installed", intent);
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        device.wait(Until.hasObject(By.pkg(APP_ID).depth(0)), LONG_MS);
    }

    /**
     * Opens the app past its first-run cards and reads in Settings whether this device has Premium. Each test then checks the screens of that
     * state: the open ones, or the locked ones. There is no way round Premium in the build, and no test is skipped: a screen that is neither
     * fails. The state is printed, so nobody takes a locked run as proof that the Premium screens work.
     */
    protected boolean openAppAndReadPremium() {
        launchApp();
        dismissIfShown(SmokeStrings.onboardingSkip);
        dismissIfShown(SmokeStrings.onboardingCoachmarkDismiss);
        await(SmokeStrings.navigationSettings, "the Settings tab (is the app locked with a PIN, or blocked by the install guard?)").click();
        for (int i = 0; i < 12; i++) {
            boolean premium = device.wait(Until.hasObject(By.text(SmokeStrings.settingsPremiumPlanActive)), POLL_MS);
            boolean locked = device.hasObject(By.text(SmokeStrings.settingsPremiumPlanUpgradeTitle));
            assertFalse("Settings says both that Premium is active and that it is not", premium && locked);
            if (premium || locked) {
                say(premium ? "Premium state: PREMIUM (the Premium screens are checked)" : "Premium state: LOCKED (the locked screens are checked, not the Premium ones)");
                return premium;
            }
            swipeUp();
        }
        throw new AssertionError("Settings shows neither an active Premium plan nor the offer to upgrade");
    }

    /** Opens the offer behind a locked button and closes it again with Back. It never taps the button that buys. */
    protected void assertOffersTheUpgrade(UiObject2 lockedButton) {
        lockedButton.click();
        await(SmokeStrings.settingsPremiumPlanTitle, "the upgrade sheet behind a locked button");
        device.pressBack();
        device.waitForIdle();
    }

    /** A line in the script's output. */
    private static void say(String line) {
        Bundle status = new Bundle();
        status.putString(Instrumentation.REPORT_KEY_STREAMRESULT, "\n" + line + "\n");
        InstrumentationRegistry.getInstrumentation().sendStatus(0, status);
    }

    private void swipeUp() {
        int w = device.getDisplayWidth();
        int h = device.getDisplayHeight();
        device.swipe(w / 2, h * 7 / 10, w / 2, h * 3 / 10, 20);
        device.waitForIdle();
    }

    protected void dismissIfShown(String text) {
        UiObject2 button = device.wait(Until.findObject(By.text(text)), SHORT_MS);
        if (button != null) button.click();
        device.waitForIdle();
    }

    /** Swipes the worksheet up until a node whose text contains [text] is on screen (the list only composes what is visible). */
    protected UiObject2 scrollTo(String text, String what) {
        for (int i = 0; i < 12; i++) {
            UiObject2 found = device.wait(Until.findObject(By.textContains(text)), POLL_MS);
            if (found != null) {
                device.waitForIdle();
                return found;
            }
            swipeUp();
        }
        assertNotNull("not shown after scrolling: " + what, null);
        return null;
    }

    /** Waits for [text], dismissing the Play asset-pack sheet whenever it appears on top (it can come late). */
    protected UiObject2 await(String text, String what) {
        long deadline = System.currentTimeMillis() + LONG_MS;
        while (System.currentTimeMillis() < deadline) {
            UiObject2 playSheet = device.findObject(By.desc(PLAY_ASSET_PACK_DISMISS));
            if (playSheet != null) playSheet.click();
            UiObject2 found = device.wait(Until.findObject(By.text(text)), POLL_MS);
            if (found != null) return found;
        }
        assertNotNull("not shown: " + what, null);
        return null;
    }
}
