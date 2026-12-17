package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.automation.PersonalTaskRouter
import com.example.automation.TaskRouteResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("মায়াবতী AI", appName)
    }

    @Test
    fun `personal task router handles offline clock and messenger command locally`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val clockRes = PersonalTaskRouter.routeUserCommand(context, "এখন কয়টা বাজে?", isOnline = false)
        assertTrue(clockRes is TaskRouteResult.HandledImmediately)
        assertTrue((clockRes as TaskRouteResult.HandledImmediately).replyBn.contains("বেবি"))

        val messengerRes = PersonalTaskRouter.routeUserCommand(context, "মেসেঞ্জার ওপেন করো", isOnline = false)
        assertTrue(messengerRes is TaskRouteResult.HandledImmediately)
        assertEquals("phone_control", (messengerRes as TaskRouteResult.HandledImmediately).agentTag)

        val offlineFallback = PersonalTaskRouter.routeUserCommand(
            context,
            "আমার সেভ করা মেমোরি দেখাও",
            isOnline = false,
            savedMemoriesSummary = listOf("প্রিয় রঙ: নীল")
        )
        assertTrue(offlineFallback is TaskRouteResult.HandledImmediately)
        assertTrue((offlineFallback as TaskRouteResult.HandledImmediately).replyBn.contains("প্রিয় রঙ: নীল"))
    }
}
