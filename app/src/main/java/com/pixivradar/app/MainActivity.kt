package com.pixivradar.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import com.pixivradar.app.ui.RadarViewModel
import com.pixivradar.app.ui.screens.ArtistProfileSheet
import com.pixivradar.app.ui.screens.ExploreTab
import com.pixivradar.app.ui.screens.FollowFeedSheet
import com.pixivradar.app.ui.screens.IllustDetailSheet
import com.pixivradar.app.ui.screens.ImageArtistSearchSheet
import com.pixivradar.app.ui.screens.MyBookmarksSheet
import com.pixivradar.app.ui.screens.MyFollowingSheet
import com.pixivradar.app.ui.screens.ProfileTab
import com.pixivradar.app.ui.screens.RadarTab
import com.pixivradar.app.ui.screens.StylePoolTab
import com.pixivradar.app.ui.theme.PixivRadarTheme
import com.pixivradar.app.ui.theme.RadarColors
import com.pixivradar.app.ui.theme.RadarElevation
import com.pixivradar.app.ui.theme.RadarRadius
import com.pixivradar.app.ui.theme.RadarSpacing
import com.pixivradar.app.ui.theme.RadarType

data class NavItemSpec(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {

    private val viewModel: RadarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleOAuthIntent(intent)
        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            PixivRadarTheme(themeMode = themeMode) {
                PixivRadarRoot(
                    viewModel = viewModel,
                    onLaunchOAuth = { uri ->
                        CustomTabsIntent.Builder().build().launchUrl(this, uri)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        if (data.scheme == "pixiv" && data.host == "account") {
            val code = data.getQueryParameter("code")
            if (!code.isNullOrBlank()) {
                viewModel.handleOAuthCallback(code)
            }
        }
    }
}

@Composable
fun PixivRadarRoot(
    viewModel: RadarViewModel,
    onLaunchOAuth: (Uri) -> Unit
) {
    val activeTab by viewModel.activeTab.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val navItems = remember {
        listOf(
            NavItemSpec("雷达", Icons.Filled.Radar, Icons.Outlined.Radar),
            NavItemSpec("探索", Icons.Filled.Explore, Icons.Outlined.Explore),
            NavItemSpec("画风池", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
            NavItemSpec("我的", Icons.Filled.Person, Icons.Outlined.Person)
        )
    }

    Scaffold(
        containerColor = RadarColors.Bg,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = RadarColors.Ink,
                    contentColor = RadarColors.Card,
                    shape = RoundedCornerShape(RadarRadius.Medium)
                )
            }
        },
        bottomBar = {
            FloatingGalleryBottomBar(
                items = navItems,
                selectedIndex = activeTab,
                onSelect = { viewModel.selectTab(it) }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(280)) + slideInHorizontally(tween(280)) { it / 12 * dir })
                        .togetherWith(fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { -it / 12 * dir })
                },
                label = "tabTransition"
            ) { tab ->
                when (tab) {
                    0 -> RadarTab(viewModel = viewModel, onLaunchOAuth = onLaunchOAuth)
                    1 -> ExploreTab(viewModel = viewModel, onLaunchOAuth = onLaunchOAuth)
                    2 -> StylePoolTab(viewModel = viewModel)
                    else -> ProfileTab(viewModel = viewModel, onLaunchOAuth = onLaunchOAuth)
                }
            }
        }
    }

    val artistSheet by viewModel.artistSheet.collectAsState()
    artistSheet?.let { st ->
        ArtistProfileSheet(state = st, viewModel = viewModel, onDismiss = { viewModel.closeArtistProfile() })
    }

    val illustSheet by viewModel.illustSheet.collectAsState()
    illustSheet?.let { st ->
        IllustDetailSheet(state = st, viewModel = viewModel, onDismiss = { viewModel.closeIllustDetail() })
    }

    val followFeed by viewModel.followFeedSheet.collectAsState()
    followFeed?.let { st ->
        FollowFeedSheet(state = st, viewModel = viewModel, onDismiss = { viewModel.closeFollowFeed() })
    }

    val myBookmarks by viewModel.myBookmarksSheet.collectAsState()
    myBookmarks?.let { st ->
        MyBookmarksSheet(state = st, viewModel = viewModel, onDismiss = { viewModel.closeMyBookmarks() })
    }

    val myFollowing by viewModel.myFollowingSheet.collectAsState()
    myFollowing?.let { st ->
        MyFollowingSheet(state = st, viewModel = viewModel, onDismiss = { viewModel.closeMyFollowing() })
    }

    val imageSearch by viewModel.imageSearchSheet.collectAsState()
    imageSearch?.let { st ->
        ImageArtistSearchSheet(state = st, viewModel = viewModel, onDismiss = { viewModel.closeImageArtistSearch() })
    }
}

@Composable
private fun FloatingGalleryBottomBar(
    items: List<NavItemSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = RadarSpacing.Md, vertical = RadarSpacing.Sm),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = RadarColors.NavBg,
            shape = RoundedCornerShape(RadarRadius.Large),
            shadowElevation = RadarElevation.Raised,
            border = BorderStroke(1.dp, RadarColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val itemWidth = (maxWidth - RadarSpacing.Md) / items.size
                val indicatorOffset by animateDpAsState(
                    targetValue = RadarSpacing.Sm + itemWidth * selectedIndex,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "navIndicator"
                )
                Surface(
                    color = RadarColors.AccentBg,
                    shape = RoundedCornerShape(RadarRadius.Medium),
                    modifier = Modifier
                        .offset(x = indicatorOffset, y = RadarSpacing.Xs)
                        .size(width = itemWidth, height = RadarSpacing.TouchTarget)
                ) {}
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val pillBg by animateColorAsState(
                        targetValue = RadarColors.NavBg.copy(alpha = 0f),
                        animationSpec = tween(200),
                        label = "navPillBg"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) RadarColors.Accent else RadarColors.Muted,
                        animationSpec = tween(200),
                        label = "navContentColor"
                    )
                    Surface(
                        color = pillBg,
                        shape = RoundedCornerShape(RadarRadius.Medium),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = RadarSpacing.TouchTarget)
                            .clip(RoundedCornerShape(RadarRadius.Medium))
                            .semantics { role = Role.Tab; this.selected = selected; contentDescription = item.label }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(index) }
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = RadarSpacing.Sm),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = contentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                color = contentColor,
                                fontSize = RadarType.Badge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            }
        }
    }
}
