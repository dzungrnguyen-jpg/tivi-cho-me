package vn.tivichome.remote

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import vn.tivichome.shared.model.ChannelItem
import kotlin.math.roundToInt

@Composable
fun RemoteScreen(
    uiState: RemoteUiState,
    onOpenChannel: (ChannelItem) -> Unit,
    onVolumeUp: () -> Unit,
    onVolumeDown: () -> Unit,
    onToggleMute: () -> Unit,
    onSetVolume: (Int) -> Unit,
    onGoHome: () -> Unit,
    onGoBack: () -> Unit,
    onPowerOff: () -> Unit,
    onWakeScreen: () -> Unit,
    onSendWol: () -> Unit,
    onOpenAdmin: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0C1424))
            .padding(16.dp)
    ) {
        val isTabletLandscape = maxWidth >= 720.dp

        if (isTabletLandscape) {
            // === BỐ CỤC 2 CỘT CHO XIAOMI PAD 7 MÀN HÌNH NGANG ===
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatusHeaderCard(uiState = uiState, onOpenAdmin = onOpenAdmin)
                    PermissionAlertBanner(uiState = uiState)
                    ChannelGridSection(
                        channels = uiState.config.channels,
                        activeChannelId = uiState.tvState.currentChannelId,
                        columns = 3,
                        onOpenChannel = onOpenChannel,
                        modifier = Modifier.weight(1f)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    HardwareControlsCard(
                        uiState = uiState,
                        onVolumeUp = onVolumeUp,
                        onVolumeDown = onVolumeDown,
                        onToggleMute = onToggleMute,
                        onSetVolume = onSetVolume,
                        onGoHome = onGoHome,
                        onGoBack = onGoBack,
                        onPowerOff = onPowerOff,
                        onWakeScreen = onWakeScreen,
                        onSendWol = onSendWol
                    )
                }
            }
        } else {
            // === BỐ CỤC 1 CỘT GỌN GÀNG CHO ĐIỆN THOẠI 4G/5G ===
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                StatusHeaderCard(uiState = uiState, onOpenAdmin = onOpenAdmin)
                PermissionAlertBanner(uiState = uiState)

                // Lưới kênh TV (chiều cao linh hoạt theo số kênh)
                val rows = ((uiState.config.channels.size + 2) / 3).coerceAtLeast(1)
                val gridHeight = (rows * 114).dp.coerceAtMost(460.dp)
                ChannelGridSection(
                    channels = uiState.config.channels,
                    activeChannelId = uiState.tvState.currentChannelId,
                    columns = 3,
                    onOpenChannel = onOpenChannel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(gridHeight)
                )

                HardwareControlsCard(
                    uiState = uiState,
                    onVolumeUp = onVolumeUp,
                    onVolumeDown = onVolumeDown,
                    onToggleMute = onToggleMute,
                    onSetVolume = onSetVolume,
                    onGoHome = onGoHome,
                    onGoBack = onGoBack,
                    onPowerOff = onPowerOff,
                    onWakeScreen = onWakeScreen,
                    onSendWol = onSendWol
                )
            }
        }
    }
}

