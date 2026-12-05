package com.commutelock.handofftest

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Runs the real MainActivity with one saved route and flips the To work / To home switch. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DirectionToggleTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val route = SavedRoute(
        letter = "A", name = "Highway",
        origin = "HOMEPLACE", destination = "WORKPLACE",
        waypoints = listOf("VIA1", "VIA2"),
    )

    @Test fun routeCardFlipsWithDirection() {
        Store(ApplicationProvider.getApplicationContext()).saveRoutes(listOf(route))
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText("Trip to work").assertIsDisplayed()
            compose.onNodeWithText("From Home: HOMEPLACE").assertIsDisplayed()
            compose.onNodeWithText("To Work: WORKPLACE").assertIsDisplayed()

            compose.onNodeWithText("To home").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Trip to home").assertIsDisplayed()
            compose.onNodeWithText("From Work: WORKPLACE").assertIsDisplayed()
            compose.onNodeWithText("To Home: HOMEPLACE").assertIsDisplayed()

            compose.onNodeWithText("To work").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("From Home: HOMEPLACE").assertIsDisplayed()
        }
    }

    @Test fun toHomeLinkStartsAtWorkWithViaPointsReversed() {
        val uri = MapsLauncher.uriFor(LaunchMethod.PREVIEW_LINK, route.forDirection(toWork = false))
        assertEquals("WORKPLACE", uri.getQueryParameter("origin"))
        assertEquals("HOMEPLACE", uri.getQueryParameter("destination"))
        assertEquals("VIA2|VIA1", uri.getQueryParameter("waypoints"))
        assertEquals(null, uri.getQueryParameter("dir_action"))

        val nav = MapsLauncher.uriFor(LaunchMethod.NAVIGATE_LINK, route.forDirection(toWork = false))
        assertEquals("WORKPLACE", nav.getQueryParameter("origin"))
        assertEquals("navigate", nav.getQueryParameter("dir_action"))

        val toWork = MapsLauncher.uriFor(LaunchMethod.PREVIEW_LINK, route.forDirection(toWork = true))
        assertEquals("HOMEPLACE", toWork.getQueryParameter("origin"))
        assertEquals("VIA1|VIA2", toWork.getQueryParameter("waypoints"))
    }
}
