package com.qylent.manhwatakip

import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.IdlingRegistry
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class HomeAndSitesUiTest {
    private val app get() = ApplicationProvider.getApplicationContext<LibraryApplication>()
    private val idle = ScreenIdle()
    private lateinit var saved: List<ReadingSite>
    @org.junit.Before fun before() {
        org.junit.Assume.assumeTrue(android.os.Build.HARDWARE == "ranchu" || android.os.Build.FINGERPRINT.contains("generic"))
        IdlingRegistry.getInstance().register(idle); saved = AppPreferences(app).sites
    }
    @org.junit.After fun after() {
        IdlingRegistry.getInstance().unregister(idle); idle.close()
        if (::saved.isInitialized) AppPreferences(app).sites = saved
    }

    @Test fun linkedSiteIsSavedAndOnlyItsAddressIsShared() {
        val key = System.nanoTime().toString()
        val row = app.store.save(Series(title = "Site örneği $key", url = "https://site$key.example.org/private/path", status = ReadingStatus.READING))
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                onView(withContentDescription("Gezinme: Siteler")).perform(click())
                onView(withTagValue(org.hamcrest.Matchers.equalTo("site$key.example.org" as Any))).perform(scrollTo()).check(matches(isChecked()))
            }
            ActivityScenario.launch(ChatGptActivity::class.java).use { scenario ->
                AiShareTestSupport.generate("Yeni seri öner")
                val text = AiShareTestSupport.output(scenario)
                assertTrue(JSONObject(text).getJSONArray("exampleSites").toString().contains("site$key.example.org"))
                assertFalse(text.contains("private/path"))
                onView(withTagValue(org.hamcrest.Matchers.equalTo("site$key.example.org" as Any))).perform(scrollTo(), click())
                scenario.onActivity { assertNull(ViewModelProvider(it)[ChatGptActivity.State::class.java].output) }
                AiShareTestSupport.generate("Yeni seri öner")
                assertFalse(AiShareTestSupport.output(scenario).contains("site$key"))
            }
        } finally { app.store.get(row.id)?.let(app.store::delete) }
    }
    @Test fun homeAdvancesTheLastReadSeries() {
        val row = app.store.save(Series(title = "Devam ${System.nanoTime()}", status = ReadingStatus.READING, lastChapter = "4"))
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                onView(withHint("Seri ara")).perform(scrollTo(), replaceText(row.title), closeSoftKeyboard())
                onView(org.hamcrest.Matchers.allOf(withText("+1"), withContentDescription("${row.title}: bir bölüm ilerle"), hasSibling(isAssignableFrom(android.widget.FrameLayout::class.java)))).perform(scrollTo(), click())
                onView(withHint("Seri ara")).check(matches(withText(row.title)))
                assertEquals("5", app.store.get(row.id)!!.lastChapter)
            }
        } finally { app.store.get(row.id)?.let(app.store::delete) }
    }
}