@Composable
private fun StatusHeaderCard(
    uiState: RemoteUiState,
    onOpenAdmin: () -> Unit
) {
    val tvOnline = uiState.tvState.isRecentlyOnline()
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF162238),
        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (tvOnline) Color(0xFF4CAF50) else Color(0xFFEF5350))
                    )
                    Column {
                        Text(
                            text = uiState.config.familyTitle,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = (if (tvOnline) "TV Đang Online" else "TV Đang Offline") +
                                " • Phòng: ${uiState.roomId}" +
                                if (uiState.tvState.currentChannelName.isNotBlank()) {
                                    " • Kênh: ${uiState.tvState.currentChannelName}"
                                } else "",
                            color = if (tvOnline) Color(0xFFA5D6A7) else Color(0xFFFFAB91),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                IconButton(
                    onClick = onOpenAdmin,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF233554))
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Quản trị kênh & Cài đặt",
                        tint = Color.White
                    )
                }
            }

            // Tiến trình Accessibility realtime từ TV
            val statusText = uiState.tvState.statusMessage.ifBlank { uiState.localFeedback }
            if (statusText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0E182A),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Trạng thái TV: $statusText",
                        color = Color(0xFF81D4FA),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionAlertBanner(uiState: RemoteUiState) {
    val perms = uiState.tvState.permissions
    // Chỉ hiện cảnh báo đỏ khi đã từng nhận heartbeat từ TV và có ít nhất 1 quyền bị tắt
    if (uiState.tvState.heartbeatTimestamp == 0L || perms.allHealthy()) return

    val missing = perms.missingPermissionsVietnamese()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFB71C1C),
        border = BorderStroke(2.dp, Color(0xFFFF8A80)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "Cảnh báo quyền TV",
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "CẢNH BÁO: TV TCL ĐANG BỊ TẮT QUYỀN ADB!",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                )
                Text(
                    text = "Thiếu: ${missing.joinToString(", ")}. Hãy chạy lại script setup_tcl_tv hoặc bật lại trên TV.",
                    color = Color(0xFFFFEBEE),
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun ChannelGridSection(
    channels: List<ChannelItem>,
    activeChannelId: String,
    columns: Int,
    onOpenChannel: (ChannelItem) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier,
        contentPadding = PaddingValues(2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(channels, key = { it.id.ifBlank { it.name } }) { channel ->
            val isActive = activeChannelId.equals(channel.id, ignoreCase = true)
            RemoteChannelCard(
                channel = channel,
                isActive = isActive,
                onClick = { onOpenChannel(channel) }
            )
        }
    }
}

@Composable
private fun RemoteChannelCard(
    channel: ChannelItem,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(102.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFFFDFEFE),
        shadowElevation = if (isActive) 10.dp else 3.dp,
        border = if (isActive) {
            BorderStroke(4.dp, Color(0xFF00B0FF))
        } else {
            BorderStroke(1.dp, Color(0x33000000))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (channel.logoUrl.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(channel.logoUrl)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build(),
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(48.dp)
                        .fillMaxWidth(),
                    error = {
                        Text(
                            text = channel.name,
                            color = Color(0xFF0D47A1),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                    }
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = channel.name,
                    color = Color(0xFF0F172A),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = channel.name,
                    color = Color(0xFF0D47A1),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HardwareControlsCard(
    uiState: RemoteUiState,
    onVolumeUp: () -> Unit,
    onVolumeDown: () -> Unit,
    onToggleMute: () -> Unit,
    onSetVolume: (Int) -> Unit,
    onGoHome: () -> Unit,
    onGoBack: () -> Unit,
    onPowerOff: () -> Unit,
    onWakeScreen: () -> Unit,
    onSendWol: () -> Unit
) {
    var sliderVal by remember { mutableFloatStateOf(uiState.tvState.volumePercent.toFloat()) }
    LaunchedEffect(uiState.tvState.volumePercent) {
        sliderVal = uiState.tvState.volumePercent.toFloat()
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF162238),
        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Điều khiển Âm lượng & Nguồn TV",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            // Thanh trượt âm lượng
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (uiState.tvState.isMuted) "Âm lượng: Đang tắt tiếng" else "Âm lượng: ${sliderVal.roundToInt()}%",
                        color = Color(0xFFB3E5FC),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Slider(
                    value = sliderVal,
                    onValueChange = { sliderVal = it },
                    onValueChangeFinished = { onSetVolume(sliderVal.roundToInt()) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF29B6F6),
                        activeTrackColor = Color(0xFF29B6F6)
                    )
                )
            }

            // Nút Giảm / Tắt tiếng / Tăng âm lượng
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onVolumeDown,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A5F))
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeDown, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("NHỎ", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.tvState.isMuted) Color(0xFFD32F2F) else Color(0xFF37474F)
                    )
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("TẮT TIẾNG", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onVolumeUp,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0))
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("TO", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Nút Home & Back
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onGoHome,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00695C))
                ) {
                    Icon(Icons.Default.Home, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("MÀN HÌNH CHÍNH", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onGoBack,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF455A64))
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("QUAY LẠI", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Nút Bật TV & Tắt màn hình TV
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onWakeScreen,
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Icon(Icons.Default.WbSunny, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("BẬT TV", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }

                Button(
                    onClick = onPowerOff,
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828))
                ) {
                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("TẮT TV", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            // Nút Wake-on-LAN riêng (khi dùng chung Wi-Fi nhà và đã cấu hình MAC TV)
            if (uiState.config.tvMacAddress.isNotBlank()) {
                OutlinedButton(
                    onClick = onSendWol,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFF4FC3F7))
                ) {
                    Icon(Icons.Default.Wifi, contentDescription = null, tint = Color(0xFF4FC3F7))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Gửi Wake-on-LAN (${uiState.config.tvMacAddress})",
                        color = Color(0xFF4FC3F7),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
