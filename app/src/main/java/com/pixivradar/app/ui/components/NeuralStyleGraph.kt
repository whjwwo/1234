package com.pixivradar.app.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import com.pixivradar.app.data.StylePoolArtistEntity
import com.pixivradar.app.pixiv.NaiTagFormat
import com.pixivradar.app.ui.theme.RadarColors
import com.pixivradar.app.ui.theme.RadarRadius
import com.pixivradar.app.ui.theme.RadarSpacing
import com.pixivradar.app.ui.theme.RadarType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private sealed class GraphNode {
    abstract val id: String
    abstract val label: String
    abstract val degree: Int

    data class ArtistNode(
        override val id: String,
        override val label: String,
        override val degree: Int,
        val entity: StylePoolArtistEntity,
        val styleTags: List<String>
    ) : GraphNode()

    data class ConceptHubNode(
        override val id: String,
        override val label: String,
        override val degree: Int,
        val canonicalTag: String,
        val artistIds: List<Long>
    ) : GraphNode()
}

private data class GraphEdge(
    val fromId: String,
    val toId: String,
    val weight: Float,
    val isArtistToArtist: Boolean
)

private data class LayoutResult(
    val nodes: List<GraphNode>,
    val positions: Map<String, Offset>,
    val edges: List<GraphEdge>,
    val adjacency: Map<String, Set<String>>
)

/**
 * PixivRadar v3.0 — Neural Style Graph (画风池大脑神经网络星图)
 * Inspired by Obsidian Graph View / Second Brain.
 * Pure Jetpack Compose Canvas + Fruchterman-Reingold force-directed layout.
 */
