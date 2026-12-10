package fi.clocklings.ui.onboarding

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import fi.clocklings.R
import fi.clocklings.audio.Sound
import fi.clocklings.ui.LocalAppViewModel

/** A sentence the companion says in the child part of the onboarding. */
enum class OnboardingLine(
    @param:StringRes val text: Int,
) {
    CHOOSE(R.string.onboarding_line_choose),
    NAME(R.string.onboarding_line_name),
    SPIN(R.string.onboarding_line_spin),
    GOAL(R.string.onboarding_line_goal),
    GOAL_CLOCK(R.string.onboarding_line_goal_clock),
    START(R.string.onboarding_line_start),
    LATER(R.string.onboarding_line_later),
    THREE_STARS(R.string.onboarding_line_three_stars),
}

/** The recorded clip for this line; null until the recordings exist, so device speech is used. */
@Suppress("FunctionOnlyReturningConstant")
fun OnboardingLine.voice(): Sound? = null

/**
 * Says a line: the recording when there is one, otherwise device speech when sound is on.
 * Texts are read from the current (app-language) context, so the callback stays cheap.
 */
@Composable
fun rememberLinePlayer(
    soundOn: Boolean,
    speechAvailable: Boolean,
): (OnboardingLine) -> Unit {
    val app = LocalAppViewModel.current
    val resources = LocalContext.current.resources
    return remember(app, resources, soundOn, speechAvailable) {
        { line ->
            val clip = line.voice()
            when {
                clip != null -> app.play(clip)
                soundOn && speechAvailable -> app.speak(resources.getString(line.text))
            }
        }
    }
}
