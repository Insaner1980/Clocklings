package fi.clocklings.ui

import fi.clocklings.AppServices
import fi.clocklings.audio.Sound
import fi.clocklings.data.InMemoryPreferencesStore
import fi.clocklings.data.ProgressRepository
import fi.clocklings.domain.AppLanguage
import fi.clocklings.domain.OnboardingStage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking

/**
 * Testipalvelut: muistissa oleva tallennus ja äänien kirjaus. The store starts with the first-run
 * onboarding already done, so tests open on Home; onboarding tests pass [onboardingDone] = false.
 */
class FakeServices(
    fullAccess: Boolean,
    onboardingDone: Boolean = true,
) : AppServices {
    override val purchases = FakePurchases(fullAccess)
    override val repository =
        ProgressRepository(InMemoryPreferencesStore()).also { repository ->
            if (onboardingDone) runBlocking { repository.updateSettings { it.copy(onboarding = OnboardingStage.DONE) } }
        }
    override val speechAvailable: StateFlow<Boolean> = MutableStateFlow(false)
    val sounds = mutableListOf<Sound>()
    val spoken = mutableListOf<String>()
    var speechStops = 0
        private set
    var speechLanguage = AppLanguage.ENGLISH
        private set
    var speechRefreshes = 0
        private set

    override fun play(
        sound: Sound,
        force: Boolean,
        rate: Float,
    ) {
        sounds += sound
    }

    override fun speak(text: String) {
        spoken += text
    }

    override fun stopSpeech() {
        speechStops++
    }

    override fun setSpeechLanguage(language: AppLanguage) {
        speechLanguage = language
    }

    override fun refreshSpeech() {
        speechRefreshes++
    }
}
