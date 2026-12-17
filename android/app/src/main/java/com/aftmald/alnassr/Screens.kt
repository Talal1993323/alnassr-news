package com.aftmald.alnassr

import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ===================== منطق التفاصيل =====================

const val NASSR = "النصر"

fun Fixture.nassrHome() = home.nameAr == NASSR
fun Fixture.opponent(): Team = if (nassrHome()) away else home

/** نص يوضح هل المباراة على أرض النصر */
fun Fixture.groundText(): String {
    val awwal = venue.contains("Awwal", ignoreCase = true) || venue.contains("الأول")
    return when {
        nassrHome() && awwal -> "على أرض النصر (الأول بارك)"
        awwal -> "في الأول بارك (ملعب النصر)"
        nassrHome() -> "ملعب محايد / بديل"
        else -> "خارج الأرض — ضيف على ${home.nameAr}"
    }
}

/** نتيجة النصر في مباراة منتهية: ف / ت / خ */
fun Fixture.nassrResult(): Char? {
    val h = goalsHome ?: return null
    val a = goalsAway ?: return null
    val mine = if (nassrHome()) h else a
    val other = if (nassrHome()) a else h
    return when { mine > other -> 'ف'; mine < other -> 'خ'; else -> 'ت' }
}

fun relatedNews(f: Fixture, news: List<NewsItem>, now: Long): List<NewsItem> {
    val opp = f.opponent().nameAr
    if (opp.isBlank()) return emptyList()
    val variants = buildList {
        add(opp)
        if (opp.startsWith("ال")) add("لل" + opp.drop(2))
    }
    val from = minOf(f.kickoffMs, now) - 7L * 86_400_000
    val to = f.kickoffMs + 2L * 86_400_000
    return news.filter { n -> n.publishedMs in from..to && variants.any { n.title.contains(it) } }.take(3)
}

data class DetailsContext(
    val fixtures: List<Fixture>,
    val tables: List<StandingTable>,
    val news: List<NewsItem>,
)

// ===================== المباريات =====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchesScreen(
    state: UiState<MatchesData>, now: Long, ctx: DetailsContext, onRefresh: () -> Unit,
) {
    val data = state.data
    var expanded by rememberSaveable { mutableStateOf<Long?>(null) }
    PullToRefreshBox(isRefreshing = state.loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { OfflineNote(state.failed && data != null) }
            if (data == null || data.fixtures.isEmpty()) {
                item {
                    if (state.loading) EmptyState("جاري التحميل…", "")
                    else EmptyState("تعذّر تحميل المباريات", "تأكد من الاتصال واسحب للتحديث")
                }
            } else {
                val fx = data.fixtures
                val live = fx.firstOrNull { it.phase(now) == Phase.LIVE || it.phase(now) == Phase.HALFTIME }
                val next = fx.firstOrNull { it.phase(now) == Phase.UPCOMING }
                val results = fx.filter { it.phase(now) == Phase.FINISHED || it.phase(now) == Phase.PENDING }.reversed()
                val featured = live ?: next ?: results.firstOrNull()

                featured?.let { f ->
                    item(key = "hero") {
                        Entrance(0) {
                            HeroMatch(f, now, expanded == f.id, ctx) { expanded = if (expanded == f.id) null else f.id }
                        }
                    }
                }
                val upcoming = fx.filter { it.phase(now) == Phase.UPCOMING && it.id != featured?.id }
                if (upcoming.isNotEmpty()) {
                    item(key = "uh") { SectionTitle("المباريات القادمة") }
                    itemsIndexed(upcoming, key = { _, f -> "u${f.id}" }) { i, f ->
                        Entrance(i + 1) { MatchCard(f, now, expanded == f.id, ctx) { expanded = if (expanded == f.id) null else f.id } }
                    }
                }
                val past = results.filter { it.id != featured?.id }
                if (past.isNotEmpty()) {
                    item(key = "rh") { SectionTitle("النتائج") }
                    itemsIndexed(past, key = { _, f -> "r${f.id}" }) { i, f ->
                        Entrance(i + 1) { MatchCard(f, now, expanded == f.id, ctx) { expanded = if (expanded == f.id) null else f.id } }
                    }
                }
            }
            item { Footer() }
        }
    }
}

