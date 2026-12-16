package com.pixivradar.app.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixivradar.app.engine.MicroMemoryModel
import com.pixivradar.app.pixiv.NaiTagFormat
import com.pixivradar.app.ui.RadarViewModel
import com.pixivradar.app.ui.components.ArtistAvatar
import com.pixivradar.app.ui.components.RadarBadge
import com.pixivradar.app.ui.components.RadarFilterChip
import com.pixivradar.app.ui.components.SettingsActionRow
import com.pixivradar.app.ui.components.SettingsGroupSection
import com.pixivradar.app.ui.components.SettingsSwitchRow
import com.pixivradar.app.ui.theme.AppThemeMode
import com.pixivradar.app.ui.theme.RadarColors
import com.pixivradar.app.ui.theme.RadarRadius
import com.pixivradar.app.ui.theme.RadarSpacing
import com.pixivradar.app.ui.theme.RadarType

@Composable
fun ProfileTab(
    viewModel: RadarViewModel,
    onLaunchOAuth: (Uri) -> Unit
) {
    val session by viewModel.session.collectAsState()
    val radarUi by viewModel.radarUi.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val followed by viewModel.followedArtists.collectAsState()
    val muted by viewModel.mutedArtists.collectAsState()
    val seenCount by viewModel.seenCount.collectAsState()
    val importedNaiCount by viewModel.importedNaiTagCount.collectAsState()
    val memoryEpisodes by viewModel.memoryEpisodeCount.collectAsState()
    val memoryReport by viewModel.memoryReport.collectAsState()
    val syncing by viewModel.syncingFollowing.collectAsState()
    val testingProxy by viewModel.testingProxy.collectAsState()
    val proxyTestResult by viewModel.proxyTestResult.collectAsState()
    val testingGelbooru by viewModel.testingGelbooru.collectAsState()
    val gelbooruTestResult by viewModel.gelbooruTestResult.collectAsState()
    val testingKaloscope by viewModel.testingKaloscope.collectAsState()
    val kaloscopeTestResult by viewModel.kaloscopeTestResult.collectAsState()

    var showTokenDialog by remember { mutableStateOf(false) }
    var showImportNaiDialog by remember { mutableStateOf(false) }
    var showProxyDialog by remember { mutableStateOf(false) }
    var showGelbooruDialog by remember { mutableStateOf(false) }
    var showMemorySheet by remember { mutableStateOf(false) }
    var showImageSearchDialog by remember { mutableStateOf(false) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportFullBackupToUri(uri)
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importFullBackupFromUri(uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Editorial Account Hero Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(RadarRadius.Large))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(RadarColors.HeroStart, RadarColors.HeroEnd)
                        )
                    )
                    .padding(18.dp)
            ) {
                if (session == null) {
                    Column {
                        Text(
                            text = "Pixiv 账号",
                            color = Color.White,
                            fontSize = RadarType.Title,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(RadarSpacing.Xs))
                        Text(
                            text = "登录后同步关注图谱，开启全模式画师雷达与 2-Hop 深挖。",
                            color = Color(0xCCFFFFFF),
                            fontSize = RadarType.Body,
                            lineHeight = 18.sp
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onLaunchOAuth(viewModel.startPixivOAuthLogin()) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF17223B)
                                ),
                                shape = RoundedCornerShape(RadarRadius.Medium),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("OAuth 登录", fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showTokenDialog = true },
                                border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                                shape = RoundedCornerShape(RadarRadius.Medium),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Token 登录", color = Color.White, fontSize = RadarType.Body, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                        }
                    }
                } else {
                    val s = session!!
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ArtistAvatar(url = s.avatarUrl, imageLoader = viewModel.imageLoader, size = 48.dp)
                            Spacer(Modifier.width(RadarSpacing.Md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    s.userName,
                                    color = Color.White,
                                    fontSize = RadarType.Title,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("UID ${s.userId}", color = Color(0xBBFFFFFF), fontSize = RadarType.Caption)
                            }
                            Surface(
                                color = Color(0x28FFFFFF),
                                shape = RoundedCornerShape(RadarRadius.Pill),
                                modifier = Modifier.clickable { viewModel.logoutPixiv() }
                            ) {
                                Text(
                                    "退出",
                                    color = Color.White,
                                    fontSize = RadarType.Caption,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                        ) {
                            HeroStatTile("已关注", "${followed.size}", Modifier.weight(1f))
                            HeroStatTile("已过滤", "$seenCount", Modifier.weight(1f))
                            HeroStatTile("记忆样本", "$memoryEpisodes", Modifier.weight(1f))
                        }

                        Spacer(Modifier.height(RadarSpacing.Md))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                        ) {
                            HeroShortcutChip(
                                icon = Icons.Default.Sync,
                                label = if (syncing) "同步中" else "同步关注",
                                onClick = { if (!syncing) viewModel.syncFollowingList() },
                                modifier = Modifier.weight(1f)
                            )
                            HeroShortcutChip(
                                icon = Icons.Default.DynamicFeed,
                                label = "动态",
                                onClick = { viewModel.openFollowFeed() },
                                modifier = Modifier.weight(1f)
                            )
                            HeroShortcutChip(
                                icon = Icons.Default.Bookmark,
                                label = "收藏",
                                onClick = { viewModel.openMyBookmarks() },
                                modifier = Modifier.weight(1f)
                            )
                            HeroShortcutChip(
                                icon = Icons.Default.Groups,
                                label = "关注",
                                onClick = { viewModel.openMyFollowing() },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // v3.0 On-Device Dual-Memory Micro Model Section
        item {
            SettingsGroupSection(title = "本地小记忆模型 · 审美梳理 (v3.0)") {
                SettingsActionRow(
                    icon = Icons.Default.Memory,
                    title = "查看本地记忆画像与审美簇",
                    subtitle = "纯本地双记忆网络（短期遗忘曲线 + 长期 L2-SGD + 赫布突触），无需大模型",
                    trailingText = "$memoryEpisodes 条记忆",
                    onClick = {
                        viewModel.consolidateMemory()
                        showMemorySheet = true
                    },
                    showDivider = false
                )
            }
        }

        // Appearance Theme Section
        item {
            SettingsGroupSection(title = "界面外观") {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = RadarColors.Accent, modifier = Modifier.size(18.dp))
                        Text("画廊主题", color = RadarColors.Ink, fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            RadarFilterChip(
                                label = mode.label,
                                selected = themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) }
                            )
                        }
                    }
                }
            }
        }

        // NovelAI & v3.0 Algorithm Engine
        item {
            SettingsGroupSection(title = "NovelAI 与去重引擎") {
                SettingsActionRow(
                    icon = Icons.Default.FileUpload,
                    title = "批量导入已有 NAI 画师串",
                    subtitle = "粘贴常用画师词，雷达将永久避开这些画师",
                    trailingText = if (importedNaiCount > 0) "${importedNaiCount} 个" else "未导入",
                    onClick = { showImportNaiDialog = true }
                )

                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text("默认复制格式", color = RadarColors.Ink, fontSize = RadarType.Body, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(RadarSpacing.Sm))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        NaiTagFormat.entries.forEach { fmt ->
                            RadarFilterChip(
                                label = fmt.label,
                                selected = radarUi.naiTagFormat == fmt,
                                onClick = { viewModel.setNaiTagFormat(fmt) }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("已看画师复现策略", color = RadarColors.Ink, fontSize = RadarType.Body, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(RadarSpacing.Sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "严格零重复", 30 to "30天后解禁", 90 to "90天后解禁").forEach { (days, label) ->
                            RadarFilterChip(
                                label = label,
                                selected = radarUi.softSeenExpireDays == days,
                                onClick = { viewModel.setSoftSeenExpireDays(days) }
                            )
                        }
                    }
                }

                SettingsSwitchRow(
                    icon = Icons.Default.Hub,
                    title = "启用 2-Hop 多跳探索",
                    subtitle = "关联圈枯竭时自动沿优质未关注画师向外扩散",
                    checked = radarUi.multiHopEnabled,
                    onCheckedChange = { viewModel.toggleMultiHop() }
                )
                SettingsSwitchRow(
                    icon = Icons.Default.Verified,
                    title = "启用 Danbooru 可用性预检",
                    subtitle = "在雷达卡片实时标注 Danbooru 图量（≥50 稳出）",
                    checked = radarUi.enableNaiPrecheck,
                    onCheckedChange = { viewModel.toggleNaiPrecheck() },
                    showDivider = false
                )
            }
        }

        // Maintenance & Reset
        item {
            SettingsGroupSection(title = "数据维护") {
                SettingsActionRow(
                    icon = Icons.Default.FileDownload,
                    title = "导出全量数据与记忆备份 (.json)",
                    subtitle = "包含画风池、已看去重库、NAI 黑名单与本地记忆权重",
                    onClick = { exportBackupLauncher.launch("PixivRadar-Backup-v3.3.json") }
                )
                SettingsActionRow(
                    icon = Icons.Default.FileUpload,
                    title = "从备份文件恢复数据 (.json)",
                    subtitle = "换机或重装后无损合并画风池与审美记忆模型",
                    onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) }
                )
                SettingsActionRow(
                    icon = Icons.Default.RestartAlt,
                    title = "重置分页游标",
                    subtitle = "让种子重新从第 1 页开始深度翻页",
                    onClick = { viewModel.resetSeedCursors() }
                )
                SettingsActionRow(
                    icon = Icons.Default.AutoAwesome,
                    title = "重置 Bandit 推荐权重",
                    subtitle = "清除历史探索偏好重新学习",
                    onClick = { viewModel.resetBanditLearning() }
                )
                SettingsActionRow(
                    icon = Icons.Default.CleaningServices,
                    title = "清空已看历史记录",
                    subtitle = "当前已记录 $seenCount 位看过画师",
                    onClick = { viewModel.clearSeenHistory() },
                    tint = RadarColors.AmberFg,
                    showDivider = importedNaiCount > 0
                )
                if (importedNaiCount > 0) {
                    SettingsActionRow(
                        icon = Icons.Default.CleaningServices,
                        title = "清空已导入 NAI 黑名单",
                        subtitle = "移除已导入的 $importedNaiCount 个标签",
                        onClick = { viewModel.clearImportedNaiTags() },
                        tint = RadarColors.DangerFg,
                        showDivider = false
                    )
                }
            }
        }

        // Network & Booru
        item {
            SettingsGroupSection(title = "网络与 Booru 接口") {
                SettingsActionRow(
                    icon = Icons.Default.Dns,
                    title = "代理设置",
                    subtitle = proxyTestResult ?: "配置 HTTP / SOCKS5 代理或直连",
                    onClick = { showProxyDialog = true }
                )
                SettingsActionRow(
                    icon = Icons.Default.NetworkCheck,
                    title = if (testingProxy) "正在测试 Pixiv 连通性..." else "测试 Pixiv 连通性",
                    onClick = { if (!testingProxy) viewModel.testPixivConnection() }
                )
                SettingsActionRow(
                    icon = Icons.Default.Key,
                    title = "Gelbooru API 凭据（可选）",
                    subtitle = gelbooruTestResult ?: "补充查询 Danbooru 未收录的画师标签",
                    onClick = { showGelbooruDialog = true }
                )
                SettingsActionRow(
                    icon = Icons.Default.NetworkCheck,
                    title = if (testingGelbooru) "正在测试 Gelbooru..." else "测试 Gelbooru 连接",
                    onClick = { if (!testingGelbooru) viewModel.testGelbooruConnection() }
                )
                SettingsActionRow(
                    icon = Icons.Default.ImageSearch,
                    title = "以图寻师多引擎配置 (Kaloscope + IQDB + SauceNAO)",
                    subtitle = kaloscopeTestResult ?: "自定义 Kaloscope Space 地址与可选 Danbooru API 账号",
                    onClick = { showImageSearchDialog = true }
                )
                SettingsActionRow(
                    icon = Icons.Default.NetworkCheck,
                    title = if (testingKaloscope) "正在测试 Kaloscope..." else "测试 Kaloscope 连通性",
                    onClick = { if (!testingKaloscope) viewModel.testKaloscopeConnection() },
                    showDivider = false
                )
            }
        }

        // Muted Artists
        if (muted.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "已屏蔽画师 (${muted.size})",
                        color = RadarColors.Muted,
                        fontSize = RadarType.Caption,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                    TextButton(onClick = { viewModel.clearAllMuted() }) {
                        Text("全部解除", color = RadarColors.DangerFg, fontSize = RadarType.Caption)
                    }
                }
            }
            items(muted, key = { it.userId }) { st ->
                Surface(
                    color = RadarColors.Card,
                    shape = RoundedCornerShape(RadarRadius.Medium),
                    border = BorderStroke(1.dp, RadarColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            st.name.ifBlank { "UID: ${st.userId}" },
                            color = RadarColors.Ink,
                            fontSize = RadarType.Body,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.unmuteArtist(st.userId) }) {
                            Text("解除屏蔽", color = RadarColors.Accent, fontSize = RadarType.Caption)
                        }
                    }
                }
            }
        }
    }

    if (showMemorySheet) {
        MemoryInsightBottomSheet(
            report = memoryReport,
            localizeStyleTag = viewModel::localizeStyleTag,
            onRefresh = { viewModel.consolidateMemory() },
            onReset = { viewModel.resetMicroMemory() },
            onDismiss = { showMemorySheet = false }
        )
    }

    if (showTokenDialog) {
        var token by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTokenDialog = false },
            title = { Text("Refresh Token 登录") },
            text = {
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("粘贴 Pixiv Refresh Token") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (token.isNotBlank()) viewModel.loginWithRefreshToken(token.trim())
                    showTokenDialog = false
                }) { Text("登录") }
            },
            dismissButton = {
                TextButton(onClick = { showTokenDialog = false }) { Text("取消") }
            }
        )
    }

    if (showImportNaiDialog) {
        var raw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportNaiDialog = false },
            title = { Text("批量导入已有 NAI 画师串") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)) {
                    Text(
                        "支持直接粘贴 NovelAI 提示词（自动清洗 artist:、by、权重括号与逗号/换行分隔）。",
                        color = RadarColors.Muted,
                        fontSize = RadarType.Caption
                    )
                    OutlinedTextField(
                        value = raw,
                        onValueChange = { raw = it },
                        placeholder = { Text("例如：artist:ciloranko, 1.2::artist:ask_(askzy)::, {wlop}") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.importNaiTagBlacklist(raw)
                    showImportNaiDialog = false
                }) { Text("导入并去重") }
            },
            dismissButton = {
                TextButton(onClick = { showImportNaiDialog = false }) { Text("取消") }
            }
        )
    }

    if (showProxyDialog) {
        val saved = remember { viewModel.getSavedProxy() }
        var host by remember { mutableStateOf(saved.host) }
        var port by remember { mutableStateOf(saved.port?.toString().orEmpty()) }
        var isSocks5 by remember { mutableStateOf(saved.isSocks5) }
        AlertDialog(
            onDismissRequest = { showProxyDialog = false },
            title = { Text("代理设置") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)) {
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("主机（留空直连，如 127.0.0.1）") }, singleLine = true)
                    OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("端口（如 7890）") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)) {
                        RadarFilterChip(label = "HTTP", selected = !isSocks5, onClick = { isSocks5 = false })
                        RadarFilterChip(label = "SOCKS5", selected = isSocks5, onClick = { isSocks5 = true })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateProxy(host, port.toIntOrNull(), isSocks5)
                    showProxyDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showProxyDialog = false }) { Text("取消") }
            }
        )
    }

    if (showImageSearchDialog) {
        val savedCfg = remember { viewModel.getImageSearchConfig() }
        var kUrl by remember { mutableStateOf(savedCfg.kaloscopeBaseUrl) }
        var dLogin by remember { mutableStateOf(savedCfg.danbooruLogin) }
        var dKey by remember { mutableStateOf(savedCfg.danbooruApiKey) }
        var sauceKey by remember { mutableStateOf(savedCfg.saucenaoApiKey) }
        AlertDialog(
            onDismissRequest = { showImageSearchDialog = false },
            containerColor = RadarColors.Card,
            title = { Text("以图寻师双引擎配置", color = RadarColors.Ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "默认已内置免费公开 Kaloscope Space 与公共 IQDB，无需任何配置即可使用。如需接入自建节点或官方高速 Danbooru IQDB，可在此填写：",
                        color = RadarColors.Muted,
                        fontSize = RadarType.Caption,
                        lineHeight = 17.sp
                    )
                    OutlinedTextField(
                        value = kUrl,
                        onValueChange = { kUrl = it },
                        label = { Text("Kaloscope Gradio 地址") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dLogin,
                        onValueChange = { dLogin = it },
                        label = { Text("Danbooru 用户名（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dKey,
                        onValueChange = { dKey = it },
                        label = { Text("Danbooru API Key（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = sauceKey,
                        onValueChange = { sauceKey = it },
                        label = { Text("SauceNAO API Key（可选，留空免费查）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveImageSearchConfig(kUrl, dLogin, dKey, sauceKey)
                        showImageSearchDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RadarColors.Accent,
                        contentColor = RadarColors.OnAccent
                    )
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showImageSearchDialog = false }) {
                    Text("取消", color = RadarColors.Muted)
                }
            }
        )
    }

    if (showGelbooruDialog) {
        val (savedUid, savedKey) = remember { viewModel.getGelbooruCredentials() }
        var uid by remember { mutableStateOf(savedUid) }
        var key by remember { mutableStateOf(savedKey) }
        AlertDialog(
            onDismissRequest = { showGelbooruDialog = false },
            title = { Text("Gelbooru API 凭据") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)) {
                    OutlinedTextField(value = uid, onValueChange = { uid = it }, label = { Text("user_id") }, singleLine = true)
                    OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("api_key") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveGelbooruCredentials(uid, key)
                    showGelbooruDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showGelbooruDialog = false }) { Text("取消") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemoryInsightBottomSheet(
    report: MicroMemoryModel.MemoryConsolidationReport?,
    localizeStyleTag: (String) -> String,
    onRefresh: () -> Unit,
    onReset: () -> Unit,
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(RadarSpacing.Lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "本地小记忆模型 · 审美梳理",
                        color = RadarColors.Ink,
                        fontSize = RadarType.Title,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "纯本地双记忆网络（零大模型 / 零云端上传）",
                        color = RadarColors.Muted,
                        fontSize = RadarType.Caption
                    )
                }
                if (report != null) {
                    RadarBadge(
                        text = "${report.totalSynapses} 突触",
                        fg = RadarColors.Accent,
                        bg = RadarColors.AccentBg
                    )
                }
            }

            if (report == null || report.totalEpisodes == 0) {
                Surface(
                    color = RadarColors.Soft,
                    shape = RoundedCornerShape(RadarRadius.Medium),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "记忆模型正在冷启动：在雷达页执行「收池+复制」「跳过」「深挖」或「屏蔽」后，模型会自动提取双语画风标签、建立赫布突触，并在这里自动聚类出你的专属审美簇。",
                        color = RadarColors.Muted,
                        fontSize = RadarType.Body,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                // Overview Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                ) {
                    MemoryStatCard("交互记忆", "${report.totalEpisodes}", Modifier.weight(1f))
                    MemoryStatCard("风格节点", "${report.totalTagNodes}", Modifier.weight(1f))
                    MemoryStatCard("赫布突触", "${report.totalSynapses}", Modifier.weight(1f))
                }

                // Consolidated Taste Archetypes
                if (report.archetypes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)) {
                        Text("自动梳理的审美簇（Taste Archetypes）", color = RadarColors.Ink, fontSize = RadarType.Body, fontWeight = FontWeight.Bold)
                        report.archetypes.forEach { arch ->
                            Surface(
                                color = RadarColors.CardElevated,
                                shape = RoundedCornerShape(RadarRadius.Medium),
                                border = BorderStroke(1.dp, RadarColors.Border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(arch.title, color = RadarColors.Ink, fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold)
                                        RadarBadge(
                                            text = "强度 ${String.format("%.1f", arch.strength)}",
                                            fg = RadarColors.HumanFg,
                                            bg = RadarColors.HumanBg
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        arch.coreTags.forEach { t ->
                                            RadarBadge(
                                                text = "#${localizeStyleTag(t)}",
                                                fg = RadarColors.Accent,
                                                bg = RadarColors.AccentBg
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Short-Term Working Memory (24h Ebbinghaus)
                if (report.shortTermMood.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("近期情绪偏好（24h 短期记忆）", color = RadarColors.Ink, fontSize = RadarType.Body, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            report.shortTermMood.forEach { (tag, w) ->
                                RadarBadge(
                                    text = "${localizeStyleTag(tag)} +${String.format("%.1f", w)}",
                                    fg = RadarColors.Accent,
                                    bg = RadarColors.AccentBg
                                )
                            }
                        }
                    }
                }

                // Negative Triggers / Auto-Avoided Styles
                if (report.negativeTriggers.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("自动避坑触发词（跳过/屏蔽习得）", color = RadarColors.Ink, fontSize = RadarType.Body, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            report.negativeTriggers.forEach { (tag, w) ->
                                RadarBadge(
                                    text = "${localizeStyleTag(tag)} ${String.format("%.1f", w)}",
                                    fg = RadarColors.DangerFg,
                                    bg = RadarColors.DangerBg
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRefresh,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RadarColors.Accent,
                        contentColor = RadarColors.OnAccent
                    ),
                    shape = RoundedCornerShape(RadarRadius.Medium),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Text("立即重新梳理", fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onReset,
                    shape = RoundedCornerShape(RadarRadius.Medium),
                    modifier = Modifier.weight(0.9f)
                ) {
                    Text("重置记忆", color = RadarColors.DangerFg, fontSize = RadarType.Body)
                }
            }
        }
    }
}

@Composable
private fun MemoryStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = RadarColors.Soft,
        shape = RoundedCornerShape(RadarRadius.Medium),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, color = RadarColors.Ink, fontSize = RadarType.Title, fontWeight = FontWeight.Bold)
            Text(label, color = RadarColors.Muted, fontSize = RadarType.Badge)
        }
    }
}

@Composable
private fun HeroStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0x1EFFFFFF),
        shape = RoundedCornerShape(RadarRadius.Medium),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, color = Color.White, fontSize = RadarType.Title, fontWeight = FontWeight.Bold)
            Text(label, color = Color(0xBBFFFFFF), fontSize = RadarType.Badge)
        }
    }
}

@Composable
private fun HeroShortcutChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0x24FFFFFF),
        shape = RoundedCornerShape(RadarRadius.Medium),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(3.dp))
            Text(label, color = Color.White, fontSize = RadarType.Badge, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}
