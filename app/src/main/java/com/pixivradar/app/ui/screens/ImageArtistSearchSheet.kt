package com.pixivradar.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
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
import com.pixivradar.app.pixiv.ImageArtistMatch
import com.pixivradar.app.pixiv.ImageArtistSearchClient
import com.pixivradar.app.pixiv.IqdbMatchedPost
import com.pixivradar.app.pixiv.NaiTagFormat
import com.pixivradar.app.pixiv.PixivUser
import com.pixivradar.app.pixiv.SauceOriginHit
import com.pixivradar.app.ui.ImageSearchUiState
import com.pixivradar.app.ui.RadarViewModel
import com.pixivradar.app.ui.components.ArtistAvatar
import com.pixivradar.app.ui.components.sheetEntrance
import com.pixivradar.app.ui.components.SheetTopBar
import com.pixivradar.app.ui.components.BentoIllustCollage
import com.pixivradar.app.ui.components.MonoTagCopyChip
import com.pixivradar.app.ui.components.NaiAvailabilityBadge
import com.pixivradar.app.ui.components.RadarBadge
import com.pixivradar.app.ui.components.RadarFilterChip
import com.pixivradar.app.ui.theme.RadarColors
import com.pixivradar.app.ui.theme.RadarRadius
import com.pixivradar.app.ui.theme.RadarSpacing
import com.pixivradar.app.ui.theme.RadarType
import java.util.Locale