/** دخول متدرّج للعناصر */
@Composable
fun Entrance(index: Int, content: @Composable () -> Unit) {
    val st = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = st,
        enter = fadeIn(tween(420, delayMillis = (index.coerceAtMost(8)) * 45)) +
            slideInVertically(tween(480, delayMillis = (index.coerceAtMost(8)) * 45)) { it / 3 },
    ) { content() }
}

@Composable
fun HeroMatch(f: Fixture, now: Long, expanded: Boolean, ctx: DetailsContext, onToggle: () -> Unit) {
    val phase = f.phase(now)
    Column(
        Modifier.padding(horizontal = 16.dp).padding(top = 8.dp).fillMaxWidth()
            .glass(RoundedCornerShape(32.dp), strong = true)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle)
            .animateContentSize(spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow))
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip(
                when (phase) {
                    Phase.LIVE, Phase.HALFTIME -> "الآن"
                    Phase.UPCOMING -> "المباراة القادمة"
                    else -> "آخر مباراة"
                }, filled = true,
            )
            Spacer(Modifier.width(8.dp))
            Chip(f.competitionAr)
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HeroTeam(f.home, Modifier.weight(1f))
            Box(Modifier.weight(1.1f), contentAlignment = Alignment.Center) { HeroCenter(f, phase) }
            HeroTeam(f.away, Modifier.weight(1f))
        }
        Spacer(Modifier.height(18.dp))
        when (phase) {
            Phase.LIVE -> {
                LiveBadge("مباشر  ${f.approxMinute(now)}")
                Spacer(Modifier.height(8.dp))
                Text("النتيجة النهائية تظهر هنا بعد صافرة النهاية", color = Lux.Muted, fontSize = 12.sp)
            }
            Phase.HALFTIME -> LiveBadge("استراحة بين الشوطين")
            Phase.UPCOMING -> if (f.timeTbd) Chip("موعد الانطلاق لم يُعلن بعد") else CountdownBoxes(f.kickoffMs - now)
            Phase.FINISHED -> f.nassrResult()?.let { ResultChip(it, big = true) }
            Phase.PENDING -> Chip("بانتظار النتيجة النهائية")
            Phase.OFF -> Chip("مؤجلة / ملغاة", color = Lux.Live)
        }
        Spacer(Modifier.height(12.dp))
        ExpandHint(expanded)
        AnimatedVisibility(visible = expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            MatchDetails(f, now, ctx)
        }
    }
}

@Composable
private fun HeroTeam(t: Team, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            if (t.nameAr == NASSR) {
                Box(Modifier.size(84.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Lux.Gold.copy(alpha = 0.35f), Color.Transparent))))
            }
            Crest(t.nameAr, 64.dp)
        }
        Spacer(Modifier.height(8.dp))
        Text(t.nameAr, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HeroCenter(f: Fixture, phase: Phase) {
    if (phase == Phase.UPCOMING) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GoldText(if (f.timeTbd) "—" else timeText(f.kickoffMs), 24)
            Text(dayText(f.kickoffMs), color = Lux.Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    } else if (f.goalsHome != null && f.goalsAway != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RollingNumber(f.goalsHome.toLong(), digits = 1, size = 40)
            Text("  :  ", color = Lux.Muted, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            RollingNumber(f.goalsAway.toLong(), digits = 1, size = 40)
        }
    } else {
        GoldText("–  :  –", 32)
    }
}

@Composable
fun ResultChip(r: Char, big: Boolean = false) {
    val (txt, c) = when (r) {
        'ف' -> "فوز" to Lux.Win
        'خ' -> "خسارة" to Lux.Loss
        else -> "تعادل" to Lux.Draw
    }
    if (big) Chip("انتهت • $txt", color = c) else Chip(txt, color = c)
}

@Composable
private fun ExpandHint(expanded: Boolean) {
    val rot by animateFloatAsState(if (expanded) 180f else 0f, spring(stiffness = Spring.StiffnessLow), label = "r")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (expanded) "إخفاء التفاصيل" else "التفاصيل", color = Lux.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(6.dp))
        Text("⌄", color = Lux.Gold, fontSize = 16.sp, modifier = Modifier.rotate(rot))
    }
}

