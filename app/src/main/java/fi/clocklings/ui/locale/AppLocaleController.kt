package fi.clocklings.ui.locale

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fi.clocklings.data.ProgressRepository
import fi.clocklings.domain.AppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** The platform is the only persistent authority on API 33 and newer. */
interface AppLocalePlatform {
    val supported: Boolean

    fun read(): AppLanguage?

    fun write(language: AppLanguage?)
}

data class LanguageSelection(
    val choice: AppLanguage? = null,
    val ready: Boolean = false,
    val pending: Boolean = false,
    val failed: Boolean = false,
)

@Stable
class AppLocaleController(
    private val repository: ProgressRepository,
    private val platform: AppLocalePlatform,
    private val handoffMarker: java.io.File? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val mutableSelection = MutableStateFlow(LanguageSelection())
    val selection = mutableSelection.asStateFlow()
    private var legacyObserver: Job? = null
    private var handoffAttempted = false
    private var legacyCleanupComplete = false

    init {
        refresh()
    }

    fun refresh() {
        if (mutableSelection.value.pending) return
        if (platform.supported) {
            update { refreshPlatform() }
        } else if (legacyObserver?.isActive != true) {
            mutableSelection.value = mutableSelection.value.copy(pending = true)
            legacyObserver =
                viewModelScope.launch {
                    repository.legacyLanguage
                        .catch { error ->
                            if (error is CancellationException || error !is RuntimeException) throw error
                            mutableSelection.value = mutableSelection.value.copy(pending = false, failed = true)
                        }.collect { tag ->
                            mutableSelection.value = LanguageSelection(choice = AppLanguage.fromTag(tag), ready = true)
                        }
                }
        }
    }

    private suspend fun refreshPlatform(): AppLanguage? {
        val platformChoice = platform.read()
        if (platformChoice != null || handoffAttempted) {
            // Android's choice remains usable even when legacy cleanup cannot read the store.
            handoffAttempted = true
            mutableSelection.value = mutableSelection.value.copy(choice = platformChoice, ready = true)
        }
        val legacy = repository.legacyLanguageForMigration.first()
        val savedLanguage = AppLanguage.fromTag(legacy)
        if (savedLanguage != null && !handoffAttempted && platform.read() == null) {
            val alreadyImported =
                handoffMarker?.let { marker ->
                    withContext(ioDispatcher) { marker.exists() }
                } == true
            if (!alreadyImported && platform.read() == null) platform.write(savedLanguage)
        }
        // A failed cleanup must not re-import over a subsequent system selection.
        handoffAttempted = true
        mutableSelection.value = mutableSelection.value.copy(choice = platform.read(), ready = true)
        if (legacy != null) {
            handoffMarker?.let { marker ->
                try {
                    withContext(ioDispatcher) { marker.createNewFile() }
                } catch (_: IOException) {
                    // Clearing the legacy value also prevents a later re-import.
                }
            }
            repository.setLegacyLanguage(null)
        }
        legacyCleanupComplete = true
        return platform.read()
    }

    fun select(language: AppLanguage?) {
        val current = mutableSelection.value
        if (!current.ready || current.pending || current.choice == language) return
        update {
            if (platform.supported) {
                // An empty platform choice must not expose an old language after process restart.
                if (language == null && !legacyCleanupComplete) {
                    repository.setLegacyLanguage(null)
                    legacyCleanupComplete = true
                }
                platform.write(language)
                platform.read()
            } else {
                repository.setLegacyLanguage(language?.tag)
                language
            }
        }
    }

    private fun update(action: suspend () -> AppLanguage?) {
        mutableSelection.value = mutableSelection.value.copy(pending = true, failed = false)
        viewModelScope.launch {
            try {
                mutableSelection.value = LanguageSelection(choice = action(), ready = true)
            } catch (error: CancellationException) {
                throw error
            } catch (_: IOException) {
                mutableSelection.value = mutableSelection.value.copy(pending = false, failed = true)
            } catch (_: RuntimeException) {
                mutableSelection.value = mutableSelection.value.copy(pending = false, failed = true)
            }
        }
    }
}
