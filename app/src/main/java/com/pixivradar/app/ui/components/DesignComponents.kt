package com.pixivradar.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.request.ImageRequest
import coil.compose.AsyncImage
import com.pixivradar.app.pixiv.PixivIllust
import com.pixivradar.app.ui.theme.RadarColors
import com.pixivradar.app.ui.theme.RadarElevation
import com.pixivradar.app.ui.theme.RadarRadius
import com.pixivradar.app.ui.theme.RadarSpacing
import com.pixivradar.app.ui.theme.RadarType

@Composable
fun RadarBadge(
    text: String,
    fg: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(RadarRadius.Pill)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = RadarType.Badge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp)
        )
    }
}

@Composable
fun NaiAvailabilityBadge(
    tag: String?,
    postCount: Int?,
    modifier: Modifier = Modifier,
    glassOverlay: Boolean = false
) {
    if (tag.isNullOrBlank() && postCount == null) return
    val count = postCount ?: 0
    val (label, fg, bg) = when {
        count >= 50 -> Triple(
            "NAI 稳出 · ${count}图",
            if (glassOverlay) Color(0xFF6EE7B7) else RadarColors.HumanFg,
            if (glassOverlay) Color(0xCC0D1B17) else RadarColors.HumanBg
        )
        count > 0 -> Triple(
            "图量偏少 · ${count}图",
            if (glassOverlay) Color(0xFFFCD34D) else RadarColors.AmberFg,
            if (glassOverlay) Color(0xCC1F180A) else RadarColors.AmberBg
        )
        else -> Triple(
            "Danbooru 未收录",
            if (glassOverlay) Color(0xFFD6D3D1) else RadarColors.Muted,
            if (glassOverlay) Color(0xBB1C1917) else RadarColors.Soft
        )
    }
    RadarBadge(text = label, fg = fg, bg = bg, modifier = modifier)
}