@Composable
fun MatchCard(f: Fixture, now: Long, expanded: Boolean, ctx: DetailsContext, onToggle: () -> Unit) {
    val phase = f.phase(now)
    val scale by animateFloatAsState(if (expanded) 1f else 0.985f, spring(stiffness = Spring.StiffnessLow), label = "s")
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .glass(RoundedCornerShape(24.dp), strong = expanded)
            .clickable(onClick = onToggle)
            .animateContentSize(spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${dayText(f.kickoffMs)} • ${f.competitionAr}", color = Lux.Muted, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (phase == Phase.FINISHED) f.nassrResult()?.let { ResultChip(it) }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Crest(f.home.nameAr, 30.dp)
                Spacer(Modifier.width(10.dp))
                Text(f.home.nameAr, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val center = when {
                phase == Phase.UPCOMING -> if (f.timeTbd) "—" else timeText(f.kickoffMs)
                f.goalsHome != null && f.goalsAway != null -> "${f.goalsHome} - ${f.goalsAway}"
                else -> "–"
            }
            Text(
                center, fontWeight = FontWeight.Black, fontSize = 16.sp, color = Lux.Gold,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(f.away.nameAr, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(10.dp))
                Crest(f.away.nameAr, 30.dp)
            }
        }
        AnimatedVisibility(visible = expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            MatchDetails(f, now, ctx)
        }
    }
}

// ===================== التفاصيل الموسّعة =====================

@Composable
fun MatchDetails(f: Fixture, now: Long, ctx: DetailsContext) {
    val phase = f.phase(now)
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        GoldDivider()
        // معلومات أساسية
        InfoRow("🏟️", "الملعب", f.venue.ifBlank { "غير محدد بعد" })
        InfoRow("📍", "الأرض", f.groundText())
        InfoRow("🗓️", "الموعد", dayText(f.kickoffMs) + if (f.timeTbd) " • الوقت لم يُعلن" else " • ${timeText(f.kickoffMs)}")
        when (phase) {
            Phase.UPCOMING -> InfoRow("⏳", "المتبقي", spanText(f.kickoffMs - now))
            Phase.FINISHED, Phase.PENDING -> InfoRow("⏱️", "لُعبت", "قبل ${spanText(now - f.kickoffMs)}")
            else -> {}
        }

        // ترتيب الفريقين في البطولة
        val table = ctx.tables.firstOrNull { it.titleAr.startsWith(f.competitionAr) }
        if (table != null) {
            val rows = listOf(f.home.nameAr, f.away.nameAr).mapNotNull { n -> table.rows.firstOrNull { it.nameAr == n } }
            if (rows.isNotEmpty()) {
                DetailTitle("الترتيب في ${table.titleAr}")
                rows.forEach { r ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (r.isNassr) Lux.Gold.copy(alpha = 0.12f) else Lux.Glass)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GoldText("#${r.rank}", 16, modifier = Modifier.width(40.dp))
                        Crest(r.nameAr, 24.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(r.nameAr, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("${r.played} مباراة", color = Lux.Muted, fontSize = 12.sp)
                        Spacer(Modifier.width(12.dp))
                        Text("${r.points} نقطة", fontWeight = FontWeight.ExtraBold, color = Lux.Gold, fontSize = 14.sp)
                    }
                }
            }
        }

        // المواجهة السابقة هذا الموسم
        val opp = f.opponent().nameAr
        val previous = ctx.fixtures.filter {
            it.id != f.id && it.opponent().nameAr == opp && it.kickoffMs < f.kickoffMs && it.goalsHome != null
        }.maxByOrNull { it.kickoffMs }
        if (previous != null) {
            DetailTitle("آخر مواجهة هذا الموسم")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Lux.Glass).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${previous.home.nameAr} ${previous.goalsHome} - ${previous.goalsAway} ${previous.away.nameAr}",
                    fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f),
                )
                previous.nassrResult()?.let { ResultChip(it) }
            }
            Text("${shortDate(previous.kickoffMs)} • ${previous.competitionAr}", color = Lux.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }

        // مستوى النصر قبل المباراة
        val form = ctx.fixtures.filter { it.kickoffMs < f.kickoffMs && it.goalsHome != null }
            .sortedByDescending { it.kickoffMs }.take(5).mapNotNull { it.nassrResult() }
        if (form.isNotEmpty()) {
            DetailTitle("مستوى النصر (آخر ${form.size} مباريات قبلها)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                form.forEach { r ->
                    val c = when (r) { 'ف' -> Lux.Win; 'خ' -> Lux.Loss; else -> Lux.Draw }
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(c.copy(alpha = 0.16f)).border(1.dp, c.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text(r.toString(), color = c, fontWeight = FontWeight.Black, fontSize = 14.sp) }
                }
            }
        }

        // أخبار مرتبطة
        val related = relatedNews(f, ctx.news, now)
        DetailTitle("أخبار مرتبطة")
        if (related.isEmpty()) {
            Text("ما فيه أخبار عن هالمواجهة حالياً", color = Lux.Muted, fontSize = 13.sp)
        } else {
            related.forEach { n ->
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(Lux.Glass)
                        .clickable { runCatching { uri.openUri(n.link) } }.padding(12.dp),
                ) {
                    Text(n.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 21.sp)
                    Text("${n.source} • ${agoText(n.publishedMs, now)}", color = Lux.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        // إضافة للتقويم
        if (phase == Phase.UPCOMING) {
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Lux.gold)
                    .clickable {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, f.kickoffMs)
                                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, f.kickoffMs + 2 * 3600_000L)
                                    .putExtra(CalendarContract.Events.TITLE, "${f.home.nameAr} × ${f.away.nameAr} — ${f.competitionAr}")
                                    .putExtra(CalendarContract.Events.EVENT_LOCATION, f.venue),
                            )
                        }
                    }.padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) { Text("أضف المباراة للتقويم", color = Lux.Night, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
        }
    }
}

