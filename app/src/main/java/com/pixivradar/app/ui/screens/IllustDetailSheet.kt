package com.pixivradar.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.pixivradar.app.pixiv.PixivIllust
import com.pixivradar.app.ui.IllustDetailUiState
import com.pixivradar.app.ui.RadarViewModel
import com.pixivradar.app.ui.components.ArtistAvatar
import com.pixivradar.app.ui.components.sheetEntrance
import com.pixivradar.app.ui.components.SheetTopBar
import com.pixivradar.app.ui.components.RadarBadge
import com.pixivradar.app.ui.components.RadarFilterChip
import com.pixivradar.app.ui.theme.RadarColors
import com.pixivradar.app.ui.theme.RadarRadius
import com.pixivradar.app.ui.theme.RadarSpacing
import com.pixivradar.app.ui.theme.RadarType

@Composable
fun IllustDetailSheet(
    state: IllustDetailUiState,
    viewModel: RadarViewModel,
    onDismiss: () -> Unit
) {
    val stylePool by viewModel.stylePool.collectAsState()
    val pagerState = rememberPagerState(
        initialPage = state.currentIndex.coerceIn(0, (state.illusts.size - 1).coerceAtLeast(0)),
        pageCount = { state.illusts.size }
    )

    LaunchedEffect(pagerState.currentPage) {
        viewModel.onIllustPageChanged(pagerState.currentPage)
    }

    val currentIllust = state.illusts.getOrElse(pagerState.currentPage) { state.illust }
    var detailTab by remember { mutableIntStateOf(0) } // 0 = 作品简介, 1 = 作者简介, 2 = 评论互动
    var commentDraft by remember(currentIllust.id) { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            color = RadarColors.Bg,
            modifier = Modifier
                .fillMaxSize()
                .sheetEntrance()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                SheetTopBar(
                    title = currentIllust.title.ifBlank { "未命名作品" },
                    subtitle = "${currentIllust.user.name} · 左右滑动切换作品",
                    onDismiss = onDismiss,
                    modifier = Modifier.padding(horizontal = RadarSpacing.Page, vertical = RadarSpacing.Sm),
                    actions = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.illusts.size > 1) {
                            RadarBadge(
                                text = "${pagerState.currentPage + 1} / ${state.illusts.size}",
                                fg = RadarColors.Accent,
                                bg = RadarColors.AccentBg
                            )
                        }
                        IconButton(
                            onClick = { viewModel.searchSimilarArtistsFromIllust(currentIllust) },
                            modifier = Modifier.size(RadarSpacing.TouchTarget)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ImageSearch,
                                contentDescription = "以图找相似画风",
                                tint = RadarColors.Accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.toggleBookmarkIllust(currentIllust) },
                            modifier = Modifier.size(RadarSpacing.TouchTarget)
                        ) {
                            Icon(
                                imageVector = if (currentIllust.isBookmarked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (currentIllust.isBookmarked) "已收藏，点击取消" else "收藏",
                                tint = if (currentIllust.isBookmarked) RadarColors.RoseFg else RadarColors.Ink,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.downloadIllustOriginal(currentIllust) },
                            enabled = !state.downloading,
                            modifier = Modifier.size(RadarSpacing.TouchTarget)
                        ) {
                            Icon(
                                Icons.Default.Download,
                                contentDescription = "保存原图",
                                tint = RadarColors.Ink,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        }
                    }
                )

                // Main Scrollable Content: Pager Image Stage + 3-Tab Detail Panel
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    // HorizontalPager for seamless Left/Right work switching
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxWidth()
                    ) { pageIdx ->
                        val pageIllust = state.illusts[pageIdx]
                        ArtworkViewerPage(
                            illust = pageIllust,
                            imageLoader = viewModel.imageLoader
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // 3-Tab Switcher: 作品简介 / 作者简介 / 评论互动
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                    ) {
                        RadarFilterChip(
                            label = "作品简介",
                            selected = detailTab == 0,
                            onClick = { detailTab = 0 }
                        )
                        RadarFilterChip(
                            label = "作者简介",
                            selected = detailTab == 1,
                            onClick = { detailTab = 1 }
                        )
                        RadarFilterChip(
                            label = if (state.comments.isNotEmpty()) "评论互动 (${state.comments.size})" else "评论互动",
                            selected = detailTab == 2,
                            onClick = { detailTab = 2 }
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (detailTab) {
                            0 -> {
                                // Artwork Info & Caption
                                Surface(
                                    color = RadarColors.Card,
                                    shape = RoundedCornerShape(RadarRadius.Medium),
                                    border = BorderStroke(1.dp, RadarColors.Border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = currentIllust.title.ifBlank { "未命名作品" },
                                            color = RadarColors.Ink,
                                            fontSize = RadarType.Subtitle,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = buildString {
                                                append("♥ ${currentIllust.totalBookmarks}  ·  浏览 ${currentIllust.totalView}")
                                                if (currentIllust.width > 0 && currentIllust.height > 0) {
                                                    append("  ·  ${currentIllust.width}×${currentIllust.height}")
                                                }
                                                if (currentIllust.createDate.length >= 10) {
                                                    append("  ·  ${currentIllust.createDate.take(10)}")
                                                }
                                            },
                                            color = RadarColors.Muted,
                                            fontSize = RadarType.Caption
                                        )
                                        val cleanCaption = remember(currentIllust.caption) {
                                            cleanPixivHtml(currentIllust.caption)
                                        }
                                        if (cleanCaption.isNotBlank()) {
                                            Text(
                                                text = cleanCaption,
                                                color = RadarColors.Ink,
                                                fontSize = RadarType.Body,
                                                lineHeight = 18.sp
                                            )
                                        } else {
                                            Text(
                                                text = "作者未填写作品简介",
                                                color = RadarColors.Dim,
                                                fontSize = RadarType.Caption
                                            )
                                        }
                                    }
                                }

                                // Clickable Tags
                                if (currentIllust.tags.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        currentIllust.tags.forEach { tag ->
                                            val display = if (!tag.translatedName.isNullOrBlank()) {
                                                "${tag.name} (${tag.translatedName})"
                                            } else tag.name
                                            RadarBadge(
                                                text = "#$display",
                                                fg = RadarColors.Accent,
                                                bg = RadarColors.AccentBg,
                                                modifier = Modifier.clickable {
                                                    viewModel.searchTagFromIllust(tag.name)
                                                }
                                            )
                                        }
                                    }
                                }

                                // Quick Action Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                                ) {
                                    Button(
                                        onClick = { viewModel.toggleBookmarkIllust(currentIllust) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (currentIllust.isBookmarked) RadarColors.Muted else RadarColors.Accent,
                                            contentColor = RadarColors.OnAccent
                                        ),
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(RadarRadius.Small)
                                    ) {
                                        Text(if (currentIllust.isBookmarked) "已收藏" else "收藏作品", fontSize = RadarType.Body)
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.downloadIllustOriginal(currentIllust) },
                                        enabled = !state.downloading,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(RadarRadius.Small)
                                    ) {
                                        Text(if (state.downloading) "下载中..." else "保存原图", fontSize = RadarType.Body)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.shareToExternalApp("https://www.pixiv.net/artworks/${currentIllust.id}")
                                        },
                                        modifier = Modifier.weight(0.75f),
                                        shape = RoundedCornerShape(RadarRadius.Small)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }

                            1 -> {
                                // Artist Bio & Profile Card
                                val artistUser = state.artistDetail?.user ?: currentIllust.user
                                val profile = state.artistDetail?.profile
                                val inPool = stylePool.any { it.userId == artistUser.id }

                                Surface(
                                    color = RadarColors.Card,
                                    shape = RoundedCornerShape(RadarRadius.Medium),
                                    border = BorderStroke(1.dp, RadarColors.Border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            ArtistAvatar(
                                                url = artistUser.profileImageUrls.best,
                                                imageLoader = viewModel.imageLoader,
                                                size = 46.dp
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    artistUser.name,
                                                    color = RadarColors.Ink,
                                                    fontSize = RadarType.Subtitle,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    buildString {
                                                        append("UID ${artistUser.id}")
                                                        if (profile != null) {
                                                            append(" · 插画 ${profile.totalIllusts} · 关注 ${profile.totalFollowUsers}")
                                                        }
                                                    },
                                                    color = RadarColors.Muted,
                                                    fontSize = RadarType.Caption
                                                )
                                            }
                                        }

                                        val bio = remember(artistUser.comment) { artistUser.comment.trim() }
                                        Text(
                                            text = if (bio.isNotBlank()) bio else "该画师暂未填写个人简介",
                                            color = if (bio.isNotBlank()) RadarColors.Ink else RadarColors.Dim,
                                            fontSize = RadarType.Body,
                                            lineHeight = 18.sp
                                        )

                                        if (!profile?.twitterAccount.isNullOrBlank() || !profile?.webpage.isNullOrBlank()) {
                                            Text(
                                                text = listOfNotNull(
                                                    profile?.twitterAccount?.takeIf { it.isNotBlank() }?.let { "X/Twitter: @$it" },
                                                    profile?.webpage?.takeIf { it.isNotBlank() }
                                                ).joinToString("  ·  "),
                                                color = RadarColors.Accent,
                                                fontSize = RadarType.Caption
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                                        ) {
                                            Button(
                                                onClick = { viewModel.toggleFollowArtist(artistUser, artistUser.isFollowed) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (artistUser.isFollowed) RadarColors.Muted else RadarColors.Accent,
                                                    contentColor = RadarColors.OnAccent
                                                ),
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(RadarRadius.Small)
                                            ) {
                                                Text(if (artistUser.isFollowed) "已关注" else "+ 关注画师", fontSize = RadarType.Caption)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.toggleStylePool(
                                                        user = artistUser,
                                                        sampleUrl = currentIllust.imageUrls.bestPreview,
                                                        isAi = currentIllust.isAiGenerated
                                                    )
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(RadarRadius.Small)
                                            ) {
                                                Text(if (inPool) "移出画风池" else "收入画风池", fontSize = RadarType.Caption)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    onDismiss()
                                                    if (artistUser.id > 0L) viewModel.openArtistProfile(artistUser)
                                                },
                                                modifier = Modifier.weight(0.95f),
                                                shape = RoundedCornerShape(RadarRadius.Small)
                                            ) {
                                                Text("完整主页", fontSize = RadarType.Caption)
                                            }
                                        }
                                    }
                                }
                            }

                            else -> {
                                // Comments & Interactive Chat-style Thread
                                if (state.commentsLoading) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(18.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                    }
                                } else if (state.commentsError != null) {
                                    Text(
                                        text = "评论加载失败：${state.commentsError}",
                                        color = RadarColors.DangerFg,
                                        fontSize = RadarType.Caption
                                    )
                                } else if (state.comments.isEmpty()) {
                                    Surface(
                                        color = RadarColors.Soft,
                                        shape = RoundedCornerShape(RadarRadius.Medium),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "暂无评论，在下方输入框发一条留言吧~",
                                            color = RadarColors.Muted,
                                            fontSize = RadarType.Body,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                } else {
                                    state.comments.forEach { c ->
                                        Surface(
                                            color = RadarColors.Card,
                                            shape = RoundedCornerShape(RadarRadius.Medium),
                                            border = BorderStroke(1.dp, RadarColors.Border),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                ArtistAvatar(
                                                    url = c.user.profileImageUrls.best,
                                                    imageLoader = viewModel.imageLoader,
                                                    size = 32.dp
                                                )
                                                Spacer(Modifier.width(RadarSpacing.Sm))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = c.user.name,
                                                            color = RadarColors.Ink,
                                                            fontSize = RadarType.Body,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Text(
                                                            text = c.date.take(10),
                                                            color = RadarColors.Dim,
                                                            fontSize = RadarType.Badge
                                                        )
                                                    }
                                                    Spacer(Modifier.height(3.dp))
                                                    Text(
                                                        text = c.comment,
                                                        color = RadarColors.Ink,
                                                        fontSize = RadarType.Body,
                                                        lineHeight = 17.5.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(RadarSpacing.Lg))
                    }
                }

                // Bottom Chat-Style Comment Input Bar when on Comments tab
                if (detailTab == 2 && currentIllust.user.id < 9_000_000_000L) {
                    Surface(
                        color = RadarColors.Card,
                        border = BorderStroke(1.dp, RadarColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                        ) {
                            OutlinedTextField(
                                value = commentDraft,
                                onValueChange = { commentDraft = it },
                                placeholder = { Text("发表评论或和大家交流画风...", fontSize = RadarType.Body) },
                                singleLine = true,
                                shape = RoundedCornerShape(RadarRadius.Medium),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (commentDraft.isNotBlank() && !state.sendingComment) {
                                        viewModel.postIllustComment(currentIllust.id, commentDraft)
                                        commentDraft = ""
                                    }
                                },
                                enabled = commentDraft.isNotBlank() && !state.sendingComment
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "发送评论",
                                    tint = if (commentDraft.isNotBlank()) RadarColors.Accent else RadarColors.Dim
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtworkViewerPage(
    illust: PixivIllust,
    imageLoader: coil.ImageLoader
) {
    val pageUrls = remember(illust.id) {
        if (illust.metaPages.isNotEmpty()) {
            illust.metaPages.map { p ->
                p.imageUrls.large.ifBlank { p.imageUrls.medium.ifBlank { p.imageUrls.original } }
            }
        } else {
            listOf(illust.imageUrls.large.ifBlank { illust.imageUrls.bestPreview })
        }
    }
    var subPage by remember(illust.id) { mutableIntStateOf(0) }
    var zoomScale by remember(illust.id, subPage) { mutableFloatStateOf(1f) }
    val activeUrl = pageUrls.getOrElse(subPage) { pageUrls.firstOrNull().orEmpty() }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 260.dp, max = 460.dp)
                .padding(horizontal = 10.dp)
                .clip(RoundedCornerShape(RadarRadius.Medium))
                .background(RadarColors.Soft)
                .pointerInput(illust.id, subPage) {
                    detectTapGestures(
                        onDoubleTap = {
                            zoomScale = if (zoomScale > 1.2f) 1f else 2.2f
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = activeUrl,
                contentDescription = illust.title,
                imageLoader = imageLoader,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 260.dp, max = 460.dp)
                    .graphicsLayer(
                        scaleX = zoomScale,
                        scaleY = zoomScale
                    )
            )

            if (zoomScale > 1.1f) {
                Surface(
                    color = Color(0xBB111318),
                    shape = RoundedCornerShape(RadarRadius.Pill),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clickable { zoomScale = 1f }
                ) {
                    Text(
                        text = "${String.format("%.1f", zoomScale)}x · 双击还原",
                        color = Color.White,
                        fontSize = RadarType.Badge,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Multi-page selector strip (1P, 2P, 3P...)
        if (pageUrls.size > 1) {
            Spacer(Modifier.height(RadarSpacing.Sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                pageUrls.forEachIndexed { idx, _ ->
                    RadarFilterChip(
                        label = "${idx + 1}P",
                        selected = subPage == idx,
                        onClick = { subPage = idx }
                    )
                }
            }
        }
    }
}

private fun cleanPixivHtml(raw: String): String {
    if (raw.isBlank()) return ""
    return raw
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .trim()
}
