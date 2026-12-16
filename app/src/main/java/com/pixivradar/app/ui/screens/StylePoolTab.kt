package com.pixivradar.app.ui.screens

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pixivradar.app.data.StylePoolArtistEntity
import com.pixivradar.app.pixiv.PixivUser
import com.pixivradar.app.pixiv.ProfileImageUrls
import com.pixivradar.app.ui.RadarViewModel
import com.pixivradar.app.ui.components.EmptyPlaceholderCard
import com.pixivradar.app.ui.components.MonoTagCopyChip
import com.pixivradar.app.ui.components.NeuralStyleGraph
import com.pixivradar.app.ui.components.RadarBadge
import com.pixivradar.app.ui.components.RadarFilterChip
import com.pixivradar.app.ui.components.staggeredEntrance
import com.pixivradar.app.ui.theme.RadarColors
import com.pixivradar.app.ui.theme.RadarRadius
import com.pixivradar.app.ui.theme.RadarSpacing
import com.pixivradar.app.ui.theme.RadarType

@Composable
fun StylePoolTab(viewModel: RadarViewModel) {
    val items by viewModel.stylePool.collectAsState()
    val radarUi by viewModel.radarUi.collectAsState()
    var filterStatus by remember { mutableStateOf("ALL") }
    var viewMode by remember { mutableStateOf("GRAPH") } // "GRAPH" | "MOODBOARD"
    var editingItem by remember { mutableStateOf<StylePoolArtistEntity?>(null) }

    val keepCount = remember(items) { items.count { it.status == "KEEP" } }
    val maybeCount = remember(items) { items.count { it.status == "MAYBE" } }
    val archiveCount = remember(items) { items.count { it.status == "ARCHIVE" } }

    val filtered = remember(items, filterStatus) {
        if (filterStatus == "ALL") items else items.filter { it.status == filterStatus }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Editorial Header + View Switcher
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = if (viewMode == "GRAPH") "画风神经网络" else "画风情绪板",
                            color = RadarColors.Ink,
                            fontSize = RadarType.Display,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp
                        )
                        Text(
                            text = "复制格式：${radarUi.naiTagFormat.label}",
                            color = RadarColors.Muted,
                            fontSize = RadarType.Caption
                        )
                    }

                    // Segmented Switch: Neural Graph vs Moodboard
                    Surface(
                        color = RadarColors.Soft,
                        shape = RoundedCornerShape(RadarRadius.Pill),
                        border = BorderStroke(1.dp, RadarColors.Border)
                    ) {
                        Row(modifier = Modifier.padding(3.dp)) {
                            StyleViewTogglePill(
                                label = "星图",
                                icon = Icons.Default.Hub,
                                selected = viewMode == "GRAPH",
                                onClick = { viewMode = "GRAPH" }
                            )
                            StyleViewTogglePill(
                                label = "情绪板",
                                icon = Icons.Default.GridView,
                                selected = viewMode == "MOODBOARD",
                                onClick = { viewMode = "MOODBOARD" }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "全部 ${items.size}",
                        "KEEP" to "KEEP $keepCount",
                        "MAYBE" to "待试 $maybeCount",
                        "ARCHIVE" to "归档 $archiveCount"
                    ).forEach { (code, label) ->
                        RadarFilterChip(
                            label = label,
                            selected = filterStatus == code,
                            onClick = { filterStatus = code }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    if (items.isEmpty()) {
                        EmptyPlaceholderCard(
                            icon = Icons.Default.AutoAwesome,
                            title = "画风池还是空的",
                            subtitle = "在雷达页遇到喜欢的画师时，点「收池+复制」即可把画师节点与风格突触自动织入你的大脑星图。",
                            primaryActionLabel = "去雷达页逛逛",
                            onPrimaryAction = { viewModel.selectTab(0) }
                        )
                    } else {
                        EmptyPlaceholderCard(
                            icon = Icons.Default.Search,
                            title = "该状态下暂无画师",
                            subtitle = "画风池里有 ${items.size} 位画师，但当前筛选下没有。切回「全部」查看。",
                            primaryActionLabel = "查看全部",
                            onPrimaryAction = { filterStatus = "ALL" }
                        )
                    }
                }
            } else if (viewMode == "GRAPH") {
                NeuralStyleGraph(
                    items = filtered,
                    naiTagFormat = radarUi.naiTagFormat,
                    imageLoader = viewModel.imageLoader,
                    localizeStyleTag = viewModel::localizeStyleTag,
                    onOpenArtist = { item ->
                        if (item.userId > 0L) {
                            viewModel.openArtistProfile(
                                PixivUser(
                                    id = item.userId,
                                    name = item.name,
                                    account = item.account,
                                    profileImageUrls = ProfileImageUrls(medium = item.avatarUrl)
                                )
                            )
                        }
                    },
                    onCopySingleTag = { tag -> viewModel.copyFormattedNaiTag(tag) },
                    onCopyClusterPrompt = { tags -> viewModel.copyClusterMixPrompt(tags) },
                    onLookupBooru = { item -> viewModel.lookupDanbooruForStylePool(item) },
                    onPinSeed = { item ->
                        if (item.userId > 0L) {
                            viewModel.pinSeedArtist(
                                PixivUser(
                                    id = item.userId,
                                    name = item.name,
                                    account = item.account,
                                    profileImageUrls = ProfileImageUrls(medium = item.avatarUrl)
                                )
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 12.dp)
                )
            } else {
                // 2-Column Moodboard Grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(RadarSpacing.Md)
                ) {
                    itemsIndexed(filtered, key = { _, it -> it.userId }) { index, item ->
                        MoodboardStyleCard(
                            item = item,
                            formattedTag = if (item.suggestedTag.isNotBlank()) radarUi.naiTagFormat.format(item.suggestedTag) else "",
                            imageLoader = viewModel.imageLoader,
                            onOpenArtist = {
                                if (item.userId > 0L) {
                                    viewModel.openArtistProfile(
                                        PixivUser(
                                            id = item.userId,
                                            name = item.name,
                                            account = item.account,
                                            profileImageUrls = ProfileImageUrls(medium = item.avatarUrl)
                                        )
                                    )
                                }
                            },
                            onCopyTag = { viewModel.copyFormattedNaiTag(item.suggestedTag) },
                            onLookupBooru = { viewModel.lookupDanbooruForStylePool(item) },
                            onEdit = { editingItem = item },
                            onDelete = { viewModel.removeFromStylePool(item.userId) },
                            modifier = Modifier.staggeredEntrance(index)
                        )
                    }
                }
            }
        }

        if (keepCount > 0) {
            ExtendedFloatingActionButton(
                onClick = { viewModel.copyAllKeepStylePoolPrompt() },
                containerColor = RadarColors.Accent,
                contentColor = RadarColors.OnAccent,
                shape = RoundedCornerShape(RadarRadius.Medium),
                icon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = { Text("复制全部 KEEP ($keepCount)", fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            )
        }
    }

    editingItem?.let { item ->
        EditStylePoolDialog(
            item = item,
            onDismiss = { editingItem = null },
            onSave = { tag, note, status ->
                viewModel.updateStylePoolItem(item.userId, tag, note, status)
                editingItem = null
            }
        )
    }
}

@Composable
private fun StyleViewTogglePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) RadarColors.Card else Color.Transparent,
        shape = RoundedCornerShape(RadarRadius.Pill),
        shadowElevation = if (selected) 1.dp else 0.dp,
        modifier = Modifier.heightIn(min = RadarSpacing.TouchTarget).semantics { role = Role.Tab; this.selected = selected; contentDescription = label }.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = RadarSpacing.Md, vertical = RadarSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Xs)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) RadarColors.Accent else RadarColors.Muted,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = if (selected) RadarColors.Ink else RadarColors.Muted,
                fontSize = RadarType.Caption,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