@Composable
private fun GoldDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Lux.Gold.copy(alpha = 0.5f), Color.Transparent))))
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun DetailTitle(t: String) {
    Text(t, color = Lux.Gold, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
}

@Composable
private fun InfoRow(icon: String, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Lux.Glass), contentAlignment = Alignment.Center) {
            Text(icon, fontSize = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, color = Lux.Muted, fontSize = 11.sp)
            Text(value, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

// ===================== الترتيب =====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandingsScreen(state: UiState<List<StandingTable>>, onRefresh: () -> Unit) {
    val tables = state.data.orEmpty()
    val uri = LocalUriHandler.current
    var selected by rememberSaveable { mutableStateOf(0) }
    PullToRefreshBox(isRefreshing = state.loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { OfflineNote(state.failed && state.data != null) }
            if (tables.isEmpty()) {
                item {
                    if (state.loading) EmptyState("جاري التحميل…", "")
                    else EmptyState("الترتيب غير متوفر حالياً", "اسحب للتحديث")
                }
            } else {
                val idx = selected.coerceIn(0, tables.lastIndex)
                val t = tables[idx]
                item(key = "seg") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tables.forEachIndexed { i, tb ->
                            val on = i == idx
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                                    .then(if (on) Modifier.background(Lux.gold) else Modifier.glass(RoundedCornerShape(18.dp)))
                                    .clickable { selected = i }.padding(vertical = 12.dp, horizontal = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    tb.titleAr.substringBefore(" —"), color = if (on) Lux.Night else Lux.Text,
                                    fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2,
                                )
                            }
                        }
                    }
                }
                item(key = "title$idx") { SectionTitle(t.titleAr) }
                item(key = "head$idx") {
                    StandingLine("#", null, "النادي", "لعب", "+/-", "نقاط", header = true, highlight = false)
                }
                itemsIndexed(t.rows, key = { _, r -> "t$idx-${r.rank}-${r.nameAr}" }) { i, r ->
                    val st = remember(idx) { MutableTransitionState(false).apply { targetState = true } }
                    AnimatedVisibility(
                        visibleState = st,
                        enter = fadeIn(tween(350, delayMillis = i.coerceAtMost(18) * 30)) +
                            slideInHorizontally(tween(420, delayMillis = i.coerceAtMost(18) * 30)) { it / 5 },
                    ) {
                        StandingLine(
                            "${r.rank}", r.nameAr, r.nameAr, "${r.played}",
                            if (r.gd > 0) "+${r.gd}" else "${r.gd}", "${r.points}",
                            header = false, highlight = r.isNassr,
                        )
                    }
                }
                item(key = "src$idx") {
                    Text(
                        "المصدر: ${t.source}", color = Lux.Muted, fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp)
                            .clickable(enabled = t.sourceUrl.isNotBlank()) { runCatching { uri.openUri(t.sourceUrl) } },
                    )
                }
                item(key = "ko") {
                    Text(
                        "كأس الملك والسوبر بنظام خروج المغلوب، فما لها جدول ترتيب",
                        color = Lux.Muted, fontSize = 12.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
                    )
                }
            }
            item { Footer() }
        }
    }
}

