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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pixivradar.app.pixiv.PixivIllust
import com.pixivradar.app.ui.FollowFeedUiState
import com.pixivradar.app.ui.MyBookmarksUiState
import com.pixivradar.app.ui.MyFollowingUiState
import com.pixivradar.app.ui.RadarViewModel
import com.pixivradar.app.ui.components.ArtistAvatar
import com.pixivradar.app.ui.components.SheetTopBar
import com.pixivradar.app.ui.components.SampleIllustStrip
import com.pixivradar.app.ui.theme.RadarColors
import com.pixivradar.app.ui.theme.RadarRadius
import com.pixivradar.app.ui.theme.RadarSpacing
import com.pixivradar.app.ui.theme.RadarType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowFeedSheet(
    state: FollowFeedUiState,
    viewModel: RadarViewModel,
    onDismiss: () -> Unit
) {
    IllustListBottomSheet(
        title = "关注动态",
        illusts = state.illusts,
        loading = state.loading,
        error = state.error,
        hasMore = state.nextUrl != null,
        viewModel = viewModel,
        onLoadMore = { viewModel.loadFollowFeed(loadMore = true) },
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyBookmarksSheet(
    state: MyBookmarksUiState,
    viewModel: RadarViewModel,
    onDismiss: () -> Unit
) {
    IllustListBottomSheet(
        title = "我的收藏",
        illusts = state.illusts,
        loading = state.loading,
        error = state.error,
        hasMore = state.nextUrl != null,
        viewModel = viewModel,
        onLoadMore = { viewModel.loadMyBookmarks(loadMore = true) },
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IllustListBottomSheet(
    title: String,
    illusts: List<PixivIllust>,
    loading: Boolean,
    error: String?,
    hasMore: Boolean,
    viewModel: RadarViewModel,
    onLoadMore: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RadarColors.Bg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 14.dp)
        ) {
            SheetTopBar(title = title, onDismiss = onDismiss)
            Spacer(Modifier.height(10.dp))
            if (error != null) {
                Text(error, color = RadarColors.DangerFg, fontSize = RadarType.Caption)
                Spacer(Modifier.height(RadarSpacing.Sm))
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(illusts, key = { it.id }) { illust ->
                    Surface(
                        color = RadarColors.Card,
                        shape = RoundedCornerShape(RadarRadius.Small),
                        border = BorderStroke(1.dp, RadarColors.Border),
                        modifier = Modifier.clickable { viewModel.openIllustDetail(illust, illusts) }
                    ) {
                        Column {
                            AsyncImage(
                                model = illust.imageUrls.bestPreview,
                                contentDescription = illust.title,
                                imageLoader = viewModel.imageLoader,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.85f)
                                    .clip(RoundedCornerShape(topStart = RadarRadius.Small, topEnd = RadarRadius.Small))
                                    .background(RadarColors.Soft)
                            )
                            Text(
                                illust.title,
                                color = RadarColors.Ink,
                                fontSize = RadarType.Caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                if (loading && illusts.isEmpty()) {
                    item(span = { GridItemSpan(2) }) {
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
                if (hasMore) {
                    item(span = { GridItemSpan(2) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(onClick = onLoadMore, enabled = !loading) {
                                Text(if (loading) "加载中..." else "加载更多")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyFollowingSheet(
    state: MyFollowingUiState,
    viewModel: RadarViewModel,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RadarColors.Bg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 14.dp)
        ) {
            SheetTopBar(title = "我的关注", onDismiss = onDismiss)
            Spacer(Modifier.height(10.dp))
            if (state.error != null) {
                Text(state.error, color = RadarColors.DangerFg, fontSize = RadarType.Caption)
                Spacer(Modifier.height(RadarSpacing.Sm))
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(state.users, key = { it.user.id }) { preview ->
                    Surface(
                        color = RadarColors.Card,
                        shape = RoundedCornerShape(RadarRadius.Medium),
                        border = BorderStroke(1.dp, RadarColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        viewModel.openArtistProfile(preview.user)
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtistAvatar(
                                    url = preview.user.profileImageUrls.best,
                                    imageLoader = viewModel.imageLoader,
                                    size = 38.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    preview.user.name,
                                    color = RadarColors.Ink,
                                    fontSize = RadarType.Body,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        viewModel.pinSeedArtist(preview.user)
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("2-Hop深挖", fontSize = RadarType.Badge)
                                }
                            }
                            if (preview.illusts.isNotEmpty()) {
                                Spacer(Modifier.height(RadarSpacing.Sm))
                                SampleIllustStrip(
                                    illusts = preview.illusts,
                                    imageLoader = viewModel.imageLoader,
                                    onIllustClick = { viewModel.openIllustDetail(it) }
                                )
                            }
                        }
                    }
                }
                if (state.loading && state.users.isEmpty()) {
                    item {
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
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.loadMyFollowing(loadMore = true) },
                                enabled = !state.loading
                            ) {
                                Text(if (state.loading) "加载中..." else "加载更多")
                            }
                        }
                    }
                }
            }
        }
    }
}
