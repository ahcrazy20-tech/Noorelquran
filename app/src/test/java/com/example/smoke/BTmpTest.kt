package com.example.smoke

import android.os.Looper
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BTmpTest {
    @Test fun left() {
        val s = Shadows.shadowOf(Looper.getMainLooper())
        println("TMP idle=${s.isIdle} next=${s.nextScheduledTaskTime}")
        Looper.getMainLooper().dump({ println("TMP " + it) }, "")
        Thread.getAllStackTraces().forEach { (t, st) -> if (t.state == Thread.State.RUNNABLE && st.any { "example" in it.className || "compose" in it.className }) println("TMP busy " + t.name + " " + st.take(12).joinToString(" < ")) }
    }
}
