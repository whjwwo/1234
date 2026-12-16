package com.pixivradar.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import kotlinx.coroutines.launch
import com.pixivradar.app.pixiv.CreatorTypeFilter
import com.pixivradar.app.pixiv.DanbooruPostRange
import com.pixivradar.app.pixiv.DiscoveredArtistCard
import com.pixivradar.app.pixiv.DiscoveryMode
import com.pixivradar.app.pixiv.NaiTagFormat
import com.pixivradar.app.pixiv.NicheLevel
import com.pixivradar.app.pixiv.PixivIllust
import com.pixivradar.app.ui.RadarUiState
import com.pixivradar.app.ui.RadarViewModel
import com.pixivradar.app.ui.components.ArtistAvatar
import com.pixivradar.app.ui.components.BentoIllustCollage
import com.pixivradar.app.ui.components.EmptyPlaceholderCard
import com.pixivradar.app.ui.components.MonoTagCopyChip
import com.pixivradar.app.ui.components.NaiAvailabilityBadge
import com.pixivradar.app.ui.components.RadarBadge
import com.pixivradar.app.ui.components.RadarFilterChip
import com.pixivradar.app.ui.components.staggeredEntrance
import com.pixivradar.app.ui.theme.RadarColors
import com.pixivradar.app.ui.theme.RadarElevation
import com.pixivradar.app.ui.theme.RadarRadius
import com.pixivradar.app.ui.theme.RadarSpacing
import com.pixivradar.app.ui.theme.RadarType

