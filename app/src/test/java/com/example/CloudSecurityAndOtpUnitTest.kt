package com.example

import com.example.data.RemotePolicySnapshot
import com.example.model.BroadcastPriority
import com.example.util.SecurityHashUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSecurityAndOtpUnitTest {

  @Test
  fun `alphanumeric OTP generation produces mixed-case safe codes and SHA-256 verification works`() {
    val otp = SecurityHashUtil.generateAlphanumericOtp(8)
    assertEquals(8, otp.length)
    assertTrue(otp.all { it.isLetterOrDigit() })

    val hash = SecurityHashUtil.sha256Hex(otp)
    assertEquals(64, hash.length)
    assertTrue(SecurityHashUtil.constantTimeEquals(SecurityHashUtil.sha256Hex(otp), hash))
    assertFalse(SecurityHashUtil.constantTimeEquals(SecurityHashUtil.sha256Hex("WRONG99"), hash))
  }

  @Test
  fun `salted admin secret hashing validates exact secret and rejects mismatches`() {
    val salt = SecurityHashUtil.generateSaltHex(16)
    assertEquals(32, salt.length)

    val expectedHash = SecurityHashUtil.hashSecretWithSalt("RkSecret#2026", salt)
    assertTrue(
      SecurityHashUtil.constantTimeEquals(
        SecurityHashUtil.hashSecretWithSalt("RkSecret#2026", salt),
        expectedHash,
      ),
    )
    assertFalse(
      SecurityHashUtil.constantTimeEquals(
        SecurityHashUtil.hashSecretWithSalt("wrongsecret", salt),
        expectedHash,
      ),
    )
  }

  @Test
  fun `remote policy snapshot enforces blocked maintenance and feature switches`() {
    val allowed = RemotePolicySnapshot(sessionAuthorized = true)
    assertTrue(allowed.canRunAutoAccept)
    assertTrue(allowed.canRunRouteTracking)

    val blocked = allowed.copy(userBlocked = true)
    assertFalse(blocked.canRunAutoAccept)
    assertFalse(blocked.canRunRouteTracking)

    val maintenance = allowed.copy(maintenanceMode = true)
    assertFalse(maintenance.canRunAutoAccept)
    assertFalse(maintenance.canRunRouteTracking)

    val autoOff = allowed.copy(autoAcceptEnabled = false)
    assertFalse(autoOff.canRunAutoAccept)
    assertTrue(autoOff.canRunRouteTracking)
  }

  @Test
  fun `broadcast priority deserializes safely with fallback`() {
    assertEquals(BroadcastPriority.ALERT, BroadcastPriority.safeFrom("alert"))
    assertEquals(BroadcastPriority.URGENT, BroadcastPriority.safeFrom("URGENT"))
    assertEquals(BroadcastPriority.INFO, BroadcastPriority.safeFrom("UNKNOWN_FUTURE_VALUE"))
  }
}
