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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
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
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pixivradar.app.ui.ExploreTabMode
import com.pixivradar.app.ui.RadarViewModel
import com.pixivradar.app.ui.RankingMode
import com.pixivradar.app.ui.components.ArtistAvatar
import com.pixivradar.app.ui.components.BentoIllustCollage
import com.pixivradar.app.ui.components.EmptyPlaceholderCard
import com.pixivradar.app.ui.components.RadarFilterChip
import com.pixivradar.app.ui.theme.RadarColors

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
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp
            )

            // Segmented Pill Bar
            Surface(
                color = RadarColors.Soft,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ExploreTabMode.entries.forEach { mode ->
                        val selected = ui.tabMode == mode
                        Surface(
                            color = if (selected) RadarColors.Card else Color.Transparent,
                            shape = RoundedCornerShape(10.dp),
                            shadowElevation = if (selected) 1.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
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
                                    fontSize = 13.sp,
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = queryInput,
                        onValueChange = { queryInput = it },
                        placeholder = {
                            Text(
                                if (ui.tabMode == ExploreTabMode.SEARCH_USERS) "搜索画师名..." else "搜索标签或作品...",
                                fontSize = 13.sp
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = RadarColors.Muted, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    Button(
                        onClick = {
                            viewModel.loadExplore(tabMode = ui.tabMode, query = queryInput, loadMore = false)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RadarColors.Accent,
                            contentColor = RadarColors.OnAccent
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text("搜索", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(
                    text = ui.error ?: "",
                    color = RadarColors.DangerFg,
                    fontSize = 13.sp,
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
                items(ui.users, key = { it.user.id }) { preview ->
                    Surface(
                        color = RadarColors.Card,
                        shape = RoundedCornerShape(20.dp),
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
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "UID: ${preview.user.id}",
                                        color = RadarColors.Muted,
                                        fontSize = 11.5.sp
                                    )
                                }
                                Surface(
                                    color = RadarColors.AccentBg,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.clickable { viewModel.pinSeedArtist(preview.user) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.Hub, contentDescription = null, tint = RadarColors.Accent, modifier = Modifier.size(14.dp))
                                        Text("深挖", color = RadarColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                                shape = RoundedCornerShape(999.dp)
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalItemSpacing = 10.dp
            ) {
                items(ui.illusts, key = { it.id }) { illust ->
                    val ratio = if (illust.width > 0 && illust.height > 0) {
                        (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.62f, 1.45f)
                    } else 0.82f

                    Surface(
                        color = RadarColors.Card,
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 1.dp,
                        border = BorderStroke(0.8.dp, RadarColors.Border),
                        modifier = Modifier.clickable { viewModel.openIllustDetail(illust, ui.illusts) }
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(ratio)
                                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                                    .background(RadarColors.Soft)
                            ) {
                                AsyncImage(
                                    model = illust.imageUrls.bestPreview,
                                    contentDescription = illust.title,
                                    imageLoader = viewModel.imageLoader,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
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
                                    fontSize = 10.5.sp,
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
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    illust.user.name,
                                    color = RadarColors.Muted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { viewModel.openArtistProfile(illust.user) }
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
                                shape = RoundedCornerShape(999.dp)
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
