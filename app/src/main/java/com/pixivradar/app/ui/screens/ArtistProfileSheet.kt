package com.pixivradar.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.pixivradar.app.ui.ArtistProfileUiState
import com.pixivradar.app.ui.RadarViewModel
import com.pixivradar.app.ui.components.ArtistAvatar
import com.pixivradar.app.ui.components.NaiAvailabilityBadge
import com.pixivradar.app.ui.theme.RadarColors

@Composable
fun ArtistProfileSheet(
    state: ArtistProfileUiState,
    viewModel: RadarViewModel,
    onDismiss: () -> Unit
) {
    val stylePool by viewModel.stylePool.collectAsState()
    val inPool = stylePool.any { it.userId == state.user.id }
    val user = state.detail?.user ?: state.user
    val profile = state.detail?.profile
    var bioExpanded by remember(user.id) { mutableStateOf(false) }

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
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
            // Compact Artist Header + Stats
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtistAvatar(
                    url = user.profileImageUrls.best,
                    imageLoader = viewModel.imageLoader,
                    size = 44.dp
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        user.name,
                        color = RadarColors.Ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        buildString {
                            append("UID ${user.id}")
                            if (profile != null) {
                                append(" · 插画 ${profile.totalIllusts}")
                                if (profile.totalManga > 0) append(" · 漫画 ${profile.totalManga}")
                                append(" · 关注 ${profile.totalFollowUsers}")
                            }
                        },
                        color = RadarColors.Muted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "关闭", tint = RadarColors.Ink)
                }
            }

            // Artist Bio (作者简介) + Twitter/Webpage
            val bioText = remember(user.comment) {
                user.comment.trim()
            }
            if (bioText.isNotBlank() || !profile?.twitterAccount.isNullOrBlank() || !profile?.webpage.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = RadarColors.Card,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RadarColors.Border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { bioExpanded = !bioExpanded }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "作者简介",
                                color = RadarColors.Muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                imageVector = if (bioExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = RadarColors.Muted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (bioText.isNotBlank()) {
                            Text(
                                text = bioText,
                                color = RadarColors.Ink,
                                fontSize = 12.sp,
                                lineHeight = 16.5.sp,
                                maxLines = if (bioExpanded) 12 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (bioExpanded) {
                            val links = buildList {
                                profile?.twitterAccount?.takeIf { it.isNotBlank() }?.let { add("X/Twitter: @$it") }
                                profile?.webpage?.takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                            if (links.isNotEmpty()) {
                                Text(
                                    text = links.joinToString("  ·  "),
                                    color = RadarColors.Accent,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Compact Booru / NAI Info Strip
            state.booruInfo?.let { info ->
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = RadarColors.Card,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RadarColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (info.hits.isEmpty()) {
                            Text(
                                text = info.error ?: "Danbooru / Gelbooru 暂未收录该画师标签",
                                color = RadarColors.Muted,
                                fontSize = 11.5.sp
                            )
                        } else {
                            info.hits.forEach { hit ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            "${hit.source.label}: ${hit.tagName}",
                                            color = RadarColors.Accent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        NaiAvailabilityBadge(tag = hit.tagName, postCount = hit.postCount)
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        color = RadarColors.AccentBg,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.clickable { viewModel.copyFormattedNaiTag(hit.tagName) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = RadarColors.Accent, modifier = Modifier.size(12.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("复制", color = RadarColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Compact Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { viewModel.toggleFollowArtist(user, user.isFollowed) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (user.isFollowed) RadarColors.Muted else RadarColors.Accent,
                        contentColor = RadarColors.OnAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (user.isFollowed) "已关注" else "+ 关注", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        viewModel.toggleStylePool(
                            user = user,
                            sampleUrl = state.works.firstOrNull()?.imageUrls?.bestPreview.orEmpty(),
                            isAi = state.works.any { it.isAiGenerated },
                            tag = state.booruInfo?.bestTag.orEmpty()
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (inPool) "移出画风池" else "收入画风池", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        viewModel.pinSeedArtist(user)
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(0.95f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("2-Hop深挖", fontSize = 12.sp, maxLines = 1)
                }
            }

            Spacer(Modifier.height(8.dp))

            if (state.error != null) {
                Text(state.error, color = RadarColors.DangerFg, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
            }

            // Full-Uncropped True-Aspect-Ratio 2-Column Masonry Grid
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalItemSpacing = 8.dp,
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(state.works, key = { it.id }) { illust ->
                    val realRatio = if (illust.width > 0 && illust.height > 0) {
                        (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.45f, 2.0f)
                    } else 0.78f

                    Surface(
                        color = RadarColors.Card,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RadarColors.Border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.openIllustDetail(illust, state.works) }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(realRatio)
                                .background(RadarColors.Soft)
                        ) {
                            AsyncImage(
                                model = illust.imageUrls.large.ifBlank { illust.imageUrls.bestPreview },
                                contentDescription = illust.title,
                                imageLoader = viewModel.imageLoader,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )

                            if (illust.pageCount > 1) {
                                Surface(
                                    color = Color(0xBB111318),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                ) {
                                    Text(
                                        text = "${illust.pageCount}P",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            if (illust.totalBookmarks > 0) {
                                Surface(
                                    color = Color(0xAA111318),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Favorite,
                                            contentDescription = null,
                                            tint = Color(0xFFFB7185),
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Text(
                                            text = "${illust.totalBookmarks}",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.loading && state.works.isEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                if (state.nextUrl != null) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.loadMoreArtistWorks() },
                                enabled = !state.loading
                            ) {
                                Text(if (state.loading) "加载中..." else "加载更多作品")
                            }
                        }
                    }
                }
            }
            }
        }
    }
}