@Composable
fun MonoTagCopyChip(
    formattedTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.heightIn(min = RadarSpacing.TouchTarget).semantics { role = Role.Button; contentDescription = "复制标签 $formattedTag" }.pressable(onClick),
        color = RadarColors.Soft,
        shape = RoundedCornerShape(RadarRadius.Small),
        border = BorderStroke(1.dp, RadarColors.Border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = formattedTag,
                color = RadarColors.Accent,
                fontSize = RadarType.Caption,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "复制标签",
                tint = RadarColors.Muted,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
fun RadarFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val bg by animateColorAsState(
        targetValue = if (selected) RadarColors.Accent else RadarColors.Soft,
        animationSpec = tween(180),
        label = "chipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) RadarColors.OnAccent else RadarColors.Muted,
        animationSpec = tween(180),
        label = "chipFg"
    )
    Surface(
        modifier = modifier
            .heightIn(min = RadarSpacing.TouchTarget)
            .clip(RoundedCornerShape(RadarRadius.Pill))
            .semantics { role = Role.Button; this.selected = selected; contentDescription = label }
            .pressable(onClick),
        shape = RoundedCornerShape(RadarRadius.Pill),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = RadarSpacing.Lg, vertical = RadarSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                color = fg,
                fontSize = RadarType.Caption,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ArtistAvatar(
    url: String,
    imageLoader: ImageLoader,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(300).build(),
        contentDescription = null,
        imageLoader = imageLoader,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(RadarColors.Soft)
            .border(1.dp, RadarColors.Border, CircleShape)
    )
}

/**
 * Editorial Asymmetric Bento Collage:
 * - 3+ works: 1 tall hero artwork on the left (58%) + 2 stacked works on the right (42%)
 * - 2 works: 2 balanced gallery frames
 * - 1 work: 1 wide showcase frame
 */
@Composable
fun BentoIllustCollage(
    illusts: List<PixivIllust>,
    imageLoader: ImageLoader,
    onIllustClick: (PixivIllust) -> Unit,
    modifier: Modifier = Modifier,
    topLeftOverlay: (@Composable () -> Unit)? = null
) {
    if (illusts.isEmpty()) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(RadarRadius.Medium))
            .background(RadarColors.Soft)
    ) {
        when (illusts.size) {
            1 -> {
                GalleryImageTile(
                    illust = illusts[0],
                    imageLoader = imageLoader,
                    onClick = { onIllustClick(illusts[0]) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                )
            }
            2 -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    illusts.take(2).forEach { illust ->
                        GalleryImageTile(
                            illust = illust,
                            imageLoader = imageLoader,
                            onClick = { onIllustClick(illust) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
            else -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(236.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    GalleryImageTile(
                        illust = illusts[0],
                        imageLoader = imageLoader,
                        onClick = { onIllustClick(illusts[0]) },
                        modifier = Modifier
                            .weight(1.35f)
                            .fillMaxHeight()
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        GalleryImageTile(
                            illust = illusts[1],
                            imageLoader = imageLoader,
                            onClick = { onIllustClick(illusts[1]) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                        GalleryImageTile(
                            illust = illusts[2],
                            imageLoader = imageLoader,
                            onClick = { onIllustClick(illusts[2]) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            }
        }

        if (topLeftOverlay != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                topLeftOverlay()
            }
        }
    }
}

@Composable
private fun GalleryImageTile(
    illust: PixivIllust,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(RadarColors.Soft)
            .pressable(onClick)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(illust.imageUrls.bestPreview).crossfade(300).build(),
            contentDescription = illust.title,
            imageLoader = imageLoader,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (illust.totalBookmarks > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0x77000000))
                        )
                    )
            )
            Text(
                text = "♥ ${illust.totalBookmarks}",
                color = Color.White,
                fontSize = RadarType.Badge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 7.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
fun SampleIllustStrip(
    illusts: List<PixivIllust>,
    imageLoader: ImageLoader,
    onIllustClick: (PixivIllust) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(RadarRadius.Medium)),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        illusts.take(3).forEach { illust ->
            GalleryImageTile(
                illust = illust,
                imageLoader = imageLoader,
                onClick = { onIllustClick(illust) },
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(0.84f)
            )
        }
        repeat((3 - illusts.size.coerceAtMost(3)).coerceAtLeast(0)) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun EmptyPlaceholderCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = RadarColors.Card,
        shape = RoundedCornerShape(RadarRadius.Large),
        tonalElevation = 0.dp,
        shadowElevation = RadarElevation.Card,
        border = BorderStroke(1.dp, RadarColors.Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (icon != null) {
                Surface(
                    color = RadarColors.AccentBg,
                    shape = RoundedCornerShape(RadarRadius.Medium),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = RadarColors.Accent,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            Text(
                text = title,
                color = RadarColors.Ink,
                fontSize = RadarType.Title,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(RadarSpacing.Sm))
            Text(
                text = subtitle,
                color = RadarColors.Muted,
                fontSize = RadarType.Body,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )
            if (primaryActionLabel != null && onPrimaryAction != null) {
                Spacer(Modifier.height(18.dp))
                CapsuleButton(
onClick = onPrimaryAction,
modifier = Modifier.fillMaxWidth(),
style = CapsuleStyle.PRIMARY
) {
                    Text(primaryActionLabel, fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
            if (secondaryActionLabel != null && onSecondaryAction != null) {
                Spacer(Modifier.height(RadarSpacing.Sm))
                CapsuleButton(
onClick = onSecondaryAction,
modifier = Modifier.fillMaxWidth(),
style = CapsuleStyle.SECONDARY
) {
                    Text(secondaryActionLabel, color = RadarColors.Ink, fontSize = RadarType.Body, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun SettingsGroupSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = RadarColors.Muted,
            fontSize = RadarType.Caption,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
        )
        Surface(
            color = RadarColors.Card,
            shape = RoundedCornerShape(RadarRadius.Medium),
            border = BorderStroke(1.dp, RadarColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content
            )
        }
    }
}

@Composable
fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    onClick: () -> Unit,
    showDivider: Boolean = true,
    tint: Color = RadarColors.Accent
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = RadarSpacing.TouchTarget)
                .semantics { role = Role.Button; contentDescription = title }
                .clickable(onClick = onClick)
                .padding(horizontal = RadarSpacing.Card, vertical = RadarSpacing.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = tint.copy(alpha = 0.12f),
                shape = RoundedCornerShape(RadarRadius.Small),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(RadarSpacing.Md))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = RadarColors.Ink, fontSize = RadarType.Body, fontWeight = FontWeight.Medium)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, color = RadarColors.Muted, fontSize = RadarType.Caption, lineHeight = 16.sp)
                }
            }
            if (!trailingText.isNullOrBlank()) {
                Text(
                    text = trailingText,
                    color = RadarColors.Muted,
                    fontSize = RadarType.Caption,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = RadarColors.Dim,
                modifier = Modifier.size(18.dp)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                color = RadarColors.Border,
                thickness = 0.5.dp,
                modifier = Modifier.padding(start = 60.dp)
            )
        }
    }
}

@Composable
fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    showDivider: Boolean = true
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = RadarColors.AccentBg,
                shape = RoundedCornerShape(RadarRadius.Small),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = RadarColors.Accent, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(RadarSpacing.Md))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = RadarColors.Ink, fontSize = RadarType.Body, fontWeight = FontWeight.Medium)
                Text(subtitle, color = RadarColors.Muted, fontSize = RadarType.Caption, lineHeight = 16.sp)
            }
            Spacer(Modifier.width(RadarSpacing.Sm))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = RadarColors.OnAccent,
                    checkedTrackColor = RadarColors.Accent,
                    uncheckedThumbColor = RadarColors.Muted,
                    uncheckedTrackColor = RadarColors.Soft,
                    uncheckedBorderColor = RadarColors.BorderStrong
                )
            )
        }
        if (showDivider) {
            HorizontalDivider(
                color = RadarColors.Border,
                thickness = 0.5.dp,
                modifier = Modifier.padding(start = 60.dp)
            )
        }
    }
}

