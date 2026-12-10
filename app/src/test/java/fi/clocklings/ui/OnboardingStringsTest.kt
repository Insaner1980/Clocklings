package fi.clocklings.ui

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import fi.clocklings.R
import fi.clocklings.domain.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** Every onboarding string exists in every app language and avoids the forbidden separators. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OnboardingStringsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val ids: List<Pair<String, Int>> =
        R.string::class.java.fields
            .filter { it.name.startsWith("onboarding_") }
            .map { it.name to it.getInt(null) }

    private fun resourcesFor(language: AppLanguage) =
        context
            .createConfigurationContext(
                Configuration(context.resources.configuration).apply {
                    setLocales(LocaleList(Locale.forLanguageTag(language.tag)))
                },
            ).resources

    @Test
    fun everyOnboardingStringIsTranslated() {
        assertTrue("onboarding strings exist", ids.size >= 50)
        val english = resourcesFor(AppLanguage.ENGLISH)
        for (language in AppLanguage.entries) {
            val resources = resourcesFor(language)
            for ((name, id) in ids) {
                val text = resources.getString(id)
                assertFalse("$name $language blank", text.isBlank())
                for (separator in listOf("·", "•", " | ")) {
                    assertFalse("$name $language uses '$separator'", text.contains(separator))
                }
                if (language != AppLanguage.ENGLISH && name !in SAME_IN_EVERY_LANGUAGE) {
                    assertNotEquals("$name $language untranslated", english.getString(id), text)
                }
            }
        }
    }

    @Test
    fun finnishPromiseHeadlineIsTheApprovedOne() =
        assertEquals(
            "Kello tutuksi leikkien",
            resourcesFor(AppLanguage.FINNISH).getString(R.string.onboarding_promise_title),
        )

    private companion object {
        /** Formats that legitimately read the same everywhere. */
        val SAME_IN_EVERY_LANGUAGE = emptySet<String>()
    }
}
