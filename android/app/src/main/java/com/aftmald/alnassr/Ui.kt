package com.aftmald.alnassr

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ===================== الألوان والثيم =====================

object NassrColors {
    val Yellow = Color(0xFFFFD200)
    val Navy = Color(0xFF0B2A6F)
    val NavyLight = Color(0xFF1C4BB5)
    val Bg = Color(0xFFF4F6FB)
    val Surface = Color.White
    val Text = Color(0xFF14182B)
    val Muted = Color(0xFF7A8199)
    val Live = Color(0xFFE53935)
    val Win = Color(0xFF2E7D32)
    val HighlightRow = Color(0xFFFFF6CC)
}

@Composable
fun NassrTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = NassrColors.Navy,
            secondary = NassrColors.Yellow,
            background = NassrColors.Bg,
            surface = NassrColors.Surface,
        ),
        content = content,
    )
}

// ===================== الوقت =====================

private val RIYADH: ZoneId = ZoneId.of("Asia/Riyadh")
private val AR: Locale = Locale.forLanguageTag("ar")
private val dayFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", AR).withZone(RIYADH)
private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", AR).withZone(RIYADH)
private val shortFmt = DateTimeFormatter.ofPattern("d MMMM", AR).withZone(RIYADH)

fun dayText(ms: Long): String = dayFmt.format(Instant.ofEpochMilli(ms))
fun timeText(ms: Long): String = timeFmt.format(Instant.ofEpochMilli(ms))
fun shortDate(ms: Long): String = shortFmt.format(Instant.ofEpochMilli(ms))

fun agoText(ms: Long, now: Long): String {
    val m = ((now - ms) / 60000).coerceAtLeast(0)
    return when {
        m < 1 -> "الآن"
        m < 60 -> "قبل $m دقيقة"
        m < 120 -> "قبل ساعة"
        m < 60 * 24 -> "قبل ${m / 60} ساعات"
        m < 60 * 48 -> "أمس"
        else -> shortDate(ms)
    }
}

// ===================== مكونات مشتركة =====================

@Composable
fun Header(title: String, subtitle: String, dark: Boolean = true) {
    val bg = if (dark) Brush.verticalGradient(listOf(NassrColors.Navy, NassrColors.NavyLight))
    else Brush.verticalGradient(listOf(NassrColors.Yellow, Color(0xFFFFC400)))
    val fg = if (dark) Color.White else NassrColors.Navy
    Column(
        Modifier
            .fillMaxWidth()
            .background(bg, RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Text(title, color = if (dark) NassrColors.Yellow else NassrColors.Navy, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, color = fg.copy(alpha = 0.85f), fontSize = 14.sp)
    }
}

@Composable
fun CardBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .shadow(3.dp, RoundedCornerShape(20.dp), clip = false)
            .clip(RoundedCornerShape(20.dp))
            .background(NassrColors.Surface),
    ) { content() }
}

@Composable
fun TeamLogo(url: String, size: Int, name: String = "") {
    if (url.isBlank()) {
        val mine = name == "النصر"
        Box(
            Modifier.size(size.dp).clip(CircleShape).background(if (mine) NassrColors.Yellow else NassrColors.Navy),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                name.removePrefix("ال").take(1),
                color = if (mine) NassrColors.Navy else NassrColors.Yellow,
                fontWeight = FontWeight.ExtraBold, fontSize = (size * 0.42f).sp,
            )
        }
    } else {
        AsyncImage(model = url, contentDescription = null, modifier = Modifier.size(size.dp))
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text, color = NassrColors.Navy, fontWeight = FontWeight.Bold, fontSize = 17.sp,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp),
    )
}

@Composable
fun EmptyState(title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, fontWeight = FontWeight.Bold, color = NassrColors.Text, fontSize = 17.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, color = NassrColors.Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun OfflineNote(show: Boolean) {
    if (show) {
        Text(
            "ما فيه اتصال — هذي آخر بيانات محفوظة",
            color = NassrColors.Muted, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun Footer() {
    Text(
        "تطوير AFTMALD 🤎", color = NassrColors.Muted, fontSize = 12.sp,
        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp), textAlign = TextAlign.Center,
    )
}

@Composable
fun LiveBadge(text: String) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1f, targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
        label = "alpha",
    )
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(NassrColors.Live.copy(alpha = 0.1f))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).alpha(pulse).clip(CircleShape).background(NassrColors.Live))
        Spacer(Modifier.width(6.dp))
        Text(text, color = NassrColors.Live, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
fun Pill(text: String, bg: Color = NassrColors.Bg, fg: Color = NassrColors.Navy) {
    Text(
        text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 12.dp, vertical = 5.dp),
    )
}

