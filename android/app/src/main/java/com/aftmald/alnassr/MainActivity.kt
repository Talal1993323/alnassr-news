package com.aftmald.alnassr

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            NassrTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    App()
                }
            }
        }
    }
}

private val sections = listOf("المباريات", "الترتيب", "الأخبار")

@Composable
fun App(vm: AppViewModel = viewModel()) {
    val matches by vm.matches.collectAsState()
    val news by vm.news.collectAsState()
    val standings by vm.standings.collectAsState()
    val logos by vm.logos.collectAsState()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    var splash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(1700); splash = false }

    val pager = rememberPagerState { sections.size }
    val scope = rememberCoroutineScope()
    val ctx = DetailsContext(
        fixtures = matches.data?.fixtures.orEmpty(),
        tables = standings.data.orEmpty(),
        news = news.data.orEmpty(),
    )

    CompositionLocalProvider(LocalLogos provides logos) {
        Box(Modifier.fillMaxSize().background(Lux.Night)) {
            LuxBackground()
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                TopBrand(matches.data, now)
                PillTabs(
                    position = pager.currentPage + pager.currentPageOffsetFraction,
                    onSelect = { i -> scope.launch { pager.animateScrollToPage(i, animationSpec = tween(650, easing = FastOutSlowInEasing)) } },
                )
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                ) { page ->
                    val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                    val f = abs(offset).coerceIn(0f, 1f)
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            val s = 1f - 0.1f * f
                            scaleX = s; scaleY = s
                            alpha = 1f - 0.55f * f
                            rotationY = offset * -18f
                            cameraDistance = 14f * density
                        }.navigationBarsPadding(),
                    ) {
                        when (page) {
                            0 -> MatchesScreen(matches, now, ctx, onRefresh = { vm.refreshMatches() })
                            1 -> StandingsScreen(standings, onRefresh = { vm.refreshStandings() })
                            else -> NewsScreen(news, now, onRefresh = { vm.refreshNews() })
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = splash,
                exit = fadeOut(tween(600)) + scaleOut(tween(600), targetScale = 1.15f),
            ) { Splash() }
        }
    }
}

@Composable
private fun Splash() {
    val scale = remember { Animatable(0.55f) }
    val textAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    LaunchedEffect(Unit) { delay(350); textAlpha.animateTo(1f, tween(700)) }
    Box(Modifier.fillMaxSize().background(Lux.Night), contentAlignment = Alignment.Center) {
        LuxBackground()
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Emblem(150.dp, Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value })
            Spacer(Modifier.height(26.dp))
            Column(Modifier.graphicsLayer { alpha = textAlpha.value }, horizontalAlignment = Alignment.CenterHorizontally) {
                GoldText("العالمي", 42, FontWeight.Black)
                Text("النصر • منذ 1955", color = Lux.Muted, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun TopBrand(data: MatchesData?, now: Long) {
    val live = data?.fixtures?.any { it.phase(now) == Phase.LIVE || it.phase(now) == Phase.HALFTIME } == true
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Emblem(50.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            GoldText("العالمي", 28, FontWeight.Black)
            Text("النصر • منذ 1955", color = Lux.Muted, fontSize = 12.sp)
        }
        if (live) LiveBadge("مباشر")
    }
}

/** شريط تنقل علوي بمؤشر ذهبي ينزلق مع السحب — بدل أيقونات الأسفل */
@Composable
private fun PillTabs(position: Float, onSelect: (Int) -> Unit) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).height(52.dp)
            .glass(RoundedCornerShape(26.dp), strong = true).padding(5.dp),
    ) {
        val tabW = maxWidth / sections.size
        val x by animateDpAsState(tabW * position, spring(stiffness = Spring.StiffnessMediumLow), label = "x")
        Box(
            Modifier.offset(x = x).width(tabW).fillMaxHeight()
                .clip(RoundedCornerShape(22.dp)).background(Lux.gold),
        )
        Row(Modifier.fillMaxSize()) {
            sections.forEachIndexed { i, title ->
                val sel = abs(position - i) < 0.5f
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        title, color = if (sel) Lux.Night else Lux.Text.copy(alpha = 0.8f),
                        fontWeight = if (sel) FontWeight.Black else FontWeight.Bold, fontSize = 15.sp,
                    )
                }
            }
        }
    }
}
