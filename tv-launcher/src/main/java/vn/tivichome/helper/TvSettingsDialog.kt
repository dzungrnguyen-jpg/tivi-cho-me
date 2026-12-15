package vn.tivichome.helper

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import vn.tivichome.shared.model.ChannelItem
import vn.tivichome.shared.model.DefaultChannels

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvSettingsDialog(
    uiState: TvHomeUiState,
    onDismiss: () -> Unit,
    onSaveRoom: (roomId: String, firebaseUrl: String) -> Unit,
    onUpdateWallpaperUrl: (String) -> Unit,
    onResetFamilyWallpaper: () -> Unit,
    onPickLocalWallpaper: () -> Unit,
    onMoveChannelUp: (Int) -> Unit,
    onMoveChannelDown: (Int) -> Unit,
    onMoveChannelTop: (Int) -> Unit,
    onDeleteChannel: (String) -> Unit,
    onAddChannel: (ChannelItem) -> Unit,
    onToggleAppHidden: (String) -> Unit
) {
    val context = LocalContext.current
    var roomIdInput by remember { mutableStateOf(uiState.roomId) }
    var firebaseUrlInput by remember { mutableStateOf(uiState.firebaseUrlOverride) }
    var wallpaperUrlInput by remember { mutableStateOf(uiState.config.wallpaperUrl) }
    var customChannelName by remember { mutableStateOf("") }
    var customChannelSlug by remember { mutableStateOf("") }

    val existingIds = remember(uiState.config.channels) {
        uiState.config.channels.map { it.id.lowercase() }.toSet()
    }
    val availablePresets = remember(existingIds) {
        DefaultChannels.ITEMS.filter { it.id.lowercase() !in existingIds }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .heightIn(max = 620.dp),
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
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                        ) {
                            Text("Đóng", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 1. QUẢN LÝ & SẮP XẾP KÊNH TV (Đưa lên đầu / Lên / Xuống / Xóa / Thêm)
                item {
                    Text(
                        text = "1. Sắp xếp, Xóa & Thêm kênh TV (${uiState.config.channels.size} kênh)",
                        color = Color(0xFFFFD54F),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }

                itemsIndexed(uiState.config.channels, key = { _, ch -> ch.id.ifBlank { ch.name } }) { index, ch ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1D2940), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${index + 1}. ${ch.name}",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            enabled = index > 0,
                            onClick = { onMoveChannelTop(index) }
                        ) {
                            Text("Lên đầu", color = Color.White, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            enabled = index > 0,
                            onClick = { onMoveChannelUp(index) }
                        ) {
                            Text("↑ Lên", color = Color.White, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            enabled = index < uiState.config.channels.lastIndex,
                            onClick = { onMoveChannelDown(index) }
                        ) {
                            Text("↓ Xuống", color = Color.White, fontSize = 12.sp)
                        }
                        Button(
                            onClick = { onDeleteChannel(ch.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828))
                        ) {
                            Text("Xóa", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }

                // Thêm nhanh kênh có sẵn (nếu đã xóa bớt hoặc muốn thêm THVL2/THVL3...)
                if (availablePresets.isNotEmpty()) {
                    item {
                        Text(
                            text = "Thêm nhanh kênh FPT Play có sẵn:",
                            color = Color(0xFF90CAF9),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availablePresets.forEach { preset ->
                                OutlinedButton(
                                    onClick = { onAddChannel(preset) },
                                    border = BorderStroke(1.dp, Color(0xFF4FC3F7))
                                ) {
                                    Text("+ ${preset.name}", color = Color.White, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                // Tự thêm 1 kênh bất kỳ khác
                item {
                    Surface(
                        color = Color(0xFF1A253A),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Hoặc tự thêm kênh mới bất kỳ:",
                                color = Color(0xFF90CAF9),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = customChannelName,
                                    onValueChange = { customChannelName = it },
                                    label = { Text("Tên kênh (vd: THVL4 HD)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = customChannelSlug,
                                    onValueChange = { customChannelSlug = it },
                                    label = { Text("Slug FPT Play (vd: vinh-long-4)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Button(
                                enabled = customChannelName.isNotBlank(),
                                onClick = {
                                    val cleanName = customChannelName.trim()
                                    val slug = customChannelSlug.trim().trimStart('/')
                                    val deepLink = when {
                                        slug.startsWith("http") -> slug
                                        slug.isNotBlank() -> "https://fptplay.vn/xem-truyen-hinh/$slug"
                                        else -> ""
                                    }
                                    onAddChannel(
                                        ChannelItem(
                                            id = cleanName.lowercase().replace(Regex("[^a-z0-9]"), ""),
                                            name = cleanName,
                                            fptKeyword = cleanName,
                                            aliases = listOf(cleanName),
                                            deepLinkUri = deepLink
                                        )
                                    )
                                    customChannelName = ""
                                    customChannelSlug = ""
                                }
                            ) {
                                Text("+ Thêm kênh này")
                            }
                        }
                    }
                }

                item { HorizontalDivider(color = Color(0x33FFFFFF)) }

                // 2. Hình nền TV
                item {
                    Text(
                        text = "2. Hình nền TV",
                        color = Color(0xFF90CAF9),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onResetFamilyWallpaper,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                        ) {
                            Text("Dùng ảnh gia đình mặc định")
                        }
                        OutlinedButton(onClick = onPickLocalWallpaper) {
                            Text("Chọn ảnh trong máy TV", color = Color.White)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = wallpaperUrlInput,
                        onValueChange = { wallpaperUrlInput = it },
                        label = { Text("Hoặc dán URL hình nền (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(onClick = { onUpdateWallpaperUrl(wallpaperUrlInput) }) {
                        Text("Áp dụng URL hình nền", color = Color.White)
                    }
                }

                item { HorizontalDivider(color = Color(0x33FFFFFF)) }

                // 3. Kết nối Room ID & Trạng thái quyền ADB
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
                                text = "3. Sức khỏe quyền hệ thống (ADB)",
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

                item {
                    Text(
                        text = "4. Ghép nối Firebase (Room ID)",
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
                        label = { Text("Firebase Database URL (để trống nếu dùng bản nhúng sẵn)") },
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

                // 5. Hiện / Ẩn ứng dụng ở Hàng 2
                item {
                    Text(
                        text = "5. Hiện / Ẩn ứng dụng ở hàng dưới cùng",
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
