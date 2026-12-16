package com.pixivradar.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pixivradar.app.ui.ExploreTabMode
import com.pixivradar.app.ui.RadarViewModel
import com.pixivradar.app.ui.RankingMode
import com.pixivradar.app.ui.components.ArtistAvatar
import com.pixivradar.app.ui.components.BentoIllustCollage
import com.pixivradar.app.ui.components.EmptyPlaceholderCard
import com.pixivradar.app.ui.components.RadarFilterChip
import com.pixivradar.app.ui.components.RankBadge
import com.pixivradar.app.ui.components.staggeredEntrance
import com.pixivradar.app.ui.theme.RadarColors
import com.pixivradar.app.ui.theme.RadarRadius
import com.pixivradar.app.ui.theme.RadarSpacing
import com.pixivradar.app.ui.theme.RadarType

@Composable
fun ExploreTab(
    viewModel: RadarViewModel,
    onLaunchOAuth: (Uri) -> Unit
) {
    val ui by viewModel.exploreUi.collectAsState()
    val session by viewModel.session.collectAsState()
    var queryInput by remember(ui.query) { mutableStateOf(ui.query) }

    LaunchedEffect(session != null, ui.tabMode) {
        if (session != null && ui.tabMode == ExploreTabMode.RANKING && ui.illusts.isEmpty() && !ui.loading) {
            viewModel.loadExplore(tabMode = ExploreTabMode.RANKING, rankingMode = ui.rankingMode, loadMore = false)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Editorial Top Header & Segmented Tabs
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "画廊探索",
                color = RadarColors.Ink,
                fontSize = RadarType.Display,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp
            )

            // Segmented Pill Bar
            Surface(
                color = RadarColors.Soft,
                shape = RoundedCornerShape(RadarRadius.Medium),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Xs)
                ) {
                    ExploreTabMode.entries.forEach { mode ->
                        val selected = ui.tabMode == mode
                        Surface(
                            color = if (selected) RadarColors.Card else Color.Transparent,
                            shape = RoundedCornerShape(RadarRadius.Small),
                            shadowElevation = if (selected) 1.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = RadarSpacing.TouchTarget)
                                .clip(RoundedCornerShape(RadarRadius.Small))
                                .semantics { role = Role.Tab; this.selected = selected; contentDescription = mode.label }
                                .clickable {
                                    if (mode == ExploreTabMode.RANKING) {
                                        viewModel.loadExplore(tabMode = mode, rankingMode = ui.rankingMode, loadMore = false)
                                    } else {
                                        viewModel.loadExplore(tabMode = mode, query = queryInput, loadMore = false)
                                    }
                                }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    color = if (selected) RadarColors.Ink else RadarColors.Muted,
                                    fontSize = RadarType.Body,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            if (ui.tabMode == ExploreTabMode.RANKING) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RankingMode.entries.forEach { rm ->
                        RadarFilterChip(
                            label = rm.label,
                            selected = ui.rankingMode == rm,
                            onClick = {
                                viewModel.loadExplore(
                                    tabMode = ExploreTabMode.RANKING,
                                    rankingMode = rm,
                                    loadMore = false
                                )
                            }
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                ) {
                    OutlinedTextField(
                        value = queryInput,
                        onValueChange = { queryInput = it },
                        placeholder = {
                            Text(
                                if (ui.tabMode == ExploreTabMode.SEARCH_USERS) "搜索画师名..." else "搜索标签或作品...",
                                fontSize = RadarType.Body
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = "搜索", tint = RadarColors.Muted, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(RadarRadius.Medium)
                    )
                    Button(
                        onClick = {
                            viewModel.loadExplore(tabMode = ui.tabMode, query = queryInput, loadMore = false)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RadarColors.Accent,
                            contentColor = RadarColors.OnAccent
                        ),
                        shape = RoundedCornerShape(RadarRadius.Medium),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text("搜索", fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (session == null) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                EmptyPlaceholderCard(
                    icon = Icons.Default.Explore,
                    title = "登录以浏览 Pixiv 排行榜与搜索",
                    subtitle = "登录后即可按真实比例瀑布流浏览日榜、周榜、新人榜，并一键把心仪画师设为 2-Hop 深挖种子。",
                    primaryActionLabel = "立即登录 Pixiv",
                    onPrimaryAction = { onLaunchOAuth(viewModel.startPixivOAuthLogin()) }
                )
            }
            return
        }

        if (ui.error != null) {
            Surface(
                color = RadarColors.DangerBg,
                shape = RoundedCornerShape(RadarRadius.Medium),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(
                    text = ui.error ?: "",
                    color = RadarColors.DangerFg,
                    fontSize = RadarType.Body,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (ui.tabMode == ExploreTabMode.SEARCH_USERS) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (ui.users.isEmpty() && !ui.loading) {
                    item {
                        EmptyPlaceholderCard(
                            icon = Icons.Default.Search,
                            title = if (ui.query.isBlank()) "搜索画师" else "没有找到画师",
                            subtitle = if (ui.query.isBlank()) "输入画师名搜索，结果会显示在这里。" else "没有匹配「${ui.query}」的画师，换个关键词试试。"
                        )
                    }
                }
                items(ui.users, key = { it.user.id }) { preview ->
                    Surface(
                        color = RadarColors.Card,
                        shape = RoundedCornerShape(RadarRadius.Large),
                        border = BorderStroke(1.dp, RadarColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openArtistProfile(preview.user) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtistAvatar(
                                    url = preview.user.profileImageUrls.best,
                                    imageLoader = viewModel.imageLoader,
                                    size = 42.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        preview.user.name,
                                        color = RadarColors.Ink,
                                        fontSize = RadarType.Subtitle,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "UID: ${preview.user.id}",
                                        color = RadarColors.Muted,
                                        fontSize = RadarType.Caption
                                    )
                                }
                                Surface(
                                    color = RadarColors.AccentBg,
                                    shape = RoundedCornerShape(RadarRadius.Small),
                                    modifier = Modifier.clickable { viewModel.pinSeedArtist(preview.user) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Xs)
                                    ) {
                                        Icon(Icons.Default.Hub, contentDescription = null, tint = RadarColors.Accent, modifier = Modifier.size(14.dp))
                                        Text("深挖", color = RadarColors.Accent, fontSize = RadarType.Caption, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            if (preview.illusts.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                BentoIllustCollage(
                                    illusts = preview.illusts,
                                    imageLoader = viewModel.imageLoader,
                                    onIllustClick = { viewModel.openIllustDetail(it) }
                                )
                            }
                        }
                    }
                }
                if (ui.nextUrl != null) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            OutlinedButton(
                                onClick = { viewModel.loadExplore(loadMore = true) },
                                enabled = !ui.loading,
                                shape = RoundedCornerShape(RadarRadius.Pill)
                            ) {
                                Text(if (ui.loading) "加载中..." else "加载更多画师")
                            }
                        }
                    }
                }
            }
        } else {
            // True Staggered Masonry Grid preserving artwork aspect ratio
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Md),
                verticalItemSpacing = RadarSpacing.Md
            ) {
                if (ui.illusts.isEmpty() && !ui.loading) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        EmptyPlaceholderCard(
                            icon = Icons.Default.Search,
                            title = if (ui.tabMode == ExploreTabMode.RANKING) "排行榜暂无作品" else "没有找到作品",
                            subtitle = if (ui.tabMode == ExploreTabMode.RANKING) "下拉刷新或换个榜单试试。" else "没有匹配「${ui.query}」的作品，换个标签试试。"
                        )
                    }
                }
                itemsIndexed(ui.illusts, key = { _, it -> it.id }) { index, illust ->
                    val ratio = if (illust.width > 0 && illust.height > 0) {
                        (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.62f, 1.45f)
                    } else 0.82f

                    Surface(
                        color = RadarColors.Card,
                        shape = RoundedCornerShape(RadarRadius.Medium),
                        shadowElevation = 1.dp,
                        border = BorderStroke(0.8.dp, RadarColors.Border),
                        modifier = Modifier.staggeredEntrance(index).clickable { viewModel.openIllustDetail(illust, ui.illusts) }
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(ratio)
                                    .clip(RoundedCornerShape(topStart = RadarRadius.Medium, topEnd = RadarRadius.Medium))
                                    .background(RadarColors.Soft)
                            ) {
                                AsyncImage(
                                    model = illust.imageUrls.bestPreview,
                                    contentDescription = illust.title,
                                    imageLoader = viewModel.imageLoader,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (ui.tabMode == ExploreTabMode.RANKING) {
                                    RankBadge(
                                        rank = index + 1,
                                        modifier = Modifier.align(Alignment.TopStart).padding(RadarSpacing.Sm)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(36.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(Color.Transparent, Color(0x88000000))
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
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                Text(
                                    illust.title,
                                    color = RadarColors.Ink,
                                    fontSize = RadarType.Body,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    illust.user.name,
                                    color = RadarColors.Muted,
                                    fontSize = RadarType.Badge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.heightIn(min = RadarSpacing.TouchTarget).clickable { viewModel.openArtistProfile(illust.user) }
                                )
                            }
                        }
                    }
                }
                if (ui.loading && ui.illusts.isEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = RadarColors.Accent)
                        }
                    }
                }
                if (ui.nextUrl != null) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.loadExplore(loadMore = true) },
                                enabled = !ui.loading,
                                shape = RoundedCornerShape(RadarRadius.Pill)
                            ) {
                                Text(if (ui.loading) "加载中..." else "加载更多作品")
                            }
                        }
                    }
                }
            }
        }
    }
}