/** Unified sheet top bar: close button always at the trailing end, 48dp target. */
@Composable
fun SheetTopBar(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(RadarSpacing.Md))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = RadarColors.Ink,
                fontSize = RadarType.Title,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = RadarColors.Muted,
                    fontSize = RadarType.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (actions != null) actions()
        IconButton(onClick = onDismiss, modifier = Modifier.size(RadarSpacing.TouchTarget)) {
            Icon(Icons.Default.Close, contentDescription = "关闭", tint = RadarColors.Ink)
        }
    }
}

/** Ranking position badge; top 3 get medal colors. */
@Composable
fun RankBadge(rank: Int, modifier: Modifier = Modifier) {
    val bg = when (rank) {
        1 -> Color(0xE6B8860B)
        2 -> Color(0xE66B7280)
        3 -> Color(0xE69A5B2E)
        else -> Color(0xCC1C1917)
    }
    Surface(modifier = modifier, color = bg, shape = RoundedCornerShape(RadarRadius.Pill)) {
        Text(
            text = "#$rank",
            color = Color.White,
            fontSize = RadarType.Badge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = RadarSpacing.Sm, vertical = RadarSpacing.Xs)
        )
    }
}

/** Press feedback: gentle scale-down with spring release (200-350ms feel). */
@Composable
fun Modifier.pressable(onClick: () -> Unit): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )
    val dim by animateFloatAsState(targetValue = if (pressed) 0.82f else 1f, animationSpec = tween(150), label = "pressDim")
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale; alpha = dim }
        .pointerInput(onClick) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    try { awaitRelease() } finally { pressed = false }
                },
                onTap = { onClick() }
            )
        }
}

/** Staggered list entrance: fade + slight rise, delay capped for long lists. */
@Composable
fun Modifier.staggeredEntrance(index: Int): Modifier {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay((index.coerceAtMost(8) * 40).toLong())
        visible = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(300),
        label = "entranceAlpha"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 24f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "entranceOffset"
    )
    return this.alpha(alpha).graphicsLayer { translationY = offsetY }
}

/** Sheet entrance: slide up + fade. */
@Composable
fun Modifier.sheetEntrance(): Modifier {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(250),
        label = "sheetAlpha"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 80f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "sheetOffset"
    )
    return this.alpha(alpha).graphicsLayer { translationY = offsetY }
}

enum class CapsuleStyle { PRIMARY, SECONDARY, GHOST }

/**
 * iOS-style capsule button: full pill radius, roomy padding, soft fill
 * (solid primary / translucent secondary / ghost), no hard border,
 * spring press scale + dim feedback via [pressable].
 */
@Composable
fun CapsuleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: CapsuleStyle = CapsuleStyle.PRIMARY,
    content: @Composable () -> Unit
) {
    val bg = when (style) {
        CapsuleStyle.PRIMARY -> if (enabled) RadarColors.Accent else RadarColors.Accent.copy(alpha = 0.4f)
        CapsuleStyle.SECONDARY -> RadarColors.Soft
        CapsuleStyle.GHOST -> Color.Transparent
    }
    Surface(
        modifier = modifier
            .heightIn(min = RadarSpacing.TouchTarget)
            .clip(RoundedCornerShape(RadarRadius.Pill))
            .semantics { role = Role.Button }
            .then(if (enabled) Modifier.pressable(onClick) else Modifier),
        color = bg,
        shape = RoundedCornerShape(RadarRadius.Pill)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = RadarSpacing.Xl, vertical = RadarSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides when (style) {
                    CapsuleStyle.PRIMARY -> RadarColors.OnAccent
                    else -> RadarColors.Accent
                }
            ) { content() }
        }
    }
}
