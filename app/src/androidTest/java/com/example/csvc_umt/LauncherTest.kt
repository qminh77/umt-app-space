package com.example.csvc_umt

import android.content.Intent
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.assertNotNull
import org.junit.Test

class LauncherTest {
    @Test
    fun launcherOpensLiveBookingActivity() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val intent =
            requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        var booking: BookingActivity? = null
        val deadline = SystemClock.elapsedRealtime() + 10_000
        while (booking == null && SystemClock.elapsedRealtime() < deadline) {
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                booking =
                    ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED)
                        .filterIsInstance<BookingActivity>()
                        .firstOrNull()
            }
            if (booking == null) SystemClock.sleep(50)
        }
        try {
            assertNotNull("The launcher must open the live booking app", booking)
        } finally {
            instrumentation.runOnMainSync { booking?.finish() }
        }
    }
}
