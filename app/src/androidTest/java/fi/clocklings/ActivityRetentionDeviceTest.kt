package fi.clocklings

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Isolate Activity lifetime from ComposeTestRule's observation references. */
class ActivityRetentionDeviceTest {
    @Test
    fun applicationActivitiesAreReleasedAfterClosingTheTask() = verifyReleased(MainActivity::class.java)

    @Test
    fun emptyActivityControlIsReleasedAfterClosingTheTask() = verifyReleased(ComponentActivity::class.java)

    private fun <A : ComponentActivity> verifyReleased(type: Class<A>) {
        val previous = recreateAndClose(type)
        repeat(20) {
            Runtime.getRuntime().gc()
            if (previous.all { it.get() == null }) return
            Thread.sleep(250)
        }
        assertTrue(
            "${type.simpleName} retained ${previous.count { it.get() != null }} of 6",
            previous.all {
                it.get() ==
                    null
            },
        )
    }

    private fun <A : ComponentActivity> recreateAndClose(type: Class<A>): List<WeakReference<A>> {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val lifecycle = ActivityLifecycleMonitorRegistry.getInstance()
        val resumed = LinkedBlockingQueue<A>()
        val closed = CountDownLatch(1)
        val lifecycleTimeoutSeconds = 45L
        var lastResumed: A? = null
        var finishing: A? = null
        // A rendering activity can remain busy even after reaching the expected lifecycle stage.
        val callback =
            ActivityLifecycleCallback { activity, stage ->
                if (stage == Stage.RESUMED && activity.javaClass == type && activity !== lastResumed) {
                    val current = checkNotNull(type.cast(activity))
                    lastResumed = current
                    resumed.add(current)
                }
                if (stage == Stage.DESTROYED && activity === finishing) closed.countDown()
            }
        instrumentation.runOnMainSync { lifecycle.addLifecycleCallback(callback) }
        try {
            val context = instrumentation.targetContext
            val intent =
                Intent(context, type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(intent)

            fun awaitResumed(): A =
                checkNotNull(resumed.poll(lifecycleTimeoutSeconds, TimeUnit.SECONDS)) {
                    "${type.simpleName} did not resume"
                }

            val previous =
                List(6) {
                    val activity = awaitResumed()
                    instrumentation.runOnMainSync { activity.recreate() }
                    WeakReference(activity)
                }
            val activity = awaitResumed()
            instrumentation.runOnMainSync {
                finishing = activity
                activity.finish()
            }
            assertTrue("${type.simpleName} did not close", closed.await(lifecycleTimeoutSeconds, TimeUnit.SECONDS))
            return previous
        } finally {
            instrumentation.runOnMainSync {
                lifecycle.removeLifecycleCallback(callback)
                lastResumed?.takeUnless { it.isDestroyed || it.isFinishing }?.finish()
            }
        }
    }
}
