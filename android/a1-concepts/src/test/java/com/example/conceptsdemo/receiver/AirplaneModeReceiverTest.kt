package com.example.conceptsdemo.receiver

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AirplaneModeReceiverTest {
    private val calls = mutableListOf<Boolean>()
    private val receiver = AirplaneModeReceiver { calls += it }
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun airplaneModeOn_and_off_areReported() {
        receiver.onReceive(context, Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED).putExtra("state", true))
        receiver.onReceive(context, Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED).putExtra("state", false))
        assertEquals(listOf(true, false), calls)
    }

    @Test fun missingExtra_meansOff() {
        receiver.onReceive(context, Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED))
        assertEquals(listOf(false), calls)
    }

    @Test fun otherBroadcasts_areIgnored() {
        receiver.onReceive(context, Intent(Intent.ACTION_BATTERY_LOW).putExtra("state", true))
        assertEquals(emptyList<Boolean>(), calls)
    }
}
