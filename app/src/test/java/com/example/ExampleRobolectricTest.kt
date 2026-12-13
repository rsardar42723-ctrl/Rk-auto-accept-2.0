package com.example

import android.app.Application
import android.content.Context
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.SettingsRepository
import com.example.model.PlatformType
import com.example.ui.MainViewModel
import com.example.ui.theme.RkAutoAcceptTheme
import com.example.util.ConnectivityMonitor
import com.example.util.CrashDiagnostics
import com.example.util.PermissionChecker
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  private val firebaseInitRule =
    object : ExternalResource() {
      override fun before() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
          FirebaseApp.initializeApp(context)
            ?: FirebaseApp.initializeApp(
              context,
              FirebaseOptions.Builder()
                .setProjectId("gen-lang-client-0485617871")
                .setApplicationId("1:1234567890:android:robolectrictest")
                .setApiKey("robolectric-test-key")
                .build(),
            )
        }
      }
    }

  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @get:Rule
  val ruleChain: RuleChain = RuleChain.outerRule(firebaseInitRule).around(composeTestRule)

  @Before
  fun setUp() {
    ConnectivityMonitor.testConnectivityOverride = true
  }

  @After
  fun tearDown() {
    ConnectivityMonitor.testConnectivityOverride = null
  }

  @Test
  fun `app name and permission checks reflect real denied state without faking grants`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("RK Auto Accept 2.0", context.getString(R.string.app_name))

    val perms = PermissionChecker.inspect(context)
    assertFalse(perms.accessibilityEnabled)
    assertFalse(perms.overlayGranted)
  }

  @Test
  fun `mandatory internet gate, self-signup login OTP error, and separate admin gate render properly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val monitor = ConnectivityMonitor.getInstance(context)

    // 1. Offline mode blocks core usage with clear screen
    ConnectivityMonitor.testConnectivityOverride = false
    monitor.refresh()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("no_internet_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_retry_connection").assertIsDisplayed()

    // 2. Restore online and retry -> opens self-signup Login screen
    ConnectivityMonitor.testConnectivityOverride = true
    composeTestRule.onNodeWithTag("btn_retry_connection").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("user_login_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("login_or_divider").assertDoesNotExist()
    composeTestRule.onNodeWithTag("login_email_input").assertDoesNotExist()
    composeTestRule.onNodeWithTag("login_phone_input").performScrollTo().performTextInput("9876543210")
    composeTestRule.onNodeWithTag("btn_send_otp").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    // Should prompt for Google Sign-In with Phone Number provided
    composeTestRule.onNodeWithTag("login_error_text").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Please sign in with Google above first to verify your account.").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_google_sign_in").performScrollTo().assertIsDisplayed()

    // No visible Admin Portal or Secret Code hint, and no small helper subtexts on login screen
    composeTestRule.onNodeWithText("Admin Portal (Secret Code Required)").assertDoesNotExist()
    composeTestRule.onNodeWithText("SELF-SIGNUP & DRIVER VERIFICATION").assertDoesNotExist()
    composeTestRule.onNodeWithText("Alphanumeric keypad active • Letters and numbers accepted").assertDoesNotExist()
    composeTestRule.onNodeWithText("OTP").assertIsDisplayed()

    // OTP field accepts mixed alphanumeric characters and rejects wrong/empty OTP with "Invalid OTP"
    composeTestRule.onNodeWithTag("login_otp_input").performScrollTo().performTextInput("AbC123")
    composeTestRule.onNodeWithTag("btn_verify_otp").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("login_error_text").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Invalid OTP").assertIsDisplayed()

    // 3. Silent 5-tap gesture on login brand title opens separate AdminAuthScreen
    composeTestRule.onNodeWithTag("login_brand_title").performScrollTo()
    repeat(5) {
      composeTestRule.onNodeWithTag("login_brand_title").performTouchInput { click() }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_auth_screen").assertIsDisplayed()
    composeTestRule.onNodeWithText("Separate management portal").assertDoesNotExist()
    composeTestRule.onNodeWithTag("admin_secret_input").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_enter_reset_secret").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_back_from_admin_auth").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("user_login_screen").assertIsDisplayed()
  }

  @Test
  fun `admin controls remain locked until Admin Secret Code is verified`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val remoteControl = com.example.data.RemoteControlStateHolder.getInstance(context)
    remoteControl.setAdminSessionVerified(false)

    val adminViewModel =
      com.example.ui.AdminViewModel(
        adminUid = "test-admin",
        connectivityMonitor = ConnectivityMonitor.getInstance(context),
        syncRepository = com.example.data.FirebaseSyncRepository(context),
        remoteControl = remoteControl,
      )

    adminViewModel.publishBroadcast("Title", "Message", com.example.model.BroadcastPriority.INFO)
    assertEquals("Admin Secret Code verification required.", adminViewModel.feedbackMessage.value)

    adminViewModel.saveGlobalAppConfig(
      autoAcceptEnabled = false,
      routeTrackingEnabled = false,
      broadcastsEnabled = false,
      maintenanceMode = true,
      maintenanceMessage = "Test",
    )
    assertEquals("Admin Secret Code verification required.", adminViewModel.feedbackMessage.value)

    adminViewModel.replyToFeedback("f1", com.example.model.FeedbackStatus.RESOLVED, "Done")
    assertEquals("Admin Secret Code verification required.", adminViewModel.feedbackMessage.value)

    adminViewModel.resetUserOtp(com.example.model.UserRecord(userId = "u1"))
    assertEquals("Admin Secret Code verification required.", adminViewModel.feedbackMessage.value)

    adminViewModel.deleteUser(com.example.model.UserRecord(userId = "u1"))
    assertEquals("Admin Secret Code verification required.", adminViewModel.feedbackMessage.value)
    assertFalse(remoteControl.isAdminSessionVerifiedNow())
  }

  @Test
  fun `normal user dashboard renders three platforms trip lock filters map and zero admin or uber UI`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val repo = SettingsRepository.getInstance(app)
    val vm = MainViewModel(app)

    composeTestRule.activityRule.scenario.onActivity { activity ->
      activity.setContent {
        RkAutoAcceptTheme {
          RkNormalUserContent(viewModel = vm)
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("permission_popup_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("popup_dismiss_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("permission_popup_dialog").assertDoesNotExist()

    // Admin Dashboard, Uber, Ola, AI, Voice UI must not exist in normal user view
    composeTestRule.onNodeWithTag("admin_dashboard_screen").assertDoesNotExist()
    composeTestRule.onNodeWithTag("platform_toggle_uber_driver").assertDoesNotExist()
    composeTestRule.onNodeWithTag("platform_toggle_ola_driver").assertDoesNotExist()
    composeTestRule.onNodeWithTag("nav_tab_ai_control").assertDoesNotExist()

    composeTestRule.onNodeWithTag("brand_title").assertIsDisplayed()
    composeTestRule.onNodeWithText("RK AUTO ACCEPT 2.0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("version_badge").assertIsDisplayed()

    // Master switch toggles ON cleanly while online
    assertFalse(repo.masterEnabled.value)
    composeTestRule.onNodeWithTag("master_power_toggle").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertTrue(repo.masterEnabled.value)
    composeTestRule.onNodeWithTag("permission_popup_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("popup_dismiss_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    // ActiveTripLockCard renders and unlocks
    repo.lockActiveTrip(PlatformType.PORTER_PARTNER, 240.0)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("btn_unlock_trip"))
    composeTestRule.onNodeWithTag("btn_unlock_trip").performClick()
    composeTestRule.waitForIdle()
    assertFalse(repo.tripLockState.value.active)

    // All 3 platforms present and toggleable
    for (platform in PlatformType.entries) {
      val tag = "platform_toggle_${platform.name.lowercase()}"
      composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag(tag))
      composeTestRule.onNodeWithTag(tag).performClick()
      composeTestRule.waitForIdle()
      assertFalse(platform in repo.filterConfig.value.enabledPlatforms)
      composeTestRule.onNodeWithTag(tag).performClick()
      composeTestRule.waitForIdle()
      assertTrue(platform in repo.filterConfig.value.enabledPlatforms)
    }

    composeTestRule.onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("dashboard_distance_card"))
    composeTestRule.onNodeWithTag("dashboard_total_km_text").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_route_map").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("route_map_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("route_map_canvas").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_filters").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("input_min_fare").assertIsDisplayed()
    composeTestRule.onNodeWithText("Set minimum fare & distance rules").assertDoesNotExist()

    // Account, Profile, Settings, Feedback, Help & Account Management tab
    composeTestRule.onNodeWithTag("nav_tab_account").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("account_settings_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("account_profile_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_edit_contact").assertIsDisplayed()

    composeTestRule.onNodeWithTag("account_settings_screen")
      .performScrollToNode(hasTestTag("account_settings_card"))
    composeTestRule.onNodeWithTag("switch_sound_alert").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_view_diagnostics").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("account_settings_screen")
      .performScrollToNode(hasTestTag("account_feedback_card"))
    composeTestRule.onNodeWithTag("btn_submit_feedback").assertIsDisplayed()

    composeTestRule.onNodeWithTag("account_settings_screen")
      .performScrollToNode(hasTestTag("account_help_card"))
    composeTestRule.onNodeWithTag("help_topic_permissions").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("account_settings_screen")
      .performScrollToNode(hasTestTag("account_management_card"))
    composeTestRule.onNodeWithTag("btn_account_logout").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_account_delete_account").assertIsDisplayed()
  }

  @Test
  fun `crash diagnostics records and clears fatal crash summaries safely`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    CrashDiagnostics.clear(context)
    assertEquals(null, CrashDiagnostics.getLastCrashSummary(context))

    CrashDiagnostics.recordCrash(context, "main", IllegalStateException("Test startup failure"))
    val saved = CrashDiagnostics.getLastCrashSummary(context)
    assertTrue(saved != null && saved.contains("IllegalStateException") && saved.contains("Test startup failure"))

    CrashDiagnostics.clear(context)
    assertEquals(null, CrashDiagnostics.getLastCrashSummary(context))
  }
}
