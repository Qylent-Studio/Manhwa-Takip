package com.qylent.manhwatakip

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class AiCoverControlsTest {
    @Test fun gearOpensAiSettingsAndToolsRemainAvailable() {
        assumeTrue(android.os.Build.HARDWARE == "ranchu" || android.os.Build.FINGERPRINT.contains("generic"))
        TestDeviceSetup.prepare()
        ActivityScenario.launch(AiActivity::class.java).use {
            onView(withContentDescription("AI ayarları")).perform(click())
            onView(withText("AI ayarları")).check(matches(isDisplayed()))
            pressBack()
            onView(withContentDescription("Sohbet araçları")).perform(click())
            onView(withText("Kapak ara")).check(matches(isDisplayed()))
        }
    }
}
