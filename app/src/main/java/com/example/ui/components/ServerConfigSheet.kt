package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ServerProfile
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerConfigSheet(
    targetServer: ServerProfile?,
    onDismiss: () -> Unit,
    onSaveConfig: (serverId: String, rawConfig: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onClearConfig: (serverId: String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var configText by remember(targetServer?.id) {
        mutableStateOf(targetServer?.wireGuardConfigText.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { content ->
                if (!content.isNullOrBlank()) {
                    configText = content
                    validationError = null
                } else {
                    validationError = "فایل انتخاب‌شده خالی است."
                }
            }.onFailure {
                validationError = "خطا در خواندن فایل کانفیگ."
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDark,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Key, contentDescription = null, tint = NeonViolet)
                Column {
                    Text(
                        text = targetServer?.let { "تنظیم کانفیگ ${it.nameFa}" } ?: "افزودن سرور جدید",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "فقط کانفیگ واقعی و مجاز WireGuard (.conf) را وارد کنید. اطلاعات به‌صورت محلی ذخیره می‌شوند.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            OutlinedButton(
                onClick = { filePicker.launch(arrayOf("*/*")) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pick_conf_file_button"),
                border = BorderStroke(1.dp, ElectricPurple),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonViolet)
            ) {
                Icon(Icons.Outlined.FileOpen, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("انتخاب فایل .conf از حافظه دستگاه")
            }

            OutlinedTextField(
                value = configText,
                onValueChange = {
                    configText = it
                    validationError = null
                },
                label = { Text("متن پیکربندی WireGuard ([Interface] / [Peer])") },
                placeholder = {
                    Text(
                        "[Interface]\nPrivateKey = ...\nAddress = 10.x.x.x/32\n\n[Peer]\nPublicKey = ...\nEndpoint = host:51820\nAllowedIPs = 0.0.0.0/0, ::/0",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = TextMuted
                        )
                    )
                },
                textStyle = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    color = TextPrimary
                ),
                minLines = 7,
                maxLines = 11,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wireguard_config_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceCard,
                    unfocusedContainerColor = SurfaceCard,
                    focusedBorderColor = NeonViolet,
                    unfocusedBorderColor = SurfaceStroke
                )
            )

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = CrimsonAlert
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (targetServer?.isConfigured == true) {
                    OutlinedButton(
                        onClick = {
                            onClearConfig(targetServer.id)
                            onDismiss()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("clear_config_button"),
                        border = BorderStroke(1.dp, CrimsonAlert),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("حذف")
                    }
                }

                Button(
                    onClick = {
                        val id = targetServer?.id ?: "new_custom"
                        onSaveConfig(id, configText) { result ->
                            if (result.isSuccess) {
                                onDismiss()
                            } else {
                                validationError = result.exceptionOrNull()?.localizedMessage
                                    ?: "فرمت کانفیگ WireGuard معتبر نیست."
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_config_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                ) {
                    Text("اعتبارسنجی و ذخیره کانفیگ")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