@Composable
fun ImageArtistSearchSheet(
    state: ImageSearchUiState,
    viewModel: RadarViewModel,
    onDismiss: () -> Unit
) {
    val radarUi by viewModel.radarUi.collectAsState()
    val stylePool by viewModel.stylePool.collectAsState()
    val poolTagSet = remember(stylePool) {
        stylePool.map { it.suggestedTag.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()
    }

    var showUrlBox by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("") }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.analyzeImageFromUri(uri)
        }
    }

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
                    title = "以图寻师 · 多引擎",
                    subtitle = "Kaloscope 画风 + IQDB + SauceNAO / ASCII2D",
                    onDismiss = onDismiss,
                    modifier = Modifier.padding(horizontal = RadarSpacing.Page, vertical = RadarSpacing.Sm),
                    actions = {
                        OutlinedButton(
                            onClick = { galleryPicker.launch("image/*") },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(RadarRadius.Pill),
                            border = BorderStroke(1.dp, RadarColors.AccentBorder)
                        ) {
                            Icon(
                                Icons.Default.AddPhotoAlternate,
                                contentDescription = null,
                                tint = RadarColors.Accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(RadarSpacing.Xs))
                            Text("选图", color = RadarColors.Accent, fontSize = RadarType.Caption, fontWeight = FontWeight.SemiBold)
                        }
                    }
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Source Image & Engine Controls Card
                    item {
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
                                val hasImage = state.previewUri != null || !state.previewUrl.isNullOrBlank()
                                if (!hasImage) {
                                    // Empty Image Dropzone
                                    Surface(
                                        color = RadarColors.Soft,
                                        shape = RoundedCornerShape(RadarRadius.Medium),
                                        border = BorderStroke(1.dp, RadarColors.AccentBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { galleryPicker.launch("image/*") }
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 26.dp, horizontal = 16.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                                        ) {
                                            Icon(
                                                Icons.Default.ImageSearch,
                                                contentDescription = null,
                                                tint = RadarColors.Accent,
                                                modifier = Modifier.size(38.dp)
                                            )
                                            Text(
                                                text = "从相册选择任意插画或 AI 跑图",
                                                color = RadarColors.Ink,
                                                fontSize = RadarType.Subtitle,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "支持截图、二次元插画与 NovelAI 生成图，自动识别最接近的 Danbooru 画师串",
                                                color = RadarColors.Muted,
                                                fontSize = RadarType.Caption
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm),
                                                modifier = Modifier.padding(top = 4.dp)
                                            ) {
                                                Button(
                                                    onClick = { galleryPicker.launch("image/*") },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = RadarColors.Accent,
                                                        contentColor = RadarColors.OnAccent
                                                    ),
                                                    shape = RoundedCornerShape(RadarRadius.Pill),
                                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                                ) {
                                                    Icon(Icons.Default.AddPhotoAlternate, null, Modifier.size(16.dp))
                                                    Spacer(Modifier.width(5.dp))
                                                    Text("打开相册", fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold)
                                                }
                                                OutlinedButton(
                                                    onClick = { showUrlBox = !showUrlBox },
                                                    shape = RoundedCornerShape(RadarRadius.Pill),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                                ) {
                                                    Icon(Icons.Default.Link, null, Modifier.size(15.dp))
                                                    Spacer(Modifier.width(RadarSpacing.Xs))
                                                    Text("贴链接", fontSize = RadarType.Caption)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    // Selected Image Preview Row
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = state.previewUri ?: state.previewUrl,
                                            imageLoader = viewModel.imageLoader,
                                            contentDescription = "待分析图片",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(76.dp)
                                                .clip(RoundedCornerShape(RadarRadius.Medium))
                                                .background(RadarColors.Soft)
                                                .clickable { galleryPicker.launch("image/*") }
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(RadarSpacing.Xs)
                                        ) {
                                            Text(
                                                text = state.sourceLabel.ifBlank { "已选参考图" },
                                                color = RadarColors.Ink,
                                                fontSize = RadarType.Body,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (state.totalElapsedMs > 0L && !state.loading) {
                                                Text(
                                                    text = "双引擎完成 · 耗时 ${String.format(Locale.US, "%.1fs", state.totalElapsedMs / 1000.0)} · 共 ${state.matches.size} 位画师",
                                                    color = RadarColors.Muted,
                                                    fontSize = RadarType.Caption
                                                )
                                            } else if (state.loading) {
                                                Text(
                                                    text = "正在并行分析画风特征与视觉反查...",
                                                    color = RadarColors.Accent,
                                                    fontSize = RadarType.Caption
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                OutlinedButton(
                                                    onClick = { galleryPicker.launch("image/*") },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    shape = RoundedCornerShape(RadarRadius.Pill),
                                                    modifier = Modifier.height(30.dp)
                                                ) {
                                                    Text("换图", fontSize = RadarType.Caption)
                                                }
                                                OutlinedButton(
                                                    onClick = { showUrlBox = !showUrlBox },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    shape = RoundedCornerShape(RadarRadius.Pill),
                                                    modifier = Modifier.height(30.dp)
                                                ) {
                                                    Text("链接", fontSize = RadarType.Caption)
                                                }
                                                if (state.imageBytes != null && !state.loading) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            viewModel.reanalyzeCurrentImage(state.selectedModel, state.topK)
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                        shape = RoundedCornerShape(RadarRadius.Pill),
                                                        modifier = Modifier.height(30.dp)
                                                    ) {
                                                        Icon(Icons.Default.Refresh, null, Modifier.size(13.dp))
                                                        Spacer(Modifier.width(3.dp))
                                                        Text("重跑", fontSize = RadarType.Caption)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Optional URL Paste Row
                                if (showUrlBox) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = urlInput,
                                            onValueChange = { urlInput = it },
                                            placeholder = { Text("https://... 图片直链", fontSize = RadarType.Caption) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                showUrlBox = false
                                                viewModel.analyzeImageFromUrl(urlInput)
                                            },
                                            enabled = !state.loading && urlInput.isNotBlank(),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = RadarColors.Accent,
                                                contentColor = RadarColors.OnAccent
                                            ),
                                            shape = RoundedCornerShape(RadarRadius.Small)
                                        ) {
                                            Text("分析", fontSize = RadarType.Body)
                                        }
                                    }
                                }

                                // Model & Top-K Selector Strip
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ImageArtistSearchClient.SUPPORTED_MODELS.forEach { model ->
                                        val shortName = model
                                            .replace("Kaloscope ", "")
                                            .replace(" Preview", "")
                                        RadarFilterChip(
                                            label = shortName,
                                            selected = state.selectedModel == model,
                                            onClick = {
                                                if (state.selectedModel != model && !state.loading) {
                                                    viewModel.reanalyzeCurrentImage(model, state.topK)
                                                }
                                            }
                                        )
                                    }
                                    listOf(8, 12, 18).forEach { k ->
                                        RadarFilterChip(
                                            label = "Top-$k",
                                            selected = state.topK == k,
                                            onClick = {
                                                if (state.topK != k && !state.loading) {
                                                    viewModel.reanalyzeCurrentImage(state.selectedModel, k)
                                                }
                                            }
                                        )
                                    }
                                    RadarFilterChip(
                                        label = "SauceNAO",
                                        selected = state.enableSaucenao,
                                        onClick = {
                                            if (!state.loading) {
                                                viewModel.toggleImageSearchThirdEngines(!state.enableSaucenao, state.enableAscii2d)
                                            }
                                        }
                                    )
                                    RadarFilterChip(
                                        label = "ASCII2D",
                                        selected = state.enableAscii2d,
                                        onClick = {
                                            if (!state.loading) {
                                                viewModel.toggleImageSearchThirdEngines(state.enableSaucenao, !state.enableAscii2d)
                                            }
                                        }
                                    )
                                }

                                // Multi-Engine Live Status Grid
                                if (state.loading || state.kaloscopeResult != null || state.iqdbResult != null) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                                        ) {
                                            EngineStatusPill(
                                                title = "Kaloscope 画风",
                                                loading = state.kaloscopeLoading,
                                                successText = state.kaloscopeResult?.takeIf { it.error == null }?.let {
                                                    "命中 ${it.hits.size} 位 · ${String.format(Locale.US, "%.1fs", it.elapsedMs / 1000.0)}"
                                                },
                                                errorText = state.kaloscopeResult?.error,
                                                modifier = Modifier.weight(1f)
                                            )
                                            EngineStatusPill(
                                                title = "Danbooru IQDB",
                                                loading = state.iqdbLoading,
                                                successText = state.iqdbResult?.takeIf { it.error == null }?.let {
                                                    if (it.posts.isNotEmpty()) "命中 ${it.posts.size} 篇原图" else "无原图命中"
                                                },
                                                errorText = state.iqdbResult?.error,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (state.enableSaucenao || state.enableAscii2d) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                                            ) {
                                                if (state.enableSaucenao) {
                                                    EngineStatusPill(
                                                        title = "SauceNAO 原图",
                                                        loading = state.saucenaoLoading,
                                                        successText = state.saucenaoResult?.takeIf { it.error == null }?.let {
                                                            if (it.hits.isNotEmpty()) "命中 ${it.hits.size} 条出处" else "无原图命中"
                                                        },
                                                        errorText = state.saucenaoResult?.error,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                                if (state.enableAscii2d) {
                                                    EngineStatusPill(
                                                        title = "ASCII2D 检索",
                                                        loading = state.ascii2dLoading,
                                                        successText = state.ascii2dResult?.takeIf { it.error == null }?.let {
                                                            if (it.hits.isNotEmpty()) "命中 ${it.hits.size} 位画师" else "无直接命中"
                                                        },
                                                        errorText = state.ascii2dResult?.error,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Error Banner (if both failed or download failed)
                    if (!state.error.isNullOrBlank()) {
                        item {
                            Surface(
                                color = RadarColors.RoseBg,
                                shape = RoundedCornerShape(RadarRadius.Medium),
                                border = BorderStroke(1.dp, RadarColors.RoseFg.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.ErrorOutline, null, tint = RadarColors.RoseFg, modifier = Modifier.size(18.dp))
                                    Text(state.error, color = RadarColors.RoseFg, fontSize = RadarType.Caption, lineHeight = 17.sp)
                                }
                            }
                        }
                    }

                    // 3. IQDB Matched Original Posts Strip (if any)
                    val iqdbPosts = state.iqdbResult?.posts.orEmpty()
                    if (iqdbPosts.isNotEmpty()) {
                        item {
                            IqdbOriginStrip(
                                posts = iqdbPosts,
                                viewModel = viewModel,
                                naiTagFormat = radarUi.naiTagFormat
                            )
                        }
                    }

                    val sauceHits = state.saucenaoResult?.hits.orEmpty() + state.ascii2dResult?.hits.orEmpty()
                    if (sauceHits.isNotEmpty()) {
                        item {
                            SauceOriginStrip(
                                hits = sauceHits,
                                viewModel = viewModel,
                                naiTagFormat = radarUi.naiTagFormat
                            )
                        }
                    }

                    // 4. Batch Copy NAI Mix Bar
                    if (state.matches.isNotEmpty()) {
                        item {
                            Surface(
                                color = RadarColors.AccentBg,
                                shape = RoundedCornerShape(RadarRadius.Medium),
                                border = BorderStroke(1.dp, RadarColors.AccentBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "相似画师结果 (${state.matches.size})",
                                            color = RadarColors.Ink,
                                            fontSize = RadarType.Body,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "按双引擎命中与 Kaloscope 画风相似度排序",
                                            color = RadarColors.Muted,
                                            fontSize = RadarType.Badge
                                        )
                                    }
                                    Button(
                                        onClick = { viewModel.copyTopImageSearchNaiTags(5) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = RadarColors.Accent,
                                            contentColor = RadarColors.OnAccent
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(RadarRadius.Pill)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, null, Modifier.size(14.dp))
                                        Spacer(Modifier.width(RadarSpacing.Xs))
                                        Text("复制 Top-5 画师串", fontSize = RadarType.Caption, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    // 5. Loading Shimmer Placeholder
                    if (state.loading && state.matches.isEmpty()) {
                        item {
                            Surface(
                                color = RadarColors.Card,
                                shape = RoundedCornerShape(RadarRadius.Medium),
                                border = BorderStroke(1.dp, RadarColors.Border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = RadarColors.Accent,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = "双引擎正在分析画风并拉取画师代表作...",
                                        color = RadarColors.Muted,
                                        fontSize = RadarType.Body
                                    )
                                }
                            }
                        }
                    }

                    // 6. Matched Artist Cards
                    items(
                        items = state.matches,
                        key = { it.artistTag }
                    ) { match ->
                        val isInPool = match.card.inStylePool ||
                            match.artistTag.lowercase(Locale.ROOT) in poolTagSet
                        ImageSearchArtistCard(
                            match = match,
                            inStylePool = isInPool,
                            naiTagFormat = radarUi.naiTagFormat,
                            viewModel = viewModel
                        )
                    }

                    item { Spacer(Modifier.height(RadarSpacing.Lg)) }
                }
            }
        }
    }
}

@Composable
private fun EngineStatusPill(
    title: String,
    loading: Boolean,
    successText: String?,
    errorText: String?,
    modifier: Modifier = Modifier
) {
    val bg = when {
        loading -> RadarColors.Soft
        errorText != null -> RadarColors.RoseBg
        else -> RadarColors.HumanBg
    }
    val fg = when {
        loading -> RadarColors.Muted
        errorText != null -> RadarColors.RoseFg
        else -> RadarColors.HumanFg
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(RadarRadius.Small),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 1.8.dp,
                    color = RadarColors.Accent
                )
            } else {
                Icon(
                    imageVector = if (errorText != null) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = RadarColors.Ink,
                    fontSize = RadarType.Badge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = when {
                        loading -> "分析中..."
                        errorText != null -> errorText
                        else -> successText ?: "已完成"
                    },
                    color = fg,
                    fontSize = RadarType.Badge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun IqdbOriginStrip(
    posts: List<IqdbMatchedPost>,
    viewModel: RadarViewModel,
    naiTagFormat: NaiTagFormat
) {
    Surface(
        color = RadarColors.Card,
        shape = RoundedCornerShape(RadarRadius.Medium),
        border = BorderStroke(1.dp, RadarColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RadarBadge(
                    text = "IQDB 原图反查",
                    fg = RadarColors.AmberFg,
                    bg = RadarColors.AmberBg
                )
                Text(
                    text = "在 Danbooru 找到 ${posts.size} 篇视觉高度相似的入库图",
                    color = RadarColors.Muted,
                    fontSize = RadarType.Caption
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
            ) {
                posts.forEach { post ->
                    Surface(
                        color = RadarColors.Soft,
                        shape = RoundedCornerShape(RadarRadius.Small),
                        border = BorderStroke(1.dp, RadarColors.Border),
                        modifier = Modifier
                            .width(148.dp)
                            .clickable {
                                val firstTag = post.artistTags.firstOrNull()
                                if (!firstTag.isNullOrBlank()) {
                                    viewModel.copyFormattedNaiTag(firstTag)
                                }
                            }
                    ) {
                        Column(modifier = Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(RadarSpacing.Xs)) {
                            Box {
                                AsyncImage(
                                    model = post.previewUrl,
                                    imageLoader = viewModel.imageLoader,
                                    contentDescription = "IQDB #${post.postId}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(84.dp)
                                        .clip(RoundedCornerShape(RadarRadius.Small))
                                )
                                RadarBadge(
                                    text = "${post.similarityPercent}%",
                                    fg = Color.White,
                                    bg = Color(0xBB17223B),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                )
                            }
                            Text(
                                text = post.artistTags.firstOrNull()?.let { naiTagFormat.format(it) } ?: "Danbooru #${post.postId}",
                                color = RadarColors.Ink,
                                fontSize = RadarType.Badge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Post #${post.postId} · 点击复制",
                                color = RadarColors.Muted,
                                fontSize = RadarType.Badge,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageSearchArtistCard(
    match: ImageArtistMatch,
    inStylePool: Boolean,
    naiTagFormat: NaiTagFormat,
    viewModel: RadarViewModel
) {
    val card = match.card
    val formattedTag = remember(match.artistTag, naiTagFormat) {
        naiTagFormat.format(match.artistTag)
    }

    Surface(
        color = RadarColors.Card,
        shape = RoundedCornerShape(RadarRadius.Medium),
        border = BorderStroke(
            1.dp,
            if (match.isDualHit) RadarColors.AccentBorder else RadarColors.Border
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
        ) {
            // Artist Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                ArtistAvatar(
                    url = card.user.profileImageUrls.best,
                    imageLoader = viewModel.imageLoader,
                    size = 40.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = match.artistTag,
                            color = RadarColors.Ink,
                            fontSize = RadarType.Subtitle,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        val simLabel = when {
                            match.isDualHit -> "${match.hitEngineCount}引擎 ${String.format(Locale.US, "%.1f%%", (match.kaloscopeProbability ?: ((match.sauceSimilarityPercent ?: match.iqdbSimilarityPercent ?: 80) / 100.0)) * 100.0)}"
                            match.kaloscopeProbability != null -> "画风 ${String.format(Locale.US, "%.1f%%", match.kaloscopeProbability * 100.0)}"
                            else -> "IQDB ${match.iqdbSimilarityPercent ?: 0}%"
                        }
                        RadarBadge(
                            text = simLabel,
                            fg = if (match.isDualHit) RadarColors.OnAccent else RadarColors.Accent,
                            bg = if (match.isDualHit) RadarColors.Accent else RadarColors.AccentBg
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NaiAvailabilityBadge(
                            tag = card.danbooruTag,
                            postCount = card.danbooruPostCount
                        )
                        if (card.hasCharacterBleedRisk) {
                            val pct = (card.dominantCharacterRatio * 100).toInt()
                            RadarBadge(
                                text = "⚠ 角色锁定 ${pct}%",
                                fg = RadarColors.RoseFg,
                                bg = RadarColors.RoseBg
                            )
                        } else if (card.isPureStyleClean) {
                            RadarBadge(
                                text = "✦ 纯画风稳出",
                                fg = RadarColors.HumanFg,
                                bg = RadarColors.HumanBg
                            )
                        }
                        if (!card.fromDanbooruReverse && card.user.id < 9_000_000_000L) {
                            RadarBadge(
                                text = "Pixiv 已关联",
                                fg = RadarColors.HumanFg,
                                bg = RadarColors.HumanBg
                            )
                        }
                    }
                }
            }

            // 1-Tap Copy NAI Tag Chip
            MonoTagCopyChip(
                formattedTag = formattedTag,
                onClick = { viewModel.copyFormattedNaiTag(match.artistTag) },
                modifier = Modifier.fillMaxWidth()
            )

            // Representative Artworks Bento Collage
            if (card.sampleIllusts.isNotEmpty()) {
                BentoIllustCollage(
                    illusts = card.sampleIllusts,
                    imageLoader = viewModel.imageLoader,
                    onIllustClick = { clicked ->
                        viewModel.openIllustDetail(clicked, card.sampleIllusts)
                    }
                )
            }

            // Action Buttons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { viewModel.quickAddToStylePoolAndCopy(card) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (inStylePool) RadarColors.HumanBg else RadarColors.Accent,
                        contentColor = if (inStylePool) RadarColors.HumanFg else RadarColors.OnAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                    shape = RoundedCornerShape(RadarRadius.Small),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Icon(
                        if (inStylePool) Icons.Default.AutoAwesome else Icons.Default.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(RadarSpacing.Xs))
                    Text(
                        if (inStylePool) "已在画风池" else "收进画风池",
                        fontSize = RadarType.Caption,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = { viewModel.deepDigFromImageArtist(match) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
                    shape = RoundedCornerShape(RadarRadius.Small),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Explore, null, Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("深挖关联", fontSize = RadarType.Caption, maxLines = 1)
                }

                if (!card.fromDanbooruReverse && card.user.id < 9_000_000_000L) {
                    OutlinedButton(
                        onClick = { viewModel.openArtistProfile(card.user) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
                        shape = RoundedCornerShape(RadarRadius.Small)
                    ) {
                        Icon(Icons.Default.Person, null, Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("主页", fontSize = RadarType.Caption, maxLines = 1)
                    }
                } else {
                    IconButton(
                        onClick = { viewModel.muteArtist(card.user) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Default.Block, contentDescription = "屏蔽", tint = RadarColors.Muted, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
    }
}


@Composable
private fun SauceOriginStrip(
    hits: List<SauceOriginHit>,
    viewModel: RadarViewModel,
    naiTagFormat: NaiTagFormat
) {
    Surface(
        color = RadarColors.Card,
        shape = RoundedCornerShape(RadarRadius.Medium),
        border = BorderStroke(1.dp, RadarColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RadarBadge(
                    text = "Pixiv 原图出处",
                    fg = RadarColors.Accent,
                    bg = RadarColors.AccentBg
                )
                Text(
                    text = "SauceNAO / ASCII2D 命中 ${hits.size} 条来源（点击进主页或复制）",
                    color = RadarColors.Muted,
                    fontSize = RadarType.Badge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
            ) {
                hits.forEach { hit ->
                    Surface(
                        color = RadarColors.Soft,
                        shape = RoundedCornerShape(RadarRadius.Small),
                        border = BorderStroke(1.dp, RadarColors.Border),
                        modifier = Modifier
                            .width(164.dp)
                            .clickable {
                                when {
                                    hit.pixivUserId != null -> {
                                        viewModel.openArtistProfile(
                                            PixivUser(
                                                id = hit.pixivUserId,
                                                name = hit.pixivUserName.ifBlank { hit.resolvedDanbooruTag ?: "UID ${hit.pixivUserId}" }
                                            )
                                        )
                                    }
                                    !hit.resolvedDanbooruTag.isNullOrBlank() -> {
                                        viewModel.copyFormattedNaiTag(hit.resolvedDanbooruTag)
                                    }
                                }
                            }
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(RadarSpacing.Xs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadarBadge(
                                    text = hit.engine,
                                    fg = RadarColors.Ink,
                                    bg = RadarColors.Card
                                )
                                RadarBadge(
                                    text = "${hit.similarityPercent}%",
                                    fg = RadarColors.HumanFg,
                                    bg = RadarColors.HumanBg
                                )
                            }
                            Text(
                                text = hit.resolvedDanbooruTag?.let { naiTagFormat.format(it) }
                                    ?: hit.pixivUserName.ifBlank { hit.title.ifBlank { "原图命中" } },
                                color = RadarColors.Ink,
                                fontSize = RadarType.Caption,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    hit.pixivUserId != null -> "Pixiv UID ${hit.pixivUserId} · 点击看主页"
                                    hit.danbooruPostId != null -> "Danbooru #${hit.danbooruPostId}"
                                    else -> "外部来源"
                                },
                                color = RadarColors.Muted,
                                fontSize = RadarType.Badge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