@Composable
private fun MoodboardStyleCard(
    item: StylePoolArtistEntity,
    formattedTag: String,
    imageLoader: coil.ImageLoader,
    onOpenArtist: () -> Unit,
    onCopyTag: () -> Unit,
    onLookupBooru: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = RadarColors.Card,
        shape = RoundedCornerShape(RadarRadius.Medium),
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, RadarColors.Border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            // Tall Cover Image
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.95f)
                    .clip(RoundedCornerShape(topStart = RadarRadius.Medium, topEnd = RadarRadius.Medium))
                    .background(RadarColors.Soft)
                    .clickable(onClick = onOpenArtist)
            ) {
                AsyncImage(
                    model = item.sampleImageUrl.ifBlank { item.avatarUrl },
                    contentDescription = item.name,
                    imageLoader = imageLoader,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                RadarBadge(
                    text = item.status,
                    fg = Color.White,
                    bg = when (item.status) {
                        "KEEP" -> Color(0xCC147A59)
                        "MAYBE" -> Color(0xCCB3620A)
                        else -> Color(0xBB4B5563)
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
            }

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.name,
                    color = RadarColors.Ink,
                    fontSize = RadarType.Body,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (formattedTag.isNotBlank()) {
                    MonoTagCopyChip(
                        formattedTag = formattedTag,
                        onClick = onCopyTag,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedButton(
                        onClick = onLookupBooru,
                        shape = RoundedCornerShape(RadarRadius.Small),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(RadarSpacing.Xs))
                        Text("匹配 Booru", fontSize = RadarType.Caption)
                    }
                }

                if (item.styleNote.isNotBlank()) {
                    Text(
                        text = item.styleNote,
                        color = RadarColors.Muted,
                        fontSize = RadarType.Badge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(RadarSpacing.TouchTarget)) {
                        Icon(Icons.Default.Edit, contentDescription = "编辑", tint = RadarColors.Muted, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(RadarSpacing.TouchTarget)) {
                        Icon(Icons.Default.Delete, contentDescription = "删除", tint = RadarColors.DangerFg, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun EditStylePoolDialog(
    item: StylePoolArtistEntity,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var tag by remember(item) { mutableStateOf(item.suggestedTag) }
    var note by remember(item) { mutableStateOf(item.styleNote) }
    var status by remember(item) { mutableStateOf(item.status) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑画风：${item.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text("Danbooru 画师标签（不含 artist: 前缀）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("画风笔记（写 厚涂/水彩/逆光 可自动连入星图）") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("KEEP", "MAYBE", "ARCHIVE").forEach { st ->
                        RadarFilterChip(label = st, selected = status == st, onClick = { status = st })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(tag.trim(), note.trim(), status) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = RadarColors.Accent,
                    contentColor = RadarColors.OnAccent
                )
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
