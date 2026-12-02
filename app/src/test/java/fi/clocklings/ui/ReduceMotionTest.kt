package fi.clocklings.ui

import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import fi.clocklings.ui.theme.ClocklingsTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ReduceMotionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun overlappingConsumersShareOneObserverAndReceiveLiveChanges() {
        val resolver = compose.activity.contentResolver
        val setting = Settings.Global.ANIMATOR_DURATION_SCALE
        val uri = Settings.Global.getUriFor(setting)
        val consumers = mutableIntStateOf(0)

        fun observers() = shadowOf(resolver).getContentObservers(uri).toSet()

        Settings.Global.putFloat(resolver, setting, 1f)
        compose.setContent {
            if (consumers.intValue > 0) {
                ClocklingsTheme {
                    Column {
                        repeat(consumers.intValue) { index ->
                            Text("$index: ${rememberReduceMotion()}")
                        }
                    }
                }
            }
        }
        val initial = compose.runOnIdle { observers() }
        compose.runOnIdle { consumers.intValue = 1 }
        compose.onNodeWithText("0: false").assertExists()
        val active = compose.runOnIdle { observers() }
        assertEquals(1, (active - initial).size)

        compose.runOnIdle { consumers.intValue = 4 }
        compose.onNodeWithText("3: false").assertExists()
        compose.runOnIdle { assertEquals(active, observers()) }
        for (scale in listOf(0f, 0.5f)) {
            compose.runOnIdle {
                Settings.Global.putFloat(resolver, setting, scale)
                resolver.notifyChange(uri, null)
            }
            repeat(4) { compose.onNodeWithText("$it: ${scale == 0f}").assertExists() }
        }

        compose.runOnIdle { consumers.intValue = 1 }
        compose.runOnIdle { assertEquals(active, observers()) }
        compose.runOnIdle { consumers.intValue = 0 }
        compose.runOnIdle { assertEquals(initial, observers()) }
    }
}
