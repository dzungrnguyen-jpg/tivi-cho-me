package vn.tivichome.helper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import vn.tivichome.shared.model.ChannelItem
import vn.tivichome.shared.weather.WeatherRepository
import vn.tivichome.shared.weather.WeatherSnapshot

private val textShadow = Shadow(
    color = Color(0xCC000000),
    offset = Offset(2f, 2f),
    blurRadius = 8f
)

@Composable
fun TvHomeScreen(
    uiState: TvHomeUiState,
    onChannelClick: (ChannelItem) -> Unit,
    onAppClick: (InstalledTvApp) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0B1320))) {
        // 1. Hình nền toàn màn hình (Coil có cache offline)
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(uiState.effectiveWallpaperModel)
                .crossfade(true)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .build(),
            contentDescription = "Wallpaper",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Lớp phủ gradient nhẹ phía trên và dưới giúp chữ trắng & nút nổi bật rõ nét
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x88000000),
                        0.32f to Color(0x22000000),
                        0.62f to Color(0x22000000),
                        1.0f to Color(0xB8000000)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 36.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // === HÀNG TRÊN: Góc trái (Đồng hồ + Lịch Âm + Tết + Thời tiết) | Góc phải (Wi-Fi + Firebase + Cài đặt) ===
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    ClockAndCalendarBlock(uiState = uiState)
                    WeatherWidgetBlock(weather = uiState.weather)
                }

                TopRightStatusBlock(
                    uiState = uiState,
                    onOpenSettings = onOpenSettings
                )
            }

            // === CẠNH DƯỚI: Hàng 1 (Kênh TV FPT Play) + Hàng 2 (Ứng dụng đã cài trên TV) ===
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hàng 1: Kênh TV FPT Play dạng viên thuốc bo tròn nền trắng/sáng
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    items(uiState.config.channels, key = { it.id.ifBlank { it.name } }) { channel ->
                        ChannelPillCard(
                            channel = channel,
                            isActive = uiState.tvState.currentChannelId.equals(channel.id, ignoreCase = true),
                            onClick = { onChannelClick(channel) }
                        )
                    }
                }

                // Hàng 2: Ứng dụng đã cài trên TV
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    items(uiState.visibleApps, key = { it.packageName }) { app ->
                        AppPillCard(
                            app = app,
                            onClick = { onAppClick(app) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClockAndCalendarBlock(uiState: TvHomeUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = uiState.timeText,
            style = TextStyle(
                color = Color.White,
                fontSize = 74.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = 2.sp,
                shadow = textShadow
            )
        )
        Text(
            text = uiState.solarDateText,
            style = TextStyle(
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                shadow = textShadow
            )
        )
        Text(
            text = uiState.lunarInfo.formattedLunarLine,
            style = TextStyle(
                color = Color(0xFFF5F5F5),
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                shadow = textShadow
            )
        )
        Text(
            text = uiState.lunarInfo.formattedTetLine,
            style = TextStyle(
                color = Color(0xFFFFE082),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                shadow = textShadow
            )
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 2.dp)
        ) {
            Text(
                text = uiState.config.locationName,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    shadow = textShadow
                )
            )
            Icon(
                imageVector = Icons.Default.LocationOn,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun WeatherWidgetBlock(weather: WeatherSnapshot?) {
    if (weather == null) return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(top = 8.dp)
    ) {
        Text(
            text = WeatherRepository.weatherEmoji(weather.weatherCode),
            fontSize = 36.sp
        )
        Text(
            text = "${weather.currentTemp}°C",
            style = TextStyle(
                color = Color.White,
                fontSize = 34.sp,
                fontWeight = FontWeight.Medium,
                shadow = textShadow
            )
        )
        Text(
            text = "${weather.todayMax}° / ${weather.todayMin}°",
            style = TextStyle(
                color = Color(0xFFE0E0E0),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                shadow = textShadow
            )
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            weather.forecast4Days.forEach { day ->
                Text(
                    text = "${day.dayLabel} ${day.maxTemp}°",
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        shadow = textShadow
                    )
                )
            }
        }
    }
}

@Composable
private fun TopRightStatusBlock(
    uiState: TvHomeUiState,
    onOpenSettings: () -> Unit
) {
    var settingsFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (settingsFocused) 1.15f else 1f,
        animationSpec = spring(),
        label = "settingsScale"
    )

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Wi-Fi status pill
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0x66000000)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (uiState.isWifiConnected) Icons.Default.Wifi else Icons.Default.WifiOff,
                    contentDescription = "Wi-Fi",
                    tint = if (uiState.isWifiConnected) Color(0xFF81C784) else Color(0xFFEF5350),
                    modifier = Modifier.size(24.dp)
                )
            }

            // Firebase status pill
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0x66000000)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (uiState.isFirebaseConnected) Icons.Default.CloudDone else Icons.Default.CloudOff,
                    contentDescription = "Firebase",
                    tint = if (uiState.isFirebaseConnected) Color(0xFF4FC3F7) else Color(0xFFFFB74D),
                    modifier = Modifier.size(24.dp)
                )
            }

            // Nút Cài đặt (hỗ trợ D-Pad focus)
            Box(
                modifier = Modifier
                    .scale(scale)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (settingsFocused) Color.White else Color(0x88000000))
                    .border(
                        width = if (settingsFocused) 3.dp else 1.dp,
                        color = if (settingsFocused) Color(0xFFFFD54F) else Color(0x55FFFFFF),
                        shape = CircleShape
                    )
                    .onFocusChanged { settingsFocused = it.isFocused }
                    .focusable()
                    .clickable { onOpenSettings() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Cài đặt",
                    tint = if (settingsFocused) Color(0xFF102030) else Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Text(
            text = uiState.config.familyTitle,
            style = TextStyle(
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                shadow = textShadow
            )
        )
        Text(
            text = "Phòng: ${uiState.roomId}",
            style = TextStyle(
                color = Color(0xFFE0E0E0),
                fontSize = 14.sp,
                shadow = textShadow
            )
        )

        // Cảnh báo trực quan trên TV nếu thiếu 1 trong 3 quyền ADB
        if (!uiState.permissionHealth.allHealthy()) {
            Surface(
                color = Color(0xDDC62828),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, Color(0xFFFFCDD2))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Thiếu ${uiState.permissionHealth.missingPermissionsVietnamese().size} quyền hệ thống",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelPillCard(
    channel: ChannelItem,
    isActive: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.10f else 1.0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "channelScale"
    )
    val context = LocalContext.current

    Surface(
        modifier = Modifier
            .scale(scale)
            .width(126.dp)
            .height(66.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() },
        shape = RoundedCornerShape(50),
        color = Color(0xF5FFFFFF),
        shadowElevation = if (focused) 14.dp else 4.dp,
        border = when {
            focused -> BorderStroke(3.5.dp, Color(0xFFFFD54F))
            isActive -> BorderStroke(2.5.dp, Color(0xFF29B6F6))
            else -> BorderStroke(1.dp, Color(0x44FFFFFF))
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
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
                    modifier = Modifier.fillMaxSize(),
                    error = {
                        ChannelTextFallback(channel.name)
                    },
                    loading = {
                        ChannelTextFallback(channel.name)
                    }
                )
            } else {
                ChannelTextFallback(channel.name)
            }
        }
    }
}

@Composable
private fun ChannelTextFallback(name: String) {
    Text(
        text = name,
        color = Color(0xFF0D47A1),
        fontSize = 18.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun AppPillCard(
    app: InstalledTvApp,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.10f else 1.0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "appScale"
    )
    val iconBitmap = remember(app.packageName, app.icon) {
        app.icon?.let { drawableToBitmap(it).asImageBitmap() }
    }

    Surface(
        modifier = Modifier
            .scale(scale)
            .width(142.dp)
            .height(64.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() },
        shape = RoundedCornerShape(50),
        color = if (focused) Color(0xF5FFFFFF) else Color(0xCC1E293B),
        shadowElevation = if (focused) 12.dp else 4.dp,
        border = BorderStroke(
            width = if (focused) 3.dp else 1.dp,
            color = if (focused) Color(0xFFFFD54F) else Color(0x44FFFFFF)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = app.label,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                )
            }
            Text(
                text = app.label,
                color = if (focused) Color(0xFF0F172A) else Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return drawable.bitmap
    }
    val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 96
    val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 96
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bmp
}
