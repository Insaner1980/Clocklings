package fi.clocklings

import android.os.Build
import fi.clocklings.domain.OnboardingStage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource

/** Establish the language before the Activity starts and restore it after the Activity closes. */
internal class EnglishLocaleRule : ExternalResource() {
    private val environment = LocaleTestEnvironment()
    private var previousLegacy: String? = null
    private var previousPlatform = ""
    private var previousOnboarding = OnboardingStage.NOT_STARTED

    override fun before() {
        runBlocking {
            previousLegacy = environment.repository.legacyLanguage.first()
            environment.repository.setLegacyLanguage(if (Build.VERSION.SDK_INT < 33) "en" else null)
            // Device flows open on Home; the first-run onboarding has its own tests.
            previousOnboarding =
                environment.repository.settings
                    .first()
                    .onboarding
            environment.repository.updateSettings { it.copy(onboarding = OnboardingStage.DONE) }
        }
        previousPlatform = environment.setPlatformLanguage("en")
    }

    override fun after() {
        runBlocking {
            environment.repository.setLegacyLanguage(previousLegacy)
            environment.repository.updateSettings { it.copy(onboarding = previousOnboarding) }
        }
        environment.setPlatformLanguage(previousPlatform)
    }
}
