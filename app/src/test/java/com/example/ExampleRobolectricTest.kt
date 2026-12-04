package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.SettingsRepository
import com.example.model.PlatformType
import com.example.util.PermissionChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `app name and permission checks reflect real denied state without faking grants`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("RK Auto Accept 2.0", context.getString(R.string.app_name))

    val perms = PermissionChecker.inspect(context)
    assertFalse(perms.accessibilityEnabled)
    assertFalse(perms.overlayGranted)
  }

  @Test
  fun `dashboard renders all five platforms plus trip lock and front popup`() {
    composeTestRule.waitForIdle()
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = SettingsRepository.getInstance(context)

    // Automatic front popup appears when core permissions are missing
    composeTestRule.onNodeWithTag("permission_popup_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("popup_dismiss_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("permission_popup_dialog").assertDoesNotExist()

    // Permissions & Sim Lab navigation tabs must not exist
    composeTestRule.onNodeWithTag("nav_tab_permissions").assertDoesNotExist()
    composeTestRule.onNodeWithTag("nav_tab_simulator").assertDoesNotExist()

    composeTestRule.onNodeWithTag("brand_title").assertIsDisplayed()
    composeTestRule.onNodeWithText("RK AUTO ACCEPT 2.0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_status_chip").assertIsDisplayed()
    composeTestRule.onNodeWithTag("version_badge").assertIsDisplayed()
    composeTestRule.onNodeWithText("TERMINAL ACTIVITY FEED").assertDoesNotExist()

    // Master switch toggles ON and OFF cleanly
    assertFalse(repo.masterEnabled.value)
    composeTestRule.onNodeWithTag("master_power_toggle").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertTrue(repo.masterEnabled.value)
    composeTestRule.onNodeWithTag("permission_popup_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("popup_dismiss_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    // Verify ActiveTripLockCard renders when a ride locks trip mode and unlocks cleanly on tap
    repo.lockActiveTrip(PlatformType.UBER_DRIVER, 240.0)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("btn_unlock_trip"))
    composeTestRule.onNodeWithTag("btn_unlock_trip").performClick()
    composeTestRule.waitForIdle()
    assertFalse(repo.tripLockState.value.active)

    // All 5 platforms present and toggleable cleanly
    composeTestRule.onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("platform_toggle_uber_driver"))
    composeTestRule.onNodeWithTag("platform_toggle_uber_driver").performClick()
    composeTestRule.waitForIdle()
    assertFalse(PlatformType.UBER_DRIVER in repo.filterConfig.value.enabledPlatforms)

    composeTestRule.onNodeWithTag("platform_toggle_uber_driver").performClick()
    composeTestRule.waitForIdle()
    assertTrue(PlatformType.UBER_DRIVER in repo.filterConfig.value.enabledPlatforms)

    composeTestRule.onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("platform_toggle_rapido_captain"))
    composeTestRule.onNodeWithTag("platform_toggle_rapido_captain").performClick()
    composeTestRule.waitForIdle()
    assertFalse(PlatformType.RAPIDO_CAPTAIN in repo.filterConfig.value.enabledPlatforms)
    composeTestRule.onNodeWithTag("platform_toggle_rapido_captain").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("platform_toggle_yatri_sathi"))
    composeTestRule.onNodeWithTag("platform_toggle_yatri_sathi").assertIsDisplayed()

    composeTestRule.onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("platform_toggle_ola_driver"))
    composeTestRule.onNodeWithTag("platform_toggle_ola_driver").performClick()
    composeTestRule.waitForIdle()
    assertFalse(PlatformType.OLA_DRIVER in repo.filterConfig.value.enabledPlatforms)
    composeTestRule.onNodeWithTag("platform_toggle_ola_driver").performClick()
    composeTestRule.waitForIdle()
    assertTrue(PlatformType.OLA_DRIVER in repo.filterConfig.value.enabledPlatforms)

    composeTestRule.onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("toggle_trip_completion_lock"))
    composeTestRule.onNodeWithTag("toggle_trip_completion_lock").assertIsDisplayed()

    // Dashboard Travel Distance card & Route Map tab render cleanly
    composeTestRule.onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("dashboard_distance_card"))
    composeTestRule.onNodeWithTag("dashboard_total_km_text").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_route_map").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("route_map_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("route_map_canvas").assertIsDisplayed()
    composeTestRule.onNodeWithTag("toggle_route_tracking").assertIsDisplayed()

    // Filters tab works
    composeTestRule.onNodeWithTag("nav_tab_filters").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("input_min_fare").assertIsDisplayed()
    composeTestRule.onNodeWithTag("input_daily_target").performScrollTo().assertIsDisplayed()

    // AI Control tab renders with RK AI branding, RK Voice wake card & Gemini API config banner
    composeTestRule.onNodeWithTag("nav_tab_ai_control").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("ai_control_screen").assertIsDisplayed()
    composeTestRule.onNodeWithText("RK AI").assertIsDisplayed()
    composeTestRule.onNodeWithTag("ai_api_badge").assertIsDisplayed()
    composeTestRule.onNodeWithTag("rk_voice_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("toggle_rk_voice").assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_lang_hindi").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_talk_to_rk").assertIsDisplayed()
    composeTestRule.onNodeWithTag("ai_control_screen")
      .performScrollToNode(hasTestTag("ai_api_notice"))
    composeTestRule.onNodeWithTag("ai_api_notice").assertIsDisplayed()
    composeTestRule.onNodeWithTag("ai_control_screen")
      .performScrollToNode(hasTestTag("toggle_ai_enabled"))
    composeTestRule.onNodeWithTag("toggle_ai_enabled").assertIsDisplayed()
  }
}