@Composable
private fun StandingLine(
    rank: String, crestName: String?, name: String, played: String, gd: String, pts: String,
    header: Boolean, highlight: Boolean,
) {
    val color = if (header) Lux.Muted else Lux.Text
    val weight = if (header || highlight) FontWeight.ExtraBold else FontWeight.Medium
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(16.dp))
            .then(
                when {
                    highlight -> Modifier.background(Brush.horizontalGradient(listOf(Lux.Gold.copy(alpha = 0.32f), Lux.Gold.copy(alpha = 0.08f))))
                        .border(1.dp, Lux.Gold.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    header -> Modifier
                    else -> Modifier.background(Lux.Glass)
                },
            )
            .padding(horizontal = 14.dp, vertical = if (header) 6.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(rank, Modifier.width(30.dp), color = if (highlight) Lux.Gold else color, fontWeight = weight, fontSize = 14.sp)
        if (crestName != null) {
            Crest(crestName, 26.dp)
            Spacer(Modifier.width(10.dp))
        }
        Text(name, Modifier.weight(1f), color = color, fontWeight = weight, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(played, Modifier.width(38.dp), color = color, fontWeight = weight, fontSize = 13.sp, textAlign = TextAlign.Center)
        Text(gd, Modifier.width(42.dp), color = color, fontWeight = weight, fontSize = 13.sp, textAlign = TextAlign.Center)
        Text(pts, Modifier.width(42.dp), color = if (header) color else Lux.Gold, fontWeight = FontWeight.Black, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

// ===================== الأخبار =====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(state: UiState<List<NewsItem>>, now: Long, onRefresh: () -> Unit) {
    val uri = LocalUriHandler.current
    val list = state.data.orEmpty()
    PullToRefreshBox(isRefreshing = state.loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { OfflineNote(state.failed && state.data != null) }
            if (list.isEmpty()) {
                item {
                    if (state.loading) EmptyState("جاري التحميل…", "")
                    else EmptyState("ما فيه أخبار حالياً", "اسحب للتحديث")
                }
            } else {
                itemsIndexed(list, key = { _, n -> n.id }) { i, n ->
                    Entrance(i) {
                        if (i == 0) {
                            Column(
                                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()
                                    .glass(RoundedCornerShape(28.dp), strong = true)
                                    .clickable { runCatching { uri.openUri(n.link) } }.padding(22.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Chip("الأحدث", filled = true)
                                    Spacer(Modifier.width(8.dp))
                                    Text(agoText(n.publishedMs, now), color = Lux.Muted, fontSize = 12.sp)
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(n.title, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 30.sp)
                                Spacer(Modifier.height(14.dp))
                                Chip(n.source)
                            }
                        } else {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()
                                    .glass(RoundedCornerShape(22.dp))
                                    .clickable { runCatching { uri.openUri(n.link) } }.padding(16.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Box(Modifier.width(3.dp).height(44.dp).clip(RoundedCornerShape(2.dp)).background(Lux.gold))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(n.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 23.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Text("${n.source} • ${agoText(n.publishedMs, now)}", color = Lux.Muted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
            item { Footer() }
        }
    }
}