// ===================== المباريات =====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchesScreen(state: UiState<MatchesData>, now: Long, onRefresh: () -> Unit) {
    val data = state.data
    PullToRefreshBox(isRefreshing = state.loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
            item { Header("النصر", data?.leagueAr ?: "دوري روشن السعودي") }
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

                featured?.let { item { HeroMatch(it, now, data.team?.id) } }

                val upcoming = fx.filter { it.phase(now) == Phase.UPCOMING && it.id != featured?.id }
                if (upcoming.isNotEmpty()) {
                    item { SectionTitle("المباريات القادمة") }
                    items(upcoming, key = { "u${it.id}" }) { MatchRow(it, now) }
                }
                val past = results.filter { it.id != featured?.id }
                if (past.isNotEmpty()) {
                    item { SectionTitle("النتائج") }
                    items(past, key = { "r${it.id}" }) { MatchRow(it, now) }
                }
            }
            item { Footer() }
        }
    }
}

@Composable
fun HeroMatch(f: Fixture, now: Long, myTeamId: Int?) {
    val phase = f.phase(now)
    val uri = LocalUriHandler.current
    CardBox(
        Modifier.padding(horizontal = 16.dp).padding(top = 16.dp)
            .clickable(enabled = f.link.isNotBlank()) { runCatching { uri.openUri(f.link) } },
    ) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                listOf(f.competitionAr, f.roundAr).filter { it.isNotBlank() }.joinToString(" • "),
                color = NassrColors.Muted, fontSize = 13.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HeroTeam(f.home, Modifier.weight(1f))
                Box(Modifier.weight(1.1f), contentAlignment = Alignment.Center) { HeroCenter(f, phase, now) }
                HeroTeam(f.away, Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
            when (phase) {
                Phase.LIVE -> {
                    LiveBadge("مباشر  ${f.approxMinute(now)}")
                    Spacer(Modifier.height(8.dp))
                    Text("النتيجة النهائية تظهر هنا بعد صافرة النهاية", color = NassrColors.Muted, fontSize = 12.sp)
                }
                Phase.HALFTIME -> {
                    LiveBadge("استراحة بين الشوطين")
                }
                Phase.UPCOMING -> if (f.timeTbd) Pill("موعد الانطلاق لم يُعلن بعد") else Countdown(f.kickoffMs - now)
                Phase.FINISHED -> {
                    val r = resultFor(f, myTeamId)
                    Pill("انتهت${if (r.isNotEmpty()) " • $r" else ""}")
                }
                Phase.PENDING -> Pill("بانتظار النتيجة النهائية")
                Phase.OFF -> Pill(statusText(f.status), fg = NassrColors.Live)
            }
            if (f.venue.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text("🏟️ ${f.venue}", color = NassrColors.Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun HeroTeam(t: Team, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TeamLogo(t.logo, 60, t.nameAr)
        Spacer(Modifier.height(8.dp))
        Text(
            t.nameAr, fontWeight = FontWeight.Bold, color = NassrColors.Text, fontSize = 15.sp,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HeroCenter(f: Fixture, phase: Phase, now: Long) {
    val hasScore = f.goalsHome != null && f.goalsAway != null
    when {
        phase == Phase.UPCOMING -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (f.timeTbd) "—" else timeText(f.kickoffMs),
                fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = NassrColors.Navy,
            )
            Text(dayText(f.kickoffMs), color = NassrColors.Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
        hasScore -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${f.goalsHome}  -  ${f.goalsAway}", fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, color = NassrColors.Navy)
            if (phase == Phase.FINISHED && f.htHome != null && f.htAway != null) {
                Text("الشوط الأول ${f.htHome} - ${f.htAway}", color = NassrColors.Muted, fontSize = 12.sp)
            }
        }
        else -> Text("–  :  –", fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, color = NassrColors.Navy)
    }
}

@Composable
private fun Countdown(leftMs: Long) {
    val s = (leftMs / 1000).coerceAtLeast(0)
    val d = s / 86400
    val h = (s % 86400) / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (d > 0) CountBox(d, "يوم")
        CountBox(h, "ساعة")
        CountBox(m, "دقيقة")
        if (d == 0L) CountBox(sec, "ثانية")
    }
}

@Composable
private fun CountBox(v: Long, label: String) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).background(NassrColors.Navy).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("%02d".format(Locale.ENGLISH, v), color = NassrColors.Yellow, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        Text(label, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
    }
}

@Composable
fun MatchRow(f: Fixture, now: Long) {
    val phase = f.phase(now)
    val uri = LocalUriHandler.current
    CardBox(
        Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable(enabled = f.link.isNotBlank()) { runCatching { uri.openUri(f.link) } },
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                "${dayText(f.kickoffMs)} • ${f.competitionAr}",
                color = NassrColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    TeamLogo(f.home.logo, 26, f.home.nameAr)
                    Spacer(Modifier.width(8.dp))
                    Text(f.home.nameAr, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val center = when {
                    phase == Phase.UPCOMING -> if (f.timeTbd) "—" else timeText(f.kickoffMs)
                    f.goalsHome != null && f.goalsAway != null -> "${f.goalsHome} - ${f.goalsAway}"
                    phase == Phase.OFF -> statusText(f.status)
                    else -> "–"
                }
                Text(
                    center, fontWeight = FontWeight.ExtraBold, color = NassrColors.Navy, fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Text(f.away.nameAr, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(8.dp))
                    TeamLogo(f.away.logo, 26, f.away.nameAr)
                }
            }
        }
    }
}

private fun resultFor(f: Fixture, myTeamId: Int?): String {
    val h = f.goalsHome ?: return ""
    val a = f.goalsAway ?: return ""
    if (myTeamId == null) return ""
    val mine = if (f.home.id == myTeamId) h else if (f.away.id == myTeamId) a else return ""
    val other = if (f.home.id == myTeamId) a else h
    return when {
        mine > other -> "فوز 💛"
        mine < other -> "خسارة"
        else -> "تعادل"
    }
}

private fun statusText(s: String) = when (s) {
    "PST" -> "مؤجلة"
    "CANC" -> "ملغاة"
    "ABD" -> "متوقفة"
    "AWD", "WO" -> "قرار إداري"
    else -> s
}

// ===================== الأخبار =====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(state: UiState<List<NewsItem>>, now: Long, onRefresh: () -> Unit) {
    val uri = LocalUriHandler.current
    val list = state.data.orEmpty()
    PullToRefreshBox(isRefreshing = state.loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
            item { Header("أخبار النصر", "آخر الأخبار من المواقع الرياضية", dark = false) }
            item { OfflineNote(state.failed && state.data != null) }
            if (list.isEmpty()) {
                item {
                    if (state.loading) EmptyState("جاري التحميل…", "")
                    else EmptyState("ما فيه أخبار حالياً", "اسحب للتحديث")
                }
            } else {
                item { Spacer(Modifier.height(8.dp)) }
                items(list, key = { it.id }) { n ->
                    CardBox(
                        Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                            .clickable { runCatching { uri.openUri(n.link) } },
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(n.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = NassrColors.Text, lineHeight = 24.sp)
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Pill(n.source, bg = NassrColors.HighlightRow)
                                Spacer(Modifier.weight(1f))
                                Text(agoText(n.publishedMs, now), color = NassrColors.Muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            item { Footer() }
        }
    }
}

// ===================== الترتيب =====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandingsScreen(state: UiState<List<StandingTable>>, onRefresh: () -> Unit) {
    val tables = state.data.orEmpty()
    val uri = LocalUriHandler.current
    PullToRefreshBox(isRefreshing = state.loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
            item { Header("الترتيب", "البطولات اللي يشارك فيها النصر") }
            item { OfflineNote(state.failed && state.data != null) }
            if (tables.isEmpty()) {
                item {
                    if (state.loading) EmptyState("جاري التحميل…", "")
                    else EmptyState("الترتيب غير متوفر حالياً", "اسحب للتحديث")
                }
            } else {
                tables.forEach { t ->
                    item(key = t.titleAr) { Column {
                        SectionTitle(t.titleAr)
                        CardBox(Modifier.padding(horizontal = 16.dp)) {
                            Column(Modifier.padding(vertical = 8.dp)) {
                                StandingLine("#", null, "النادي", "لعب", "+/-", "نقاط", header = true, highlight = false)
                                t.rows.forEach { r ->
                                    StandingLine(
                                        "${r.rank}", "", r.nameAr, "${r.played}",
                                        if (r.gd > 0) "+${r.gd}" else "${r.gd}", "${r.points}",
                                        header = false, highlight = r.isNassr,
                                    )
                                }
                            }
                        }
                        if (t.source.isNotBlank()) {
                            Text(
                                "المصدر: ${t.source}", color = NassrColors.Muted, fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                                    .clickable(enabled = t.sourceUrl.isNotBlank()) { runCatching { uri.openUri(t.sourceUrl) } },
                            )
                        }
                    } }
                }
                item {
                    Text(
                        "كأس الملك والسوبر بنظام خروج المغلوب، فما لها جدول ترتيب",
                        color = NassrColors.Muted, fontSize = 12.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                    )
                }
            }
            item { Footer() }
        }
    }
}

@Composable
private fun StandingLine(
    rank: String, logo: String?, name: String, played: String, gd: String, pts: String,
    header: Boolean, highlight: Boolean,
) {
    val color = if (header) NassrColors.Muted else NassrColors.Text
    val weight = if (header || highlight) FontWeight.Bold else FontWeight.Normal
    Row(
        Modifier.fillMaxWidth()
            .background(if (highlight) NassrColors.HighlightRow else Color.Transparent)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(rank, Modifier.width(28.dp), color = color, fontWeight = weight, fontSize = 13.sp)
        if (logo != null) {
            TeamLogo(logo, 22, name)
            Spacer(Modifier.width(8.dp))
        }
        Text(name, Modifier.weight(1f), color = color, fontWeight = weight, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(played, Modifier.width(36.dp), color = color, fontWeight = weight, fontSize = 13.sp, textAlign = TextAlign.Center)
        Text(gd, Modifier.width(40.dp), color = color, fontWeight = weight, fontSize = 13.sp, textAlign = TextAlign.Center)
        Text(pts, Modifier.width(40.dp), color = if (header) color else NassrColors.Navy, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}
