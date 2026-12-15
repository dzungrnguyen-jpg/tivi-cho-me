package vn.tivichome.helper

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun TvSettingsDialog(
    uiState: TvHomeUiState,
    onDismiss: () -> Unit,
    onSaveRoom: (roomId: String, firebaseUrl: String) -> Unit,
    onUpdateWallpaperUrl: (String) -> Unit,
    onPickLocalWallpaper: () -> Unit,
    onToggleAppHidden: (String) -> Unit
) {
    val context = LocalContext.current
    var roomIdInput by remember { mutableStateOf(uiState.roomId) }
    var firebaseUrlInput by remember { mutableStateOf(uiState.firebaseUrlOverride) }
    var wallpaperUrlInput by remember { mutableStateOf(uiState.config.wallpaperUrl) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .heightIn(max = 580.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF131C2E),
            tonalElevation = 12.dp
        ) {
            LazyColumn(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Cài đặt Tivi Của Mẹ",
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(onClick = onDismiss) {
                            Text("Đóng", color = Color.White)
                        }
                    }
                }

                // 1. Trạng thái 3 quyền hệ thống
                item {
                    Surface(
                        color = Color(0xFF1D2940),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Kiểm tra sức khỏe quyền hệ thống (ADB)",
                                color = Color(0xFFFFD54F),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            val p = uiState.permissionHealth
                            PermissionRow("1. Quyền Trợ năng (FptAccessibilityService)", p.isAccessibilityEnabled)
                            PermissionRow("2. Quyền Hiển thị trên app khác (Overlay)", p.canDrawOverlays)
                            PermissionRow("3. Bỏ qua tối ưu hóa pin (Battery Whitelist)", p.isIgnoringBatteryOptimizations)

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                }) {
                                    Text("Mở Trợ năng", color = Color.White, fontSize = 13.sp)
                                }
                                OutlinedButton(onClick = {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                }) {
                                    Text("Mở Overlay", color = Color.White, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                // 2. Ghép nối Room ID & Firebase URL
                item {
                    Text(
                        text = "Kết nối Firebase (Ghép nối với Tablet / Điện thoại 4G)",
                        color = Color(0xFF90CAF9),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = roomIdInput,
                        onValueChange = { roomIdInput = it },
                        label = { Text("Mã phòng gia đình (Room ID)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = firebaseUrlInput,
                        onValueChange = { firebaseUrlInput = it },
                        label = { Text("Firebase Database URL (để trống nếu dùng google-services.json)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onSaveRoom(roomIdInput, firebaseUrlInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1976D2))
                    ) {
                        Text("Lưu kết nối phòng")
                    }
                }

                item { HorizontalDivider(color = Color(0x33FFFFFF)) }

                // 3. Hình nền TV
                item {
                    Text(
                        text = "Hình nền TV",
                        color = Color(0xFF90CAF9),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = wallpaperUrlInput,
                        onValueChange = { wallpaperUrlInput = it },
                        label = { Text("URL hình nền (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { onUpdateWallpaperUrl(wallpaperUrlInput) }) {
                            Text("Áp dụng URL hình nền")
                        }
                        OutlinedButton(onClick = onPickLocalWallpaper) {
                            Text("Chọn ảnh trong máy TV", color = Color.White)
                        }
                    }
                }

                item { HorizontalDivider(color = Color(0x33FFFFFF)) }

                // 4. Hiện / Ẩn ứng dụng ở Hàng 2
                item {
                    Text(
                        text = "Hiện / Ẩn ứng dụng ở hàng dưới cùng",
                        color = Color(0xFF90CAF9),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }

                items(uiState.installedApps, key = { it.packageName }) { app ->
                    val isVisible = app.packageName !in uiState.config.hiddenAppPackages
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1A253A), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(app.packageName, color = Color(0xFF94A3B8), fontSize = 12.sp)
                        }
                        Checkbox(
                            checked = isVisible,
                            onCheckedChange = { onToggleAppHidden(app.packageName) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = Color.White, fontSize = 14.sp)
        Text(
            text = if (granted) "ĐÃ BẬT" else "CHƯA BẬT",
            color = if (granted) Color(0xFF81C784) else Color(0xFFEF5350),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
    }
}
