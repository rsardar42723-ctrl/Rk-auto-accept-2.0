package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.AiControlUiState
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.voice.SpeechLanguage
import com.example.voice.VoiceStatus
import com.example.voice.VoiceUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiControlScreen(
  aiEnabled: Boolean,
  aiApiConfigured: Boolean,
  uiState: AiControlUiState,
  voiceState: VoiceUiState,
  microphoneGranted: Boolean,
  onToggleAiEnabled: (Boolean) -> Unit,
  onToggleVoice: (Boolean) -> Unit,
  onTalkToRk: () -> Unit,
  onSelectVoiceLanguage: (SpeechLanguage) -> Unit,
  onTestVoiceGreeting: () -> Unit,
  onRequestMicPermission: () -> Unit,
  onSendCommand: (String) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  var promptText by rememberSaveable { mutableStateOf("") }
  val samplePrompts =
    listOf(
      "Uber, Ola & Rapido ON kore min ₹120 set kor",
      "Yatri Sathi ON ar Porter OFF kor",
      "Aajker km ar earning summary dekhao",
    )

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("ai_control_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "RK AI",
            style =
              MaterialTheme.typography.headlineSmall.copy(
                brush = Brush.horizontalGradient(listOf(NeonGreen, CyberCyan)),
                shadow = Shadow(color = CyberCyan.copy(alpha = 0.4f), blurRadius = 12f),
              ),
          )
          Text(
            text = "RK COMMAND ASSISTANT • BANGLA / BANGLISH / ENGLISH",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
        }

        val badgeColor = if (aiApiConfigured) NeonGreen else SignalAmber
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = badgeColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
          modifier = Modifier.testTag("ai_api_badge"),
        ) {
          Text(
            text = if (aiApiConfigured) "GEMINI API LIVE" else "API KEY NEEDED",
            style = MaterialTheme.typography.labelSmall,
            color = badgeColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }
    }

    item {
      val voiceAccent =
        when (voiceState.status) {
          VoiceStatus.LISTENING_SINGLE,
          VoiceStatus.AWAITING_COMMAND,
          VoiceStatus.SPEAKING -> NeonGreen
          VoiceStatus.LISTENING_WAKE_WORD -> CyberCyan
          VoiceStatus.PERMISSION_REQUIRED,
          VoiceStatus.UNAVAILABLE -> SignalAmber
          VoiceStatus.OFF -> TextMuted
        }
      Card(
        modifier = Modifier.fillMaxWidth().testTag("rk_voice_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border =
          BorderStroke(
            1.2.dp,
            if (voiceState.enabled || voiceState.singleTurnActive) {
              voiceAccent.copy(alpha = 0.55f)
            } else {
              TerminalDivider
            },
          ),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(42.dp)) {
              Box(
                modifier =
                  Modifier.size(38.dp)
                    .blur(10.dp)
                    .background(
                      voiceAccent.copy(
                        alpha = if (voiceState.enabled || voiceState.singleTurnActive) 0.42f else 0.16f,
                      ),
                      shape = CircleShape,
                    ),
              )
              Icon(
                imageVector =
                  if (voiceState.enabled || voiceState.singleTurnActive) Icons.Filled.Mic else Icons.Filled.MicOff,
                contentDescription = "RK Voice Wake Word",
                tint = voiceAccent,
                modifier = Modifier.size(22.dp),
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "RK VOICE CHAT & WAKE-WORD",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
              )
              Text(
                text = voiceState.status.label,
                style = MaterialTheme.typography.labelSmall,
                color = voiceAccent,
              )
            }
            Switch(
              checked = voiceState.enabled,
              onCheckedChange = onToggleVoice,
              modifier = Modifier.testTag("toggle_rk_voice"),
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = ObsidianVoid,
                  checkedTrackColor = voiceAccent,
                  uncheckedThumbColor = TextMuted,
                  uncheckedTrackColor = ObsidianVoid,
                  uncheckedBorderColor = TerminalDivider,
                ),
            )
          }

          Text(
            text =
              "Smooth baat karne ke liye 'TALK TO RK' dabao (bina mic ON/OFF beep ke). Hands-free 'RK' switch optional hai.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "LANGUAGE:",
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
            )
            SpeechLanguage.entries.forEach { lang ->
              val selected = voiceState.language == lang
              AssistChip(
                onClick = { onSelectVoiceLanguage(lang) },
                label = { Text(lang.shortLabel, style = MaterialTheme.typography.labelSmall) },
                colors =
                  AssistChipDefaults.assistChipColors(
                    containerColor = if (selected) CyberCyan.copy(alpha = 0.22f) else ObsidianCardElevated,
                    labelColor = if (selected) CyberCyan else TextMuted,
                  ),
                border =
                  BorderStroke(
                    1.dp,
                    if (selected) CyberCyan.copy(alpha = 0.65f) else TerminalDivider,
                  ),
                modifier = Modifier.testTag("voice_lang_${lang.name.lowercase()}"),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = onTalkToRk,
              shape = RoundedCornerShape(10.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = if (voiceState.singleTurnActive) NeonGreen else CyberCyan,
                  contentColor = ObsidianVoid,
                ),
              modifier = Modifier.weight(1.2f).height(48.dp).testTag("btn_talk_to_rk"),
            ) {
              Icon(
                imageVector = Icons.Filled.Mic,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = if (voiceState.singleTurnActive) "LISTENING..." else "TALK TO RK",
                style = MaterialTheme.typography.labelMedium,
              )
            }

            if (!microphoneGranted) {
              OutlinedButton(
                onClick = onRequestMicPermission,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.7f)),
                modifier = Modifier.weight(0.9f).height(48.dp).testTag("btn_allow_voice_mic"),
              ) {
                Text("ALLOW MIC", style = MaterialTheme.typography.labelMedium, color = SignalAmber)
              }
            } else {
              OutlinedButton(
                onClick = onTestVoiceGreeting,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.55f)),
                modifier = Modifier.weight(0.9f).height(48.dp).testTag("btn_test_rk_voice"),
              ) {
                Icon(
                  imageVector = Icons.Filled.RecordVoiceOver,
                  contentDescription = null,
                  tint = CyberCyan,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("TEST VOICE", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
              }
            }
          }

          if (voiceState.lastHeard != null || voiceState.lastSpoken != null) {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(10.dp),
              color = ObsidianCardElevated,
              border = BorderStroke(1.dp, TerminalDivider),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                voiceState.lastHeard?.let { heard ->
                  Text(
                    text = "Heard: \"$heard\"",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan,
                  )
                }
                voiceState.lastSpoken?.let { spoken ->
                  Text(
                    text = "RK Replied: $spoken",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                  )
                }
              }
            }
          }
        }
      }
    }

    item {
      val noticeColor = if (aiApiConfigured) CyberCyan else SignalAmber
      Surface(
        modifier = Modifier.fillMaxWidth().testTag("ai_api_notice"),
        shape = RoundedCornerShape(14.dp),
        color = noticeColor.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, noticeColor.copy(alpha = 0.45f)),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Filled.Info,
            contentDescription = "Gemini API configuration status",
            tint = noticeColor,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text =
                if (aiApiConfigured) {
                  "Live Gemini API Active"
                } else {
                  "Add GEMINI_API_KEY in AI Studio Secrets"
                },
              style = MaterialTheme.typography.titleSmall,
              color = noticeColor,
            )
            Text(
              text =
                if (aiApiConfigured) {
                  "RK executes live changes across Uber, Porter, Rapido, Yatri Sathi, Ola, Filters & GPS via Gemini API."
                } else {
                  "Set GEMINI_API_KEY in the AI Studio Secrets panel and rebuild so RK can run live AI commands."
                },
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
          }
        }
      }
    }

    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, if (aiEnabled) CyberCyan.copy(alpha = 0.5f) else TerminalDivider),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.size(38.dp)) {
            Box(
              modifier =
                Modifier.size(34.dp)
                  .blur(8.dp)
                  .background(
                    (if (aiEnabled) CyberCyan else TextMuted).copy(alpha = 0.35f),
                    shape = CircleShape,
                  ),
            )
            Icon(
              imageVector = Icons.Filled.AutoAwesome,
              contentDescription = null,
              tint = if (aiEnabled) CyberCyan else TextMuted,
              modifier = Modifier.size(22.dp),
            )
          }
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "RK AI Assistant",
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
            )
            Text(
              text =
                when {
                  !aiEnabled -> "RK turned OFF by driver"
                  aiApiConfigured -> "RK active • Connected via Gemini API"
                  else -> "Waiting for GEMINI_API_KEY in Secrets"
                },
              style = MaterialTheme.typography.bodyMedium,
              color = TextMuted,
            )
          }
          Switch(
            checked = aiEnabled,
            onCheckedChange = onToggleAiEnabled,
            modifier = Modifier.testTag("toggle_ai_enabled"),
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = ObsidianVoid,
                checkedTrackColor = CyberCyan,
                uncheckedThumbColor = TextMuted,
                uncheckedTrackColor = ObsidianVoid,
                uncheckedBorderColor = TerminalDivider,
              ),
          )
        }
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "SAMPLE COMMANDS",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          samplePrompts.forEach { sample ->
            AssistChip(
              onClick = {
                promptText = sample
                if (aiEnabled) onSendCommand(sample)
              },
              label = { Text(sample, style = MaterialTheme.typography.labelSmall) },
              colors =
                AssistChipDefaults.assistChipColors(
                  containerColor = ObsidianCardElevated,
                  labelColor = CyberCyan,
                ),
              border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.35f)),
            )
          }
        }
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = promptText,
          onValueChange = { promptText = it },
          enabled = aiEnabled,
          label = { Text("Ask RK (e.g. Uber ON, min ₹120)") },
          singleLine = false,
          maxLines = 3,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = CyberCyan,
              unfocusedBorderColor = TerminalDivider,
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
              focusedLabelColor = CyberCyan,
              unfocusedLabelColor = TextMuted,
            ),
          modifier = Modifier.fillMaxWidth().testTag("ai_prompt_input"),
        )

        Button(
          onClick = { onSendCommand(promptText) },
          enabled = aiEnabled && promptText.isNotBlank() && uiState !is AiControlUiState.Loading,
          shape = RoundedCornerShape(12.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = CyberCyan,
              contentColor = ObsidianVoid,
            ),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_send_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("ASK RK", style = MaterialTheme.typography.titleSmall)
        }
      }
    }

    item {
      Card(
        modifier = Modifier.fillMaxWidth().testTag("ai_response_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCardElevated),
        border =
          BorderStroke(
            1.dp,
            when (uiState) {
              is AiControlUiState.Success -> CyberCyan.copy(alpha = 0.45f)
              is AiControlUiState.Error -> AlertCrimson.copy(alpha = 0.5f)
              else -> TerminalDivider
            },
          ),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          when (uiState) {
            AiControlUiState.Idle -> {
              Text(
                text = "RK STANDBY",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary,
              )
              Text(
                text =
                  if (aiEnabled) {
                    "Send a command above or say 'RK' to manage Uber, Porter, Filters, and GPS Tracking."
                  } else {
                    "RK AI Assistant is currently turned OFF."
                  },
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
              )
            }
            AiControlUiState.Loading -> {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                CircularProgressIndicator(
                  color = CyberCyan,
                  strokeWidth = 2.dp,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = "RK is thinking...",
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextSecondary,
                )
              }
            }
            is AiControlUiState.Success -> {
              Text(
                text = uiState.reply,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
              )
              uiState.appliedActionsSummary?.let { summary ->
                Text(
                  text = summary,
                  style = MaterialTheme.typography.labelSmall,
                  color = NeonGreen,
                )
              }
            }
            is AiControlUiState.Error -> {
              Text(
                text = uiState.message,
                style = MaterialTheme.typography.bodyMedium,
                color = AlertCrimson,
              )
            }
          }
        }
      }
    }

    item { Spacer(modifier = Modifier.height(12.dp)) }
  }
}
