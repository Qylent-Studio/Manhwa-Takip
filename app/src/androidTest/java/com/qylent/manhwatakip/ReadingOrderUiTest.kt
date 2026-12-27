package com.qylent.manhwatakip

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.IdlingRegistry
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import org.junit.Assert.*
import org.junit.Test

class ReadingOrderUiTest {
    @Test fun filePickerResultPreviewsThenExportsSeparateJson() {
        TestDeviceSetup.prepare()
        val app = ApplicationProvider.getApplicationContext<Context>() as LibraryApplication
        val idle = ScreenIdle(); IdlingRegistry.getInstance().register(idle)
        val before = app.store.readingOrder()
        val entry = app.store.save(Series(title = "Dosya sıra ${System.nanoTime()}", notes = "Paylaşılmayan not"))
        val folder = java.io.File(app.cacheDir, "shared-exports").apply { mkdirs() }
        val source = java.io.File(folder, "reading-order-test-${System.nanoTime()}.json")
        val output = java.io.File(folder, "reading-order-output-${System.nanoTime()}.json").apply { writeText("") }
        source.writeText(ReadingOrder.encode(listOf(entry.id), listOf(entry)))
        val authority = app.packageName + ".exports"
        androidx.test.espresso.intent.Intents.init()
        try {
            androidx.test.espresso.intent.Intents.intending(androidx.test.espresso.intent.matcher.IntentMatchers.hasAction(android.content.Intent.ACTION_OPEN_DOCUMENT))
                .respondWith(android.app.Instrumentation.ActivityResult(android.app.Activity.RESULT_OK,
                    android.content.Intent().setData(androidx.core.content.FileProvider.getUriForFile(app, authority, source))))
            androidx.test.espresso.intent.Intents.intending(androidx.test.espresso.intent.matcher.IntentMatchers.hasAction(android.content.Intent.ACTION_CREATE_DOCUMENT))
                .respondWith(android.app.Instrumentation.ActivityResult(android.app.Activity.RESULT_OK,
                    android.content.Intent().setData(androidx.core.content.FileProvider.getUriForFile(app, authority, output))))
            ActivityScenario.launch(ReadingOrderActivity::class.java).use {
                onView(withText("JSON içe aktar")).perform(scrollTo(), click())
                onView(withText("Sırayı uygula")).check(matches(isDisplayed()))
                assertEquals(before, app.store.readingOrder())
                onView(withText("Sırayı uygula")).perform(click())
                onView(withText("JSON kaydet")).perform(scrollTo(), click())
                onView(withText("Seri ekle")).check(matches(isDisplayed()))
                assertEquals(listOf(entry.id), ReadingOrder.decode(output.readText()))
                assertFalse(output.readText().contains("Paylaşılmayan not"))
                assertEquals(entry, app.store.get(entry.id))
            }
        } finally {
            androidx.test.espresso.intent.Intents.release()
            app.store.replaceReadingOrder(app.store.readingOrder(), before)
            app.store.get(entry.id)?.let(app.store::delete)
            source.delete(); output.delete()
            IdlingRegistry.getInstance().unregister(idle); idle.close()
        }
    }

    @Test fun addReorderRemoveAndConfirmedImportKeepLibraryUnchangedAcrossRecreation() {
        TestDeviceSetup.prepare()
        val app = ApplicationProvider.getApplicationContext<Context>() as LibraryApplication
        val idle = ScreenIdle(); IdlingRegistry.getInstance().register(idle)
        val before = app.store.readingOrder()
        val a = app.store.save(Series(title = "Sıra A ${System.nanoTime()}", notes = "Korunur"))
        val b = app.store.save(Series(title = "Sıra B ${System.nanoTime()}"))
        try {
            ActivityScenario.launch(ReadingOrderActivity::class.java).use { scenario ->
                onView(withText("Seri ekle")).perform(scrollTo(), click())
                onView(withText(a.title)).perform(click())
                onView(withText("Seri ekle")).perform(scrollTo(), click())
                onView(withText(b.title)).perform(click())
                onView(withContentDescription("Sırayı düzenle: ${b.title}")).perform(scrollTo(), click())
                onView(withText("Yukarı taşı")).perform(click())
                assertEquals(before + listOf(b.id, a.id), app.store.readingOrder())
                scenario.recreate()
                onView(withContentDescription("Sırayı düzenle: ${a.title}")).perform(scrollTo(), click())
                onView(withText("Sıradan çıkar")).perform(click())
                assertEquals(before + b.id, app.store.readingOrder())
                scenario.onActivity { it.previewImport(ReadingOrder.encode(listOf(a.id, b.id), listOf(a, b))) }
                onView(withText("Vazgeç")).perform(click())
                assertEquals(before + b.id, app.store.readingOrder())
                scenario.onActivity { it.previewImport(ReadingOrder.encode(listOf(a.id, b.id), listOf(a, b))) }
                scenario.recreate()
                onView(withText("Sırayı uygula")).perform(click())
                onView(withContentDescription("Sırayı düzenle: ${a.title}")).perform(scrollTo()).check(matches(isDisplayed()))
                assertEquals(listOf(a.id, b.id), app.store.readingOrder())
                assertEquals(a, app.store.get(a.id)); assertEquals(b, app.store.get(b.id))
                assertTrue(androidx.test.uiautomator.UiDevice.getInstance(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation())
                    .takeScreenshot(java.io.File(app.getExternalFilesDir(null), "reading-order.png")))
            }
        } finally {
            app.store.replaceReadingOrder(app.store.readingOrder(), before)
            app.store.get(a.id)?.let(app.store::delete); app.store.get(b.id)?.let(app.store::delete)
            IdlingRegistry.getInstance().unregister(idle); idle.close()
        }
    }
}
