package com.aftmald.alnassr

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ===================== الهوية =====================

object Lux {
    val Night = Color(0xFF040A1C)
    val Navy = Color(0xFF0A1A44)
    val NavyMid = Color(0xFF142C70)
    val Royal = Color(0xFF1D3FA0)
    val Gold = Color(0xFFE9C46A)
    val GoldLight = Color(0xFFFFE9AE)
    val GoldDeep = Color(0xFFB0812A)
    val Yellow = Color(0xFFFFD200)
    val Text = Color(0xFFF5F1E6)
    val Muted = Color(0xFF8F9AC0)
    val Live = Color(0xFFFF4B5C)
    val Win = Color(0xFF34D399)
    val Draw = Color(0xFFA7B0CF)
    val Loss = Color(0xFFFF6B6B)
    val Glass = Color(0x12FFFFFF)
    val GlassStrong = Color(0x1FFFFFFF)

    val gold: Brush get() = Brush.linearGradient(listOf(GoldDeep, GoldLight, Gold, GoldDeep))
    val goldH: Brush get() = Brush.horizontalGradient(listOf(GoldDeep, GoldLight, Gold))
    val border: Brush get() = Brush.linearGradient(listOf(Gold.copy(alpha = 0.55f), Color.Transparent, Gold.copy(alpha = 0.25f)))
}

val Tajawal = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.Bold),
    Font(R.font.tajawal_extrabold, FontWeight.ExtraBold),
    Font(R.font.tajawal_black, FontWeight.Black),
)

val LocalLogos = compositionLocalOf<Map<String, String>> { emptyMap() }

@Composable
fun NassrTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Lux.Gold, secondary = Lux.Yellow, background = Lux.Night,
            surface = Lux.Navy, onPrimary = Lux.Night, onSurface = Lux.Text, onBackground = Lux.Text,
        ),
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides TextStyle(fontFamily = Tajawal, color = Lux.Text),
            content = content,
        )
    }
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

fun spanText(ms: Long): String {
    val totalMin = (ms / 60000).coerceAtLeast(0)
    val d = totalMin / 1440
    val h = (totalMin % 1440) / 60
    val m = totalMin % 60
    return when {
        d > 0 -> "$d يوم" + if (h > 0) " و $h ساعة" else ""
        h > 0 -> "$h ساعة" + if (m > 0) " و $m دقيقة" else ""
        else -> "$m دقيقة"
    }
}

private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t

// ===================== الشعار الأصلي (مو شعار النادي) =====================

/** شعار أصلي: معيّن ذهبي وبداخله حرف «ن» بخط هندسي، مع لمعة متحركة */
@Composable
fun Emblem(size: Dp, modifier: Modifier = Modifier, shimmer: Boolean = true) {
    val t by rememberInfiniteTransition(label = "sh").animateFloat(
        initialValue = -1f, targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "shx",
    )
    Canvas(
        modifier
            .size(size)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        val w = this.size.width
        val goldBrush = Brush.linearGradient(
            listOf(Lux.GoldDeep, Lux.GoldLight, Lux.Gold, Lux.GoldDeep),
            start = Offset.Zero, end = Offset(w, w),
        )
        // الخلفية: معيّن كحلي
        val diamond = Path().apply {
            moveTo(w * 0.5f, w * 0.03f); lineTo(w * 0.97f, w * 0.5f)
            lineTo(w * 0.5f, w * 0.97f); lineTo(w * 0.03f, w * 0.5f); close()
        }
        drawPath(diamond, Brush.radialGradient(listOf(Lux.Royal, Lux.Navy, Lux.Night), center = Offset(w * 0.5f, w * 0.4f), radius = w * 0.7f))
        drawPath(diamond, goldBrush, style = Stroke(width = w * 0.035f))
        // إطار داخلي رفيع
        val inner = Path().apply {
            moveTo(w * 0.5f, w * 0.12f); lineTo(w * 0.88f, w * 0.5f)
            lineTo(w * 0.5f, w * 0.88f); lineTo(w * 0.12f, w * 0.5f); close()
        }
        drawPath(inner, Lux.Gold.copy(alpha = 0.35f), style = Stroke(width = w * 0.01f))
        // حرف ن
        val nun = Path().apply {
            moveTo(w * 0.33f, w * 0.47f)
            cubicTo(w * 0.33f, w * 0.72f, w * 0.67f, w * 0.72f, w * 0.67f, w * 0.47f)
        }
        drawPath(nun, goldBrush, style = Stroke(width = w * 0.075f, cap = StrokeCap.Round))
        drawCircle(goldBrush, radius = w * 0.048f, center = Offset(w * 0.5f, w * 0.355f))
        // اللمعة
        if (shimmer) {
            val x = w * t
            drawRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                    start = Offset(x - w * 0.25f, 0f), end = Offset(x + w * 0.25f, w),
                ),
                size = Size(w, w), blendMode = BlendMode.SrcAtop,
            )
        }
    }
}

// ===================== خلفية حية =====================

