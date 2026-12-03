package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.SettingsRepository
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
  fun `app name and permission checks do not crash when denied`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("RK Auto Accept 2.0", context.getString(R.string.app_name))

    val perms = PermissionChecker.inspect(context)
    assertFalse(perms.accessibilityEnabled)
    assertFalse(perms.overlayGranted)
  }

  @Test
  fun `dashboard renders branding toggles master switch and navigates tabs`() {
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("brand_title").assertIsDisplayed()
    composeTestRule.onNodeWithText("RK AUTO ACCEPT 2.0").assertIsDisplayed()

    val repo = SettingsRepository.getInstance(ApplicationProvider.getApplicationContext())
    assertFalse(repo.masterEnabled.value)

    // Toggle Master Switch ON and verify state updates cleanly without crashing
    composeTestRule.onNodeWithTag("master_power_toggle").performClick()
    composeTestRule.waitForIdle()
    assertTrue(repo.masterEnabled.value)

    // Toggle Master Switch OFF
    composeTestRule.onNodeWithTag("master_power_toggle").performClick()
    composeTestRule.waitForIdle()
    assertFalse(repo.masterEnabled.value)

    // Navigate to Filters tab
    composeTestRule.onNodeWithTag("nav_tab_filters").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("input_min_fare").assertIsDisplayed()

    // Navigate to Permissions tab
    composeTestRule.onNodeWithTag("nav_tab_permissions").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_perm_accessibility").assertIsDisplayed()

    // Navigate to Sim Lab and run a simulated Rapido offer
    composeTestRule.onNodeWithTag("nav_tab_simulator").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_sim_rapido_slide_pass").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("simulation_last_report").assertIsDisplayed()
    assertEquals(1, repo.dailyStats.value.acceptedCount)
  }
}
