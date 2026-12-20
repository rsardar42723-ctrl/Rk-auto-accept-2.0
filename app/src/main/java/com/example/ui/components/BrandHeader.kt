package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen

/**
 * Round RK logo above the app name. Tapping logo/name 5 times opens the
 * secret-code gate (admin). No visible admin entry anywhere else.
 */
@Composable
fun BrandHeader(
  onSecretTap: () -> Unit,
  modifier: Modifier = Modifier,
  logoSize: Dp = 84.dp,
  testTag: String = "brand_title",
) {
  var tapCount by remember { mutableIntStateOf(0) }
  var firstTapAtMs by remember { mutableLongStateOf(0L) }

  Column(
    modifier =
      modifier
        .pointerInput(Unit) {
          detectTapGestures(
            onTap = {
              // Single tap does nothing. Admin gate opens ONLY after exactly
              // 5 quick taps within a 2-second window from the first tap.
              val now = System.currentTimeMillis()
              if (tapCount == 0 || now - firstTapAtMs > 2000L) {
                tapCount = 1
                firstTapAtMs = now
              } else {
                tapCount += 1
              }
              if (tapCount >= 5) {
                tapCount = 0
                firstTapAtMs = 0L
                onSecretTap()
              }
            },
          )
        }
        .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Surface(
      shape = CircleShape,
      border = BorderStroke(2.dp, NeonGreen.copy(alpha = 0.8f)),
      color = NeonGreen.copy(alpha = 0.08f),
    ) {
      Image(
        painter = painterResource(id = R.drawable.rk_launcher_emblem_1796310171997),
        contentDescription = "RK logo",
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(logoSize).clip(CircleShape),
      )
    }
    Text(
      text = "RK AUTO ACCEPT",
      maxLines = 1,
      softWrap = false,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      style =
        MaterialTheme.typography.displaySmall.copy(
          fontSize = 32.sp,
          lineHeight = 42.sp,
          brush = Brush.horizontalGradient(listOf(NeonGreen, CyberCyan)),
          shadow = Shadow(color = NeonGreen.copy(alpha = 0.4f), blurRadius = 14f),
        ),
    )
  }
}