@Composable
fun NeuralStyleGraph(
    items: List<StylePoolArtistEntity>,
    naiTagFormat: NaiTagFormat,
    imageLoader: ImageLoader,
    localizeStyleTag: (String) -> String,
    onOpenArtist: (StylePoolArtistEntity) -> Unit,
    onCopySingleTag: (String) -> Unit,
    onCopyClusterPrompt: (List<String>) -> Unit,
    onLookupBooru: (StylePoolArtistEntity) -> Unit,
    onPinSeed: (StylePoolArtistEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val layout = remember(items) {
        buildForceDirectedGraph(items, localizeStyleTag)
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var selectedNodeId by remember(items) { mutableStateOf<String?>(null) }

    val isDark = RadarColors.IsDark
    val canvasBg = if (isDark) Color(0xFF0A0C12) else Color(0xFFF3EFE6)
    val gridDotColor = if (isDark) Color(0x1EFFFFFF) else Color(0x1C17171B)
    val accentColor = RadarColors.Accent
    val humanColor = RadarColors.HumanFg
    val amberColor = RadarColors.AmberFg
    val mutedColor = RadarColors.Muted
    val inkColor = RadarColors.Ink
    val cardColor = RadarColors.Card

    val labelPaint = remember(isDark) {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    val selectedNode = remember(selectedNodeId, layout) {
        layout.nodes.firstOrNull { it.id == selectedNodeId }
    }
    val focusedNeighborIds = remember(selectedNodeId, layout) {
        val id = selectedNodeId
        if (id == null) emptySet()
        else layout.adjacency[id].orEmpty() + id
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(RadarRadius.Large))
            .background(canvasBg)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(layout) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(0.55f, 2.6f)
                        panOffset += pan
                    }
                }
                .pointerInput(layout, scale, panOffset) {
                    detectTapGestures { tap ->
                        val cx = size.width / 2f + panOffset.x
                        val cy = size.height / 2f + panOffset.y
                        val baseSpan = min(size.width, size.height) * 0.42f * scale
                        var hitId: String? = null
                        var bestDist = Float.MAX_VALUE
                        for (node in layout.nodes) {
                            val normPos = layout.positions[node.id] ?: continue
                            val sx = cx + normPos.x * baseSpan
                            val sy = cy + normPos.y * baseSpan
                            val d = hypot(tap.x - sx, tap.y - sy)
                            val hitRadius = (if (node is GraphNode.ConceptHubNode) 38f else 34f) * scale.coerceIn(0.85f, 1.5f)
                            if (d <= hitRadius && d < bestDist) {
                                bestDist = d
                                hitId = node.id
                            }
                        }
                        selectedNodeId = if (hitId == selectedNodeId) null else hitId
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val cx = w / 2f + panOffset.x
            val cy = h / 2f + panOffset.y
            val baseSpan = min(w, h) * 0.42f * scale

            // Subtle dot-matrix background grid
            val step = 44f
            var gx = (panOffset.x % step + step) % step
            while (gx < w) {
                var gy = (panOffset.y % step + step) % step
                while (gy < h) {
                    drawCircle(color = gridDotColor, radius = 1.6f, center = Offset(gx, gy))
                    gy += step
                }
                gx += step
            }

            // 1. Draw Synaptic Edges
            for (edge in layout.edges) {
                val p1 = layout.positions[edge.fromId] ?: continue
                val p2 = layout.positions[edge.toId] ?: continue
                val start = Offset(cx + p1.x * baseSpan, cy + p1.y * baseSpan)
                val end = Offset(cx + p2.x * baseSpan, cy + p2.y * baseSpan)

                val isHighlighted = selectedNodeId != null &&
                    (edge.fromId == selectedNodeId || edge.toId == selectedNodeId)
                val isDimmed = selectedNodeId != null && !isHighlighted

                val baseAlpha = when {
                    isHighlighted -> 0.85f
                    isDimmed -> 0.08f
                    edge.isArtistToArtist -> 0.24f
                    else -> 0.34f
                }
                val edgeColor = when {
                    isHighlighted -> accentColor.copy(alpha = baseAlpha)
                    edge.isArtistToArtist -> humanColor.copy(alpha = baseAlpha)
                    else -> mutedColor.copy(alpha = baseAlpha)
                }
                drawLine(
                    color = edgeColor,
                    start = start,
                    end = end,
                    strokeWidth = (if (isHighlighted) 3.2f else 1.5f + edge.weight * 0.6f) * scale.coerceIn(0.75f, 1.4f),
                    cap = StrokeCap.Round
                )
            }

            // 2. Draw Nodes (Concept Hubs & Artist Nodes)
            for (node in layout.nodes) {
                val normPos = layout.positions[node.id] ?: continue
                val pos = Offset(cx + normPos.x * baseSpan, cy + normPos.y * baseSpan)
                val isSelected = node.id == selectedNodeId
                val isNeighbor = node.id in focusedNeighborIds
                val dimmed = selectedNodeId != null && !isNeighbor

                when (node) {
                    is GraphNode.ConceptHubNode -> {
                        val r = (15f + min(node.degree, 6) * 2.4f) * scale.coerceIn(0.8f, 1.5f)
                        val hubColor = accentColor.copy(alpha = if (dimmed) 0.16f else 1f)
                        // Outer halo
                        drawCircle(
                            color = accentColor.copy(alpha = if (isSelected) 0.28f else if (dimmed) 0.04f else 0.14f),
                            radius = r * 1.55f,
                            center = pos
                        )
                        drawCircle(
                            color = cardColor.copy(alpha = if (dimmed) 0.25f else 0.95f),
                            radius = r,
                            center = pos
                        )
                        drawCircle(
                            color = hubColor,
                            radius = r,
                            center = pos,
                            style = Stroke(width = if (isSelected) 3.5f else 2.2f)
                        )
                        // Center core dot
                        drawCircle(
                            color = hubColor,
                            radius = r * 0.34f,
                            center = pos
                        )
                        // Label
                        if (!dimmed || scale > 1.1f) {
                            labelPaint.color = inkColor.copy(alpha = if (dimmed) 0.22f else 0.92f).toArgb()
                            labelPaint.textSize = (24f * scale.coerceIn(0.85f, 1.25f))
                            drawContext.canvas.nativeCanvas.drawText(
                                "#${node.label}",
                                pos.x,
                                pos.y + r + 26f * scale.coerceIn(0.85f, 1.2f),
                                labelPaint
                            )
                        }
                    }

                    is GraphNode.ArtistNode -> {
                        val r = (12f + min(node.degree, 5) * 1.6f) * scale.coerceIn(0.8f, 1.5f)
                        val baseColor = when (node.entity.status) {
                            "KEEP" -> humanColor
                            "MAYBE" -> amberColor
                            else -> mutedColor
                        }
                        val nodeAlpha = if (dimmed) 0.18f else 1f
                        if (isSelected) {
                            drawCircle(
                                color = baseColor.copy(alpha = 0.26f),
                                radius = r * 1.7f,
                                center = pos
                            )
                        }
                        drawCircle(
                            color = baseColor.copy(alpha = nodeAlpha),
                            radius = r,
                            center = pos
                        )
                        drawCircle(
                            color = cardColor.copy(alpha = nodeAlpha),
                            radius = r,
                            center = pos,
                            style = Stroke(width = if (isSelected) 3f else 1.8f)
                        )

                        if (!dimmed || isSelected || scale > 1.25f) {
                            val shortName = if (node.label.length > 10) node.label.take(9) + "…" else node.label
                            labelPaint.color = inkColor.copy(alpha = if (dimmed) 0.22f else 0.88f).toArgb()
                            labelPaint.textSize = (22f * scale.coerceIn(0.85f, 1.2f))
                            drawContext.canvas.nativeCanvas.drawText(
                                shortName,
                                pos.x,
                                pos.y + r + 24f * scale.coerceIn(0.85f, 1.2f),
                                labelPaint
                            )
                        }
                    }
                }
            }
        }

        // Top-left Legend Pill
        Surface(
            color = RadarColors.Card.copy(alpha = 0.88f),
            shape = RoundedCornerShape(RadarRadius.Pill),
            border = BorderStroke(1.dp, RadarColors.Border),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
            ) {
                Text(
                    text = "● 画师  ◎ 风格中枢 · 双指缩放 / 点节点聚焦",
                    color = RadarColors.Muted,
                    fontSize = RadarType.Badge,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Top-right Reset View Button
        Surface(
            color = RadarColors.Card.copy(alpha = 0.90f),
            shape = RoundedCornerShape(RadarRadius.Medium),
            border = BorderStroke(1.dp, RadarColors.Border),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .clickable {
                    scale = 1f
                    panOffset = Offset.Zero
                    selectedNodeId = null
                }
        ) {
            Icon(
                Icons.Default.CenterFocusStrong,
                contentDescription = "重置视角",
                tint = RadarColors.Ink,
                modifier = Modifier
                    .padding(8.dp)
                    .size(18.dp)
            )
        }

        // Bottom Floating Focus Card when a Node is tapped
        selectedNode?.let { node ->
            Surface(
                color = RadarColors.Card,
                shape = RoundedCornerShape(RadarRadius.Large),
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, RadarColors.AccentBorder),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 78.dp)
            ) {
                when (node) {
                    is GraphNode.ArtistNode -> {
                        val ent = node.entity
                        val clusterTags = remember(node, layout) {
                            val neighborHubs = layout.adjacency[node.id].orEmpty().filter { it.startsWith("hub:") }
                            val relatedArtistIds = neighborHubs
                                .flatMap { layout.adjacency[it].orEmpty() }
                                .filter { it.startsWith("artist:") }
                                .toSet() + node.id
                            layout.nodes.filterIsInstance<GraphNode.ArtistNode>()
                                .filter { it.id in relatedArtistIds && it.entity.suggestedTag.isNotBlank() }
                                .map { it.entity.suggestedTag }
                        }
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtistAvatar(
                                    url = ent.avatarUrl.ifBlank { ent.sampleImageUrl },
                                    imageLoader = imageLoader,
                                    size = 40.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onOpenArtist(ent) }
                                ) {
                                    Text(
                                        text = ent.name,
                                        color = RadarColors.Ink,
                                        fontSize = RadarType.Subtitle,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val conceptSummary = node.styleTags.take(3).joinToString(" · ") { localizeStyleTag(it) }
                                    Text(
                                        text = if (conceptSummary.isNotBlank()) conceptSummary else ent.status,
                                        color = RadarColors.Muted,
                                        fontSize = RadarType.Caption,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { selectedNodeId = null }, modifier = Modifier.size(RadarSpacing.TouchTarget)) {
                                    Icon(Icons.Default.Close, contentDescription = "关闭", tint = RadarColors.Muted, modifier = Modifier.size(16.dp))
                                }
                            }

                            if (ent.suggestedTag.isNotBlank()) {
                                MonoTagCopyChip(
                                    formattedTag = naiTagFormat.format(ent.suggestedTag),
                                    onClick = { onCopySingleTag(ent.suggestedTag) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(RadarSpacing.Sm)
                            ) {
                                if (ent.suggestedTag.isBlank()) {
                                    OutlinedButton(
                                        onClick = { onLookupBooru(ent) },
                                        shape = RoundedCornerShape(RadarRadius.Medium),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(RadarSpacing.Xs))
                                        Text("查 Tag", fontSize = RadarType.Caption)
                                    }
                                } else {
                                    Button(
                                        onClick = { onCopyClusterPrompt(clusterTags) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = RadarColors.Accent,
                                            contentColor = RadarColors.OnAccent
                                        ),
                                        shape = RoundedCornerShape(RadarRadius.Medium),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1.3f)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(RadarSpacing.Xs))
                                        Text("复制星团混搭 (${clusterTags.size})", fontSize = RadarType.Caption, maxLines = 1)
                                    }
                                }

                                if (ent.userId > 0L && ent.userId < 9_000_000_000L) {
                                    OutlinedButton(
                                        onClick = { onPinSeed(ent) },
                                        shape = RoundedCornerShape(RadarRadius.Medium),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(0.95f)
                                    ) {
                                        Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(RadarSpacing.Xs))
                                        Text("2-Hop 深挖", fontSize = RadarType.Caption, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    is GraphNode.ConceptHubNode -> {
                        val connectedArtists = remember(node, layout) {
                            val idSet = node.artistIds.toSet()
                            layout.nodes.filterIsInstance<GraphNode.ArtistNode>()
                                .filter { it.entity.userId in idSet }
                        }
                        val validTags = connectedArtists.mapNotNull { it.entity.suggestedTag.takeIf { t -> t.isNotBlank() } }
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = RadarColors.AccentBg,
                                    shape = RoundedCornerShape(RadarRadius.Medium),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = RadarColors.Accent, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "风格中枢 · #${node.label}",
                                        color = RadarColors.Ink,
                                        fontSize = RadarType.Subtitle,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "连接了 ${connectedArtists.size} 位画风池画师（${validTags.size} 位已有 NAI Tag）",
                                        color = RadarColors.Muted,
                                        fontSize = RadarType.Caption
                                    )
                                }
                                IconButton(onClick = { selectedNodeId = null }, modifier = Modifier.size(RadarSpacing.TouchTarget)) {
                                    Icon(Icons.Default.Close, contentDescription = "关闭", tint = RadarColors.Muted, modifier = Modifier.size(16.dp))
                                }
                            }

                            Button(
                                onClick = { onCopyClusterPrompt(validTags) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RadarColors.Accent,
                                    contentColor = RadarColors.OnAccent
                                ),
                                shape = RoundedCornerShape(RadarRadius.Medium),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("一键复制该星团 NAI 混搭串 (${validTags.size})", fontSize = RadarType.Body, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pure-Kotlin Fruchterman-Reingold force-directed layout producing normalized coordinates in [-1, 1].
 */
private fun buildForceDirectedGraph(
    items: List<StylePoolArtistEntity>,
    localizeStyleTag: (String) -> String
): LayoutResult {
    if (items.isEmpty()) {
        return LayoutResult(emptyList(), emptyMap(), emptyList(), emptyMap())
    }

    val capped = items.take(40)
    val artistTagMap = linkedMapOf<Long, List<String>>()
    val hubArtistMap = linkedMapOf<String, MutableList<Long>>()

    for (item in capped) {
        val rawTags = item.styleTagsCsv
            .split(',')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .take(4)
        val effectiveTags = if (rawTags.isNotEmpty()) {
            rawTags
        } else {
            // Fallback hub by status so even legacy v2.0 entries form meaningful constellations
            listOf(if (item.status == "KEEP") "keep_core" else "explore_pool")
        }
        artistTagMap[item.userId] = effectiveTags
        for (t in effectiveTags) {
            hubArtistMap.getOrPut(t) { mutableListOf() }.add(item.userId)
        }
    }

    // Keep top 12 most-connected style hubs to avoid visual clutter
    val selectedHubs = hubArtistMap.entries
        .sortedByDescending { it.value.size }
        .take(12)
        .associate { it.key to it.value }

    val edges = mutableListOf<GraphEdge>()
    val adj = linkedMapOf<String, MutableSet<String>>()

    fun addEdge(a: String, b: String, weight: Float, isA2A: Boolean) {
        edges.add(GraphEdge(a, b, weight, isA2A))
        adj.getOrPut(a) { linkedSetOf() }.add(b)
        adj.getOrPut(b) { linkedSetOf() }.add(a)
    }

    for ((hubTag, artistIds) in selectedHubs) {
        val hubId = "hub:$hubTag"
        for (uid in artistIds) {
            addEdge("artist:$uid", hubId, weight = 1.0f, isA2A = false)
        }
    }

    // Direct synaptic links between artists sharing >= 2 style tags
    for (i in capped.indices) {
        val tagsA = artistTagMap[capped[i].userId].orEmpty().toSet()
        for (j in i + 1 until capped.size) {
            val tagsB = artistTagMap[capped[j].userId].orEmpty().toSet()
            val overlap = tagsA.intersect(tagsB).size
            if (overlap >= 2) {
                addEdge(
                    "artist:${capped[i].userId}",
                    "artist:${capped[j].userId}",
                    weight = (overlap * 0.7f).coerceAtMost(2.5f),
                    isA2A = true
                )
            }
        }
    }

    val nodes = mutableListOf<GraphNode>()
    for ((hubTag, artistIds) in selectedHubs) {
        val hubId = "hub:$hubTag"
        val displayLabel = when (hubTag) {
            "keep_core" -> "核心保留"
            "explore_pool" -> "待试画风"
            else -> localizeStyleTag(hubTag)
        }
        nodes.add(
            GraphNode.ConceptHubNode(
                id = hubId,
                label = displayLabel,
                degree = adj[hubId]?.size ?: 0,
                canonicalTag = hubTag,
                artistIds = artistIds
            )
        )
    }
    for (item in capped) {
        val aid = "artist:${item.userId}"
        nodes.add(
            GraphNode.ArtistNode(
                id = aid,
                label = item.name,
                degree = adj[aid]?.size ?: 0,
                entity = item,
                styleTags = artistTagMap[item.userId].orEmpty().filter { it != "keep_core" && it != "explore_pool" }
            )
        )
    }

    // Deterministic circular initialization
    val n = nodes.size
    val x = FloatArray(n)
    val y = FloatArray(n)
    val idToIdx = HashMap<String, Int>(n)
    for (i in 0 until n) {
        idToIdx[nodes[i].id] = i
        val angle = (2.0 * PI * i / max(1, n)).toFloat()
        val radius = if (nodes[i] is GraphNode.ConceptHubNode) 0.42f else 0.82f
        x[i] = cos(angle) * radius
        y[i] = sin(angle) * radius
    }

    // Fruchterman-Reingold iterations
    val area = 4.0f
    val k = sqrt(area / max(1, n).toFloat()) * 0.75f
    var temp = 0.28f
    val dx = FloatArray(n)
    val dy = FloatArray(n)

    repeat(110) {
        dx.fill(0f)
        dy.fill(0f)

        // Repulsive forces between all pairs
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                var vx = x[i] - x[j]
                var vy = y[i] - y[j]
                var dist = hypot(vx, vy)
                if (dist < 0.001f) {
                    vx = 0.01f * ((i % 3) - 1)
                    vy = 0.01f * ((j % 3) - 1)
                    dist = 0.015f
                }
                val rep = (k * k) / dist
                val fx = (vx / dist) * rep
                val fy = (vy / dist) * rep
                dx[i] += fx
                dy[i] += fy
                dx[j] -= fx
                dy[j] -= fy
            }
        }

        // Attractive forces along edges
        for (edge in edges) {
            val u = idToIdx[edge.fromId] ?: continue
            val v = idToIdx[edge.toId] ?: continue
            val vx = x[u] - x[v]
            val vy = y[u] - y[v]
            val dist = hypot(vx, vy).coerceAtLeast(0.001f)
            val att = ((dist * dist) / k) * (0.85f + edge.weight * 0.2f)
            val fx = (vx / dist) * att
            val fy = (vy / dist) * att
            dx[u] -= fx
            dy[u] -= fy
            dx[v] += fx
            dy[v] += fy
        }

        // Gentle gravity toward center to keep disconnected components on screen
        for (i in 0 until n) {
            dx[i] -= x[i] * 0.14f
            dy[i] -= y[i] * 0.14f
            val disp = hypot(dx[i], dy[i]).coerceAtLeast(0.0001f)
            val step = min(disp, temp)
            x[i] += (dx[i] / disp) * step
            y[i] += (dy[i] / disp) * step
        }
        temp *= 0.965f
    }

    // Normalize bounding box into [-0.90, 0.90]
    var maxAbs = 0.001f
    for (i in 0 until n) {
        maxAbs = max(maxAbs, max(kotlin.math.abs(x[i]), kotlin.math.abs(y[i])))
    }
    val positions = HashMap<String, Offset>(n)
    for (i in 0 until n) {
        positions[nodes[i].id] = Offset(
            (x[i] / maxAbs) * 0.88f,
            (y[i] / maxAbs) * 0.88f
        )
    }

    return LayoutResult(nodes, positions, edges, adj)
}
