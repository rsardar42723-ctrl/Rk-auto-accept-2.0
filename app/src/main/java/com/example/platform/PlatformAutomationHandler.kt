package com.example.platform

import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.PlatformType
import com.example.model.RideOffer
import com.example.model.UiNodeSnapshot

interface PlatformAutomationHandler {
  val platform: PlatformType
  val supportedPackageNames: Set<String>

  fun detectOffer(root: UiNodeSnapshot): RideOffer?

  fun findAcceptAction(root: UiNodeSnapshot): AcceptActionTarget?

  fun verifyAcceptance(root: UiNodeSnapshot, previousOffer: RideOffer): AcceptanceVerification

  fun isTripCompletedOrIdle(root: UiNodeSnapshot): Boolean
}

object PlatformHandlerRegistry {
  private val handlers: List<PlatformAutomationHandler> =
    listOf(
      UberDriverHandler(),
      PorterPartnerHandler(),
      RapidoCaptainHandler(),
      YatriSathiHandler(),
      OlaDriverHandler(),
    )

  fun forPlatform(platform: PlatformType): PlatformAutomationHandler {
    return handlers.first { it.platform == platform }
  }

  fun forPackageName(packageName: String?): PlatformAutomationHandler? {
    if (packageName.isNullOrBlank()) return null
    return handlers.firstOrNull { packageName in it.supportedPackageNames }
  }
}