@Composable
fun RadarTab(
    viewModel: RadarViewModel,
    onLaunchOAuth: (Uri) -> Unit
) {
    val ui by viewModel.radarUi.collectAsState()
    val session by viewModel.session.collectAsState()
    val seenCount by viewModel.seenCount.collectAsState()
    val importedNaiCount by viewModel.importedNaiTagCount.collectAsState()
    var showFilterSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val firstCardKey = ui.cards.firstOrNull()?.let { "${it.user.id}_${it.danbooruTag.orEmpty()}" }

    LaunchedEffect(firstCardKey, ui.loading) {
        if (!ui.loading && ui.cards.isNotEmpty() && listState.firstVisibleItemIndex > 0) {
            listState.animateScrollToItem(0)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Slim Editorial Top Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = RadarSpacing.Page, end = RadarSpacing.Page, top = RadarSpacing.Sm, bottom = RadarSpacing.Xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PixivRadar",
                        color = RadarColors.Ink,
                        fontSize = RadarType.Display,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp
                    )
                    Text(
                        text = "已滤除 $seenCount 位已看 · $importedNaiCount 个 NAI 黑名单",
                        color = RadarColors.Muted,
                        fontSize = RadarType.Caption
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { viewModel.openImageArtistSearch() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(RadarRadius.Pill),
                        border = BorderStroke(1.dp, RadarColors.AccentBorder)
                    ) {
                        Icon(
                            Icons.Default.ImageSearch,
                            contentDescription = "以图寻师",
                            tint = RadarColors.Accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(RadarSpacing.Xs))
                        Text("寻师", color = RadarColors.Accent, fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            coroutineScope.launch { listState.animateScrollToItem(0) }
                            viewModel.refreshDiscovery(markCurrentAsSeen = true)
                        },
                    enabled = !ui.loading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RadarColors.Accent,
                        contentColor = RadarColors.OnAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 15.dp, vertical = 9.dp),
                    shape = RoundedCornerShape(RadarRadius.Pill)
                ) {
                    if (ui.loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = RadarColors.OnAccent
                        )
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(5.dp))
                    Text("换一批", fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.height(RadarSpacing.Md))

            // Single-row clean Mode Strip with icons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
            ) {
                DiscoveryMode.entries.forEach { mode ->
                    RadarFilterChip(
                        label = mode.title,
                        selected = ui.mode == mode,
                        leadingIcon = modeIcon(mode),
                        onClick = { viewModel.setDiscoveryMode(mode) }
                    )
                }
            }

            Spacer(Modifier.height(RadarSpacing.Sm))

            // Progressive disclosure filter summary bar (or Danbooru reverse controls)
            if (ui.mode == DiscoveryMode.DANBOORU_REVERSE) {
                DanbooruReverseControls(
                    selectedRange = ui.danbooruPostRange,
                    styleTag = ui.danbooruStyleTag,
                    onRangeChange = { viewModel.setDanbooruPostRange(it) },
                    onStyleTagChange = { viewModel.setDanbooruStyleTag(it) },
                    onSearch = { viewModel.refreshDiscovery(markCurrentAsSeen = true) }
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                ) {
                    Surface(
                        color = RadarColors.Card,
                        shape = RoundedCornerShape(RadarRadius.Medium),
                        border = BorderStroke(1.dp, RadarColors.Border),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = RadarSpacing.TouchTarget)
                            .clickable { showFilterSheet = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Tune,
                                contentDescription = "筛选",
                                tint = RadarColors.Accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = buildFilterSummary(ui),
                                color = RadarColors.Ink,
                                fontSize = RadarType.Caption,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Quick 1-tap toggle for NAI Ready
                    Surface(
                        color = if (ui.onlyNaiAvailable) RadarColors.HumanBg else RadarColors.Card,
                        shape = RoundedCornerShape(RadarRadius.Medium),
                        border = BorderStroke(
                            1.dp,
                            if (ui.onlyNaiAvailable) RadarColors.HumanFg.copy(alpha = 0.45f) else RadarColors.Border
                        ),
                        modifier = Modifier.heightIn(min = RadarSpacing.TouchTarget).clickable { viewModel.toggleOnlyNaiAvailable() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Xs)
                        ) {
                            Icon(
                                Icons.Default.Verified,
                                contentDescription = null,
                                tint = if (ui.onlyNaiAvailable) RadarColors.HumanFg else RadarColors.Muted,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "仅NAI稳出",
                                color = if (ui.onlyNaiAvailable) RadarColors.HumanFg else RadarColors.Muted,
                                fontSize = RadarType.Caption,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Pinned 2-Hop Seed Banner
            ui.pinnedSeedArtist?.let { seed ->
                Spacer(Modifier.height(RadarSpacing.Sm))
                Surface(
                    color = RadarColors.AccentBg,
                    shape = RoundedCornerShape(RadarRadius.Medium),
                    border = BorderStroke(1.dp, RadarColors.AccentBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Hub,
                            contentDescription = null,
                            tint = RadarColors.Accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "2-Hop 深挖种子：${seed.name}",
                            color = RadarColors.Accent,
                            fontSize = RadarType.Caption,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = { viewModel.clearPinnedSeed() },
                            modifier = Modifier.size(22.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "取消固定种子",
                                tint = RadarColors.Accent,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

        // Gallery Feed
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = RadarSpacing.Page, end = RadarSpacing.Page, top = RadarSpacing.Xs, bottom = RadarSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(RadarSpacing.Lg)
        ) {
            if (ui.error != null) {
                item {
                    Surface(
                        color = RadarColors.DangerBg,
                        shape = RoundedCornerShape(RadarRadius.Medium),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = ui.error ?: "",
                            color = RadarColors.DangerFg,
                            fontSize = RadarType.Body,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            if (session == null && ui.mode != DiscoveryMode.DANBOORU_REVERSE) {
                item {
                    EmptyPlaceholderCard(
                        icon = Icons.Default.Radar,
                        title = "开启你的画师雷达",
                        subtitle = "登录 Pixiv 账号即可解锁关联画师、2-Hop 深挖与收藏扩散；也可以免登录直接用 Danbooru 逆向挖掘 NovelAI 稳出画师。",
                        primaryActionLabel = "立即登录 Pixiv",
                        onPrimaryAction = { onLaunchOAuth(viewModel.startPixivOAuthLogin()) },
                        secondaryActionLabel = "免登录体验 Danbooru 逆向",
                        onSecondaryAction = {
                            viewModel.setDiscoveryMode(DiscoveryMode.DANBOORU_REVERSE)
                            viewModel.refreshDiscovery(markCurrentAsSeen = false)
                        }
                    )
                }
            } else if (ui.cards.isEmpty() && !ui.loading) {
                item {
                    EmptyPlaceholderCard(
                        icon = modeIcon(ui.mode),
                        title = ui.mode.title,
                        subtitle = ui.mode.subtitle,
                        primaryActionLabel = "开始探索本轮画师",
                        onPrimaryAction = { viewModel.refreshDiscovery(markCurrentAsSeen = false) }
                    )
                }
            }

            itemsIndexed(ui.cards, key = { _, it -> "${it.user.id}_${it.danbooruTag.orEmpty()}" }) { index, card ->
                GalleryArtistCard(
                    card = card,
                    naiTagFormat = ui.naiTagFormat,
                    imageLoader = viewModel.imageLoader,
                    localizeStyleTag = viewModel::localizeStyleTag,
                    onOpenProfile = { if (card.user.id > 0L) viewModel.openArtistProfile(card.user) },
                    onOpenIllust = { illust -> if (illust.id > 0L) viewModel.openIllustDetail(illust, card.sampleIllusts) },
                    onCopyTag = { tag -> viewModel.copyFormattedNaiTag(tag) },
                    onSkip = { viewModel.skipArtistPermanently(card) },
                    onQuickPoolAndCopy = { viewModel.quickAddToStylePoolAndCopy(card) },
                    onPinSeed = { if (card.user.id > 0L) viewModel.pinSeedArtist(card.user) },
                    onMute = { viewModel.muteArtist(card.user, card.sourceSeedIds) },
                    modifier = Modifier.staggeredEntrance(index)
                )
            }
        }
    }

    if (showFilterSheet) {
        RadarFilterBottomSheet(
            ui = ui,
            viewModel = viewModel,
            onDismiss = { showFilterSheet = false }
        )
    }
}

private fun modeIcon(mode: DiscoveryMode): ImageVector = when (mode) {
    DiscoveryMode.RELATED_ARTISTS -> Icons.Default.Hub
    DiscoveryMode.BOOKMARK_RIPPLE -> Icons.Default.BookmarkBorder
    DiscoveryMode.FOLLOWING_GRAPH -> Icons.Default.Groups
    DiscoveryMode.ANTI_BUBBLE_FEED -> Icons.Default.Explore
    DiscoveryMode.DANBOORU_REVERSE -> Icons.Default.AutoAwesome
}

private fun buildFilterSummary(ui: RadarUiState): String = buildString {
    append("筛选 · ")
    append(ui.creatorFilter.label)
    append(" · ")
    append(ui.nicheLevel.label)
    if (ui.excludeSeen) append(" · 零重复")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RadarFilterBottomSheet(
    ui: RadarUiState,
    viewModel: RadarViewModel,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RadarColors.Card
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(RadarSpacing.Lg)
        ) {
            Text("雷达筛选策略", color = RadarColors.Ink, fontSize = RadarType.Title, fontWeight = FontWeight.Bold)

            Column(verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)) {
                Text("画师类型", color = RadarColors.Muted, fontSize = RadarType.Caption, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)) {
                    CreatorTypeFilter.entries.forEach { cf ->
                        RadarFilterChip(
                            label = cf.label,
                            selected = ui.creatorFilter == cf,
                            onClick = { viewModel.setCreatorFilter(cf) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)) {
                Text("小众程度（反热门偏置）", color = RadarColors.Muted, fontSize = RadarType.Caption, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)) {
                    NicheLevel.entries.forEach { nl ->
                        RadarFilterChip(
                            label = nl.label,
                            selected = ui.nicheLevel == nl,
                            onClick = { viewModel.setNicheLevel(nl) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)) {
                Text("去重与可用性", color = RadarColors.Muted, fontSize = RadarType.Caption, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                ) {
                    RadarFilterChip(
                        label = "排除已关注",
                        selected = ui.excludeFollowed,
                        onClick = { viewModel.toggleExcludeFollowed() }
                    )
                    RadarFilterChip(
                        label = "严格零重复",
                        selected = ui.excludeSeen,
                        onClick = { viewModel.toggleExcludeSeen() }
                    )
                    RadarFilterChip(
                        label = "仅看 NAI 稳出",
                        selected = ui.onlyNaiAvailable,
                        onClick = { viewModel.toggleOnlyNaiAvailable() }
                    )
                }
            }

            Button(
                onClick = {
                    onDismiss()
                    viewModel.refreshDiscovery(markCurrentAsSeen = true)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = RadarColors.Accent,
                    contentColor = RadarColors.OnAccent
                ),
                shape = RoundedCornerShape(RadarRadius.Medium),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp)
            ) {
                Text("应用并换一批", fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DanbooruReverseControls(
    selectedRange: DanbooruPostRange,
    styleTag: String,
    onRangeChange: (DanbooruPostRange) -> Unit,
    onStyleTagChange: (String) -> Unit,
    onSearch: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DanbooruPostRange.entries.forEach { range ->
                RadarFilterChip(
                    label = range.label,
                    selected = selectedRange == range,
                    onClick = { onRangeChange(range) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
        ) {
            OutlinedTextField(
                value = styleTag,
                onValueChange = onStyleTagChange,
                placeholder = { Text("画风词，如 watercolor / painterly", fontSize = RadarType.Body) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(RadarRadius.Medium)
            )
            Button(
                onClick = onSearch,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RadarColors.Accent,
                    contentColor = RadarColors.OnAccent
                ),
                shape = RoundedCornerShape(RadarRadius.Medium),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text("筛选", fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun GalleryArtistCard(
    card: DiscoveredArtistCard,
    naiTagFormat: NaiTagFormat,
    imageLoader: ImageLoader,
    localizeStyleTag: (String) -> String,
    onOpenProfile: () -> Unit,
    onOpenIllust: (PixivIllust) -> Unit,
    onCopyTag: (String) -> Unit,
    onSkip: () -> Unit,
    onQuickPoolAndCopy: () -> Unit,
    onPinSeed: () -> Unit,
    onMute: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = RadarColors.Card,
        shape = RoundedCornerShape(RadarRadius.Large),
        shadowElevation = RadarElevation.Card,
        border = BorderStroke(0.5.dp, RadarColors.Border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(RadarSpacing.Card)) {
            // Artist Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenProfile),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtistAvatar(
                    url = card.user.profileImageUrls.best,
                    imageLoader = imageLoader,
                    size = 42.dp
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = card.user.name.ifBlank { card.danbooruTag ?: "未知画师" },
                            color = RadarColors.Ink,
                            fontSize = RadarType.Subtitle,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (card.hopDepth >= 2) {
                            RadarBadge(
                                text = "${card.hopDepth}-Hop",
                                fg = RadarColors.Accent,
                                bg = RadarColors.AccentBg
                            )
                        }
                        if (card.isLikelyAi) {
                            RadarBadge(text = "疑似AI", fg = RadarColors.AiFg, bg = RadarColors.AiBg)
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(card.discoveryReason)
                            if (card.avgBookmarks > 0) append(" · 均赞 ${card.avgBookmarks}")
                        },
                        color = RadarColors.Muted,
                        fontSize = RadarType.Caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(RadarSpacing.Md))

            // Editorial Asymmetric Bento Collage with floating Glass NAI Badge
            if (card.sampleIllusts.isNotEmpty()) {
                BentoIllustCollage(
                    illusts = card.sampleIllusts,
                    imageLoader = imageLoader,
                    onIllustClick = onOpenIllust,
                    topLeftOverlay = if (!card.danbooruTag.isNullOrBlank() || card.danbooruPostCount != null) {
                        {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                NaiAvailabilityBadge(
                                    tag = card.danbooruTag,
                                    postCount = card.danbooruPostCount,
                                    glassOverlay = true
                                )
                                if (card.hasCharacterBleedRisk) {
                                    val pct = (card.dominantCharacterRatio * 100).toInt()
                                    RadarBadge(
                                        text = "⚠ 角色锁定 ${pct}%",
                                        fg = Color.White,
                                        bg = Color(0xCCBE123C)
                                    )
                                } else if (card.isPureStyleClean) {
                                    RadarBadge(
                                        text = "✦ 纯画风稳出",
                                        fg = Color.White,
                                        bg = Color(0xCC047857)
                                    )
                                }
                            }
                        }
                    } else null
                )
                Spacer(Modifier.height(11.dp))
            }

            // Direct tap-to-copy monospace tag chip when Danbooru tag is known
            if (!card.danbooruTag.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                ) {
                    MonoTagCopyChip(
                        formattedTag = naiTagFormat.format(card.danbooruTag),
                        onClick = { onCopyTag(card.danbooruTag) },
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (card.affinityScore >= 2 && card.memoryMatchPercent == 0) {
                        RadarBadge(
                            text = "共鸣 ×${card.affinityScore}",
                            fg = RadarColors.AmberFg,
                            bg = RadarColors.AmberBg
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            // v3.0 Explainable Micro-Memory Match & Purity Strip
            if (card.memoryMatchPercent > 0 || card.naiPurityScore < 0.80f) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (card.memoryMatchPercent > 0) {
                        val hitStr = card.matchedStyleTags.take(2).joinToString(" · ") { localizeStyleTag(it) }
                        val matchLabel = if (hitStr.isNotBlank()) {
                            "画风匹配 ${card.memoryMatchPercent}% · 命中 $hitStr"
                        } else {
                            "画风匹配 ${card.memoryMatchPercent}%"
                        }
                        RadarBadge(
                            text = matchLabel,
                            fg = if (card.memoryMatchPercent >= 65) RadarColors.HumanFg else RadarColors.Accent,
                            bg = if (card.memoryMatchPercent >= 65) RadarColors.HumanBg else RadarColors.AccentBg
                        )
                    }
                    if (card.naiPurityScore < 0.80f && card.memoryMatchPercent == 0) {
                        RadarBadge(
                            text = "含漫画/草图",
                            fg = RadarColors.AmberFg,
                            bg = RadarColors.AmberBg
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            // Clean Tactile Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = RadarColors.Soft,
                    shape = RoundedCornerShape(RadarRadius.Medium),
                    modifier = Modifier
                        .weight(0.9f)
                        .clickable(onClick = onSkip)
                ) {
                    Row(
                        modifier = Modifier.heightIn(min = RadarSpacing.TouchTarget).padding(vertical = RadarSpacing.Md),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = null, tint = RadarColors.Ink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("跳过", color = RadarColors.Ink, fontSize = RadarType.Body, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }

                Button(
                    onClick = onQuickPoolAndCopy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RadarColors.Accent,
                        contentColor = RadarColors.OnAccent
                    ),
                    shape = RoundedCornerShape(RadarRadius.Medium),
                    contentPadding = PaddingValues(horizontal = RadarSpacing.Md, vertical = RadarSpacing.Md),
                    modifier = Modifier.weight(1.7f).heightIn(min = RadarSpacing.TouchTarget)
                ) {
                    Icon(
                        if (card.danbooruTag.isNullOrBlank()) Icons.Default.AutoAwesome else Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("收池+复制", fontSize = RadarType.Subtitle, fontWeight = FontWeight.Bold, maxLines = 1)
                }

                if (card.user.id > 0L) {
                    Surface(
                        color = RadarColors.AccentBg,
                        shape = RoundedCornerShape(RadarRadius.Medium),
                        modifier = Modifier
                            .weight(0.95f)
                            .clickable(onClick = onPinSeed)
                    ) {
                        Row(
                            modifier = Modifier.heightIn(min = RadarSpacing.TouchTarget).padding(vertical = RadarSpacing.Md),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Hub, contentDescription = null, tint = RadarColors.Accent, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("深挖", color = RadarColors.Accent, fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }

                IconButton(
                    onClick = onMute,
                    modifier = Modifier.size(RadarSpacing.TouchTarget)
                ) {
                    Icon(
                        Icons.Default.Block,
                        contentDescription = "屏蔽",
                        tint = RadarColors.DangerFg,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
