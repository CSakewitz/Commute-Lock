package com.csakewitz.commutelock

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.csakewitz.commutelock.data.SavedRoute
import com.csakewitz.commutelock.data.TravelEstimate
import com.csakewitz.commutelock.ui.AppViewModel
import com.csakewitz.commutelock.ui.EstimateState
import com.csakewitz.commutelock.ui.RoutesScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoutesScreenTest {
    @get:Rule val compose = createComposeRule()

    private val a = SavedRoute(id = "a", letter = "A", name = "Highway", origin = "H", destination = "W", waypoints = listOf("1", "2"))
    private val b = SavedRoute(id = "b", letter = "B", name = "Back roads", origin = "H", destination = "W", waypoints = listOf("3"))

    private fun est(sec: Long, static: Long) = TravelEstimate(sec, static, 30_000, 0)

    @Test fun showsTravelTimesAndMarksFastest() {
        var started: SavedRoute? = null
        compose.setContent {
            MaterialTheme {
                RoutesScreen(
                    routes = listOf(a, b),
                    estimates = mapOf(
                        AppViewModel.estimateKey("a", true) to EstimateState(estimate = est(2400, 1800)),
                        AppViewModel.estimateKey("b", true) to EstimateState(estimate = est(1860, 1800)),
                    ),
                    toWork = true, hasApiKey = true, drive = null,
                    onDirection = {}, onRefresh = {}, onStart = { started = it }, onEdit = {}, onAdd = {}, onSettings = {}, onOpenDrive = {},
                )
            }
        }
        compose.onNodeWithText("40 min").assertIsDisplayed()
        compose.onNodeWithText("+10 min traffic").assertIsDisplayed()
        compose.onNodeWithText("31 min").assertIsDisplayed()
        compose.onNodeWithText("Trip to work · 1 via point · fastest now").assertIsDisplayed()
        compose.onNodeWithText("Trip to work · 2 via points").assertIsDisplayed()
        compose.onAllStartButtons()[1].performClick()
        assertEquals("b", started?.id)
    }

    @Test fun promptsForApiKey() {
        compose.setContent {
            MaterialTheme {
                RoutesScreen(
                    routes = listOf(a), estimates = emptyMap(), toWork = false, hasApiKey = false, drive = null,
                    onDirection = {}, onRefresh = {}, onStart = {}, onEdit = {}, onAdd = {}, onSettings = {}, onOpenDrive = {},
                )
            }
        }
        compose.onNodeWithText("Add your Google API key in Settings to see live travel times.").assertIsDisplayed()
        compose.onNodeWithText("Trip to home · 2 via points").assertIsDisplayed()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllStartButtons() =
        onAllNodes(androidx.compose.ui.test.hasText("Start")).fetchSemanticsNodes().indices.map { i ->
            onAllNodes(androidx.compose.ui.test.hasText("Start"))[i]
        }
}