@Composable
fun LuxBackground(modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "bg")
    val a by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val b by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(19000, easing = LinearEasing), RepeatMode.Reverse), label = "b")
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Lux.Navy, Lux.Night, Color(0xFF02050F))))
        val w = size.width
        val h = size.height
        drawCircle(
            Brush.radialGradient(listOf(Lux.Royal.copy(alpha = 0.45f), Color.Transparent), center = Offset(lerpF(0.1f, 0.9f, a) * w, h * 0.18f), radius = w * 0.75f),
            radius = w * 0.75f, center = Offset(lerpF(0.1f, 0.9f, a) * w, h * 0.18f),
        )
        drawCircle(
            Brush.radialGradient(listOf(Lux.Gold.copy(alpha = 0.14f), Color.Transparent), center = Offset(lerpF(0.85f, 0.15f, b) * w, h * 0.72f), radius = w * 0.65f),
            radius = w * 0.65f, center = Offset(lerpF(0.85f, 0.15f, b) * w, h * 0.72f),
        )
        // نقش نجدي (مثلثات) خفيف أعلى الشاشة
        val step = w / 18f
        val y0 = h * 0.235f
        for (i in 0..18) {
            val p = Path().apply {
                moveTo(i * step, y0); lineTo(i * step + step / 2, y0 - step * 0.6f); lineTo(i * step + step, y0); close()
            }
            drawPath(p, Lux.Gold.copy(alpha = 0.06f))
        }
    }
}

// ===================== مكونات =====================

fun Modifier.glass(shape: Shape = RoundedCornerShape(26.dp), strong: Boolean = false): Modifier =
    this.clip(shape)
        .background(Brush.verticalGradient(listOf(if (strong) Lux.GlassStrong else Lux.Glass, Color(0x08FFFFFF))), shape)
        .border(1.dp, Lux.border, shape)

@Composable
fun GoldText(text: String, size: Int, weight: FontWeight = FontWeight.ExtraBold, modifier: Modifier = Modifier) {
    Text(
        text, modifier = modifier,
        style = TextStyle(brush = Lux.goldH, fontFamily = Tajawal, fontSize = size.sp, fontWeight = weight),
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).background(Lux.gold))
        Spacer(Modifier.width(10.dp))
        Text(text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Lux.Text)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(Lux.Gold.copy(alpha = 0.4f), Color.Transparent))))
    }
}

@Composable
fun Crest(nameAr: String, size: Dp, modifier: Modifier = Modifier) {
    val url = LocalLogos.current[nameAr]
    if (url != null) {
        AsyncImage(model = url, contentDescription = nameAr, modifier = modifier.size(size))
    } else {
        Box(
            modifier.size(size).clip(CircleShape)
                .background(Brush.linearGradient(listOf(Lux.NavyMid, Lux.Navy)))
                .border(1.dp, Lux.Gold.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(nameAr.removePrefix("ال").take(1), color = Lux.Gold, fontWeight = FontWeight.Black, fontSize = (size.value * 0.42f).sp)
        }
    }
}

@Composable
fun Chip(text: String, color: Color = Lux.Gold, filled: Boolean = false) {
    Text(
        text, color = if (filled) Lux.Night else color, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .then(if (filled) Modifier.background(color) else Modifier.background(color.copy(alpha = 0.12f)).border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50)))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    )
}

@Composable
fun LiveBadge(text: String) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        1f, 0.2f, infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse), label = "p",
    )
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Lux.Live.copy(alpha = 0.14f))
            .border(1.dp, Lux.Live.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).alpha(pulse).clip(CircleShape).background(Lux.Live))
        Spacer(Modifier.width(8.dp))
        Text(text, color = Lux.Live, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
    }
}

/** أرقام تتدحرج مثل لوحات الملاعب */
@Composable
fun RollingNumber(value: Long, digits: Int = 2, size: Int = 24) {
    val s = value.toString().padStart(digits, '0')
    Row {
        s.forEach { ch ->
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    (slideInVertically(tween(380)) { -it } + fadeIn(tween(380))) togetherWith
                        (slideOutVertically(tween(380)) { it } + fadeOut(tween(380)))
                },
                label = "d",
            ) { c ->
                Text(c.toString(), style = TextStyle(brush = Lux.gold, fontFamily = Tajawal, fontSize = size.sp, fontWeight = FontWeight.Black))
            }
        }
    }
}

@Composable
fun CountdownBoxes(leftMs: Long) {
    val s = (leftMs / 1000).coerceAtLeast(0)
    val d = s / 86400
    val h = (s % 86400) / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (d > 0) CountCell(d, "يوم")
        CountCell(h, "ساعة")
        CountCell(m, "دقيقة")
        if (d == 0L) CountCell(sec, "ثانية")
    }
}

@Composable
private fun CountCell(v: Long, label: String) {
    Column(
        Modifier.glass(RoundedCornerShape(16.dp), strong = true).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RollingNumber(v, size = 24)
        Text(label, color = Lux.Muted, fontSize = 11.sp)
    }
}

@Composable
fun EmptyState(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Emblem(56.dp, shimmer = true)
        Spacer(Modifier.height(14.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, textAlign = TextAlign.Center)
        if (body.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(body, color = Lux.Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun OfflineNote(show: Boolean) {
    if (show) {
        Text(
            "ما فيه اتصال — هذي آخر بيانات محفوظة", color = Lux.Muted, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun Footer() {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Emblem(22.dp, shimmer = false, modifier = Modifier.alpha(0.6f))
        Spacer(Modifier.height(8.dp))
        Text("تطوير AFTMALD 🤎", color = Lux.Muted, fontSize = 12.sp)
        Text("تطبيق جماهيري غير رسمي", color = Lux.Muted.copy(alpha = 0.6f), fontSize = 10.sp)
    }
}

@Composable
fun FullScreenCenter(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
