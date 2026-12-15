package vn.tivichome.remote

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import vn.tivichome.shared.model.ChannelItem
import vn.tivichome.shared.model.DefaultChannels
import vn.tivichome.shared.model.LauncherConfig
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminConfigDialog(
    uiState: RemoteUiState,
    onDismiss: () -> Unit,
    onSaveRoomPairing: (roomId: String, firebaseUrl: String) -> Unit,
    onSaveChannels: (List<ChannelItem>) -> Unit,
    onSaveRemoteConfig: (
        wallpaperUrl: String,
        tvMacAddress: String,
        locationName: String,
        familyTitle: String,
        sleepMode: String
    ) -> Unit
) {
    var roomId by remember { mutableStateOf(uiState.roomId) }
    var firebaseUrl by remember { mutableStateOf(uiState.firebaseUrlOverride) }
    var wallpaperUrl by remember { mutableStateOf(uiState.config.wallpaperUrl) }
    var tvMac by remember { mutableStateOf(uiState.config.tvMacAddress) }
    var locationName by remember { mutableStateOf(uiState.config.locationName) }
    var familyTitle by remember { mutableStateOf(uiState.config.familyTitle) }
    var sleepMode by remember { mutableStateOf(uiState.config.sleepMode) }

    val channelList = remember(uiState.config.channels) {
        mutableStateListOf<ChannelItem>().apply { addAll(uiState.config.channels) }
    }

    var editingChannel by remember { mutableStateOf<ChannelItem?>(null) }
    var isAddingNew by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF131C2E)
        ) {
            LazyColumn(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Quản trị Kênh & Cấu hình TV",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(onClick = onDismiss) {
                            Text("Đóng", color = Color.White)
                        }
                    }
                }

                // 1. Ghép nối Room ID
                item {
                    Text("1. Ghép nối Gia đình (Room ID)", color = Color(0xFF90CAF9), fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = roomId,
                        onValueChange = { roomId = it },
                        label = { Text("Room ID (ví dụ: tivi-cho-me)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = firebaseUrl,
                        onValueChange = { firebaseUrl = it },
                        label = { Text("Firebase Database URL (tùy chọn)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { onSaveRoomPairing(roomId, firebaseUrl) }) {
                        Text("Lưu ghép nối Room ID")
                    }
                }

                item { HorizontalDivider(color = Color(0x33FFFFFF)) }

                // 2. Cấu hình TV từ xa (Hình nền, MAC Wake-on-LAN, Địa điểm)
                item {
                    Text("2. Cấu hình TV từ xa", color = Color(0xFF90CAF9), fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = wallpaperUrl,
                        onValueChange = { wallpaperUrl = it },
                        label = { Text("URL hình nền TV") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = tvMac,
                        onValueChange = { tvMac = it },
                        label = { Text("Địa chỉ MAC TV TCL (cho Wake-on-LAN, vd: AA:BB:CC:DD:EE:FF)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = locationName,
                            onValueChange = { locationName = it },
                            label = { Text("Tên địa điểm") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = familyTitle,
                            onValueChange = { familyTitle = it },
                            label = { Text("Tiêu đề gia đình") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { sleepMode = LauncherConfig.SLEEP_MODE_BLACK_SCREEN }
                        ) {
                            Text(
                                text = if (sleepMode == LauncherConfig.SLEEP_MODE_BLACK_SCREEN) "✓ Ngủ màn hình đen (Giữ Wi-Fi)" else "Ngủ màn hình đen",
                                color = Color.White,
                                fontSize = 12.sp
                            )
                        }
                        OutlinedButton(
                            onClick = { sleepMode = LauncherConfig.SLEEP_MODE_SYSTEM }
                        ) {
                            Text(
                                text = if (sleepMode == LauncherConfig.SLEEP_MODE_SYSTEM) "✓ Khóa màn hình hệ thống" else "Khóa màn hình hệ thống",
                                color = Color.White,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            onSaveRemoteConfig(wallpaperUrl, tvMac, locationName, familyTitle, sleepMode)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00897B))
                    ) {
                        Text("Đẩy cấu hình lên TV ngay")
                    }
                }

                item { HorizontalDivider(color = Color(0x33FFFFFF)) }

                // 3. Quản lý danh sách kênh FPT Play (Thêm / Sửa / Xóa / Sắp xếp)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "3. Danh sách kênh FPT Play (${channelList.size})",
                            color = Color(0xFF90CAF9),
                            fontWeight = FontWeight.Bold
                        )
                        Button(
                            onClick = {
                                isAddingNew = true
                                editingChannel = ChannelItem(
                                    id = UUID.randomUUID().toString().take(8),
                                    channelNumber = channelList.size + 1,
                                    delayMs = 2200L,
                                    sortOrder = channelList.size
                                )
                            }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Text("Thêm kênh")
                        }
                    }
                }

                itemsIndexed(channelList, key = { _, ch -> ch.id.ifBlank { ch.name } }) { index, channel ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1C2942), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${index + 1}. ${channel.name}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = "Từ khóa: ${channel.fptKeyword} • Trễ: ${channel.delayMs}ms",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                        }
                        OutlinedButton(
                            enabled = index > 0,
                            onClick = {
                                if (index > 0) {
                                    val item = channelList.removeAt(index)
                                    channelList.add(0, item)
                                    onSaveChannels(channelList.toList())
                                }
                            }
                        ) {
                            Text("Đầu", color = Color.White, fontSize = 11.sp)
                        }
                        IconButton(
                            enabled = index > 0,
                            onClick = {
                                if (index > 0) {
                                    val item = channelList.removeAt(index)
                                    channelList.add(index - 1, item)
                                    onSaveChannels(channelList.toList())
                                }
                            }
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Lên", tint = Color.White)
                        }
                        IconButton(
                            enabled = index < channelList.lastIndex,
                            onClick = {
                                if (index < channelList.lastIndex) {
                                    val item = channelList.removeAt(index)
                                    channelList.add(index + 1, item)
                                    onSaveChannels(channelList.toList())
                                }
                            }
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Xuống", tint = Color.White)
                        }
                        IconButton(onClick = {
                            isAddingNew = false
                            editingChannel = channel
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = "Sửa", tint = Color(0xFF64B5F6))
                        }
                        IconButton(onClick = {
                            channelList.removeAt(index)
                            onSaveChannels(channelList.toList())
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = Color(0xFFEF5350))
                        }
                    }
                }

                // Thêm nhanh các kênh FPT Play có sẵn (vd: THVL2 HD, THVL3 HD...)
                item {
                    val existing = channelList.map { it.id.lowercase() }.toSet()
                    val presets = DefaultChannels.ITEMS.filter { it.id.lowercase() !in existing }
                    if (presets.isNotEmpty()) {
                        Text(
                            text = "Thêm nhanh kênh có sẵn:",
                            color = Color(0xFF90CAF9),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { preset ->
                                OutlinedButton(
                                    onClick = {
                                        channelList.add(preset.copy(sortOrder = channelList.size))
                                        onSaveChannels(channelList.toList())
                                    },
                                    border = BorderStroke(1.dp, Color(0xFF4FC3F7))
                                ) {
                                    Text("+ ${preset.name}", color = Color.White, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingChannel?.let { target ->
        ChannelEditorDialog(
            initial = target,
            isNew = isAddingNew,
            onDismiss = { editingChannel = null },
            onSave = { saved ->
                if (isAddingNew) {
                    channelList.add(saved)
                } else {
                    val idx = channelList.indexOfFirst { it.id == saved.id }
                    if (idx >= 0) channelList[idx] = saved
                }
                onSaveChannels(channelList.toList())
                editingChannel = null
            }
        )
    }
}

@Composable
private fun ChannelEditorDialog(
    initial: ChannelItem,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ChannelItem) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var logoUrl by remember { mutableStateOf(initial.logoUrl) }
    var fptKeyword by remember { mutableStateOf(initial.fptKeyword) }
    var aliasesText by remember { mutableStateOf(initial.aliases.joinToString(", ")) }
    var deepLinkUri by remember { mutableStateOf(initial.deepLinkUri) }
    var channelNumber by remember { mutableStateOf(initial.channelNumber.toString()) }
    var delayMs by remember { mutableStateOf(initial.delayMs.toString()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF1A2438)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isNew) "Thêm kênh FPT Play" else "Sửa kênh ${initial.name}",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên hiển thị (vd: VTV1 HD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fptKeyword,
                    onValueChange = { fptKeyword = it },
                    label = { Text("Từ khóa nhận diện FPT Play (fptKeyword)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = aliasesText,
                    onValueChange = { aliasesText = it },
                    label = { Text("Từ khóa phụ (cách nhau dấu phẩy, vd: VTV1, VTV 1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = logoUrl,
                    onValueChange = { logoUrl = it },
                    label = { Text("URL logo kênh (PNG/SVG)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = deepLinkUri,
                    onValueChange = { deepLinkUri = it },
                    label = { Text("Deep Link FPT Play (vd: https://fptplay.vn/xem-truyen-hinh/vtv3-hd)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = channelNumber,
                        onValueChange = { channelNumber = it },
                        label = { Text("Số kênh") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = delayMs,
                        onValueChange = { delayMs = it },
                        label = { Text("Độ trễ (ms)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onDismiss) {
                        Text("Hủy", color = Color.White)
                    }
                    Spacer(Modifier.padding(6.dp))
                    Button(
                        enabled = name.isNotBlank(),
                        onClick = {
                            val aliases = aliasesText.split(",")
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                            onSave(
                                initial.copy(
                                    name = name.trim(),
                                    fptKeyword = fptKeyword.trim().ifEmpty { name.trim() },
                                    aliases = aliases,
                                    logoUrl = logoUrl.trim(),
                                    deepLinkUri = deepLinkUri.trim(),
                                    channelNumber = channelNumber.toIntOrNull() ?: 0,
                                    delayMs = (delayMs.toLongOrNull() ?: 2200L).coerceIn(500L, 6000L)
                                )
                            )
                        }
                    ) {
                        Text("Lưu kênh")
                    }
                }
            }
        }
    }
}
