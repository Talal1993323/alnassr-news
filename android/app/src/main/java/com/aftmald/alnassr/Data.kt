package com.aftmald.alnassr

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

// ===================== المصادر =====================

object Urls {
    private const val BASE = "https://raw.githubusercontent.com/Talal1993323/alnassr-news/main/data/"
    const val NEWS = BASE + "news.json"
    const val STANDINGS = BASE + "standings.json"
    const val LOGOS = BASE + "logos.json"

    // تقويم FotMob الرسمي لمباريات النصر (مخصص لبرامج التقويم) — يُقرأ من جوال المستخدم مباشرة
    const val MATCHES_ICS = "https://pub.fotmob.com/prod/pub/api/v2/calendar/team/101918.ics"
}

// ===================== النماذج =====================

data class Team(val id: Int, val name: String, val nameAr: String, val logo: String)

data class Fixture(
    val id: Long,
    val ts: Long,                 // ثواني UTC
    val status: String,
    val competitionAr: String,
    val roundAr: String,
    val venue: String,
    val home: Team,
    val away: Team,
    val goalsHome: Int?,
    val goalsAway: Int?,
    val htHome: Int?,
    val htAway: Int?,
    val timeTbd: Boolean = false,   // الوقت لم يُعلن بعد
    val link: String = "",
) {
    val kickoffMs get() = ts * 1000
}

data class StandingRow(
    val rank: Int, val team: Team, val played: Int, val win: Int, val draw: Int,
    val lose: Int, val gd: Int, val points: Int,
)

data class MatchesData(
    val team: Team?,
    val leagueAr: String,
    val fixtures: List<Fixture>,
    val standings: List<StandingRow>,
    val updatedAtMs: Long,
)

data class TableRow(
    val rank: Int, val nameAr: String, val isNassr: Boolean, val played: Int,
    val win: Int, val draw: Int, val lose: Int, val gd: Int, val points: Int,
)

data class StandingTable(val titleAr: String, val source: String, val sourceUrl: String, val rows: List<TableRow>)

data class NewsItem(val id: String, val title: String, val source: String, val link: String, val publishedMs: Long)

data class UiState<T>(val data: T? = null, val loading: Boolean = false, val failed: Boolean = false)

// ===================== حالة المباراة =====================

enum class Phase { UPCOMING, LIVE, HALFTIME, FINISHED, PENDING, OFF }

private val LIVE = setOf("1H", "2H", "ET", "BT", "P", "LIVE", "INT", "SUSP")
private val DONE = setOf("FT", "AET", "PEN")
private val DEAD = setOf("PST", "CANC", "ABD", "AWD", "WO")
const val LIVE_WINDOW_MS = 150 * 60 * 1000L

fun Fixture.phase(now: Long): Phase = when {
    status in DONE -> Phase.FINISHED
    status in DEAD -> Phase.OFF
    status == "HT" -> Phase.HALFTIME
    status in LIVE -> Phase.LIVE
    now < kickoffMs -> Phase.UPCOMING
    now < kickoffMs + LIVE_WINDOW_MS -> Phase.LIVE   // بدأ وقتها والبيانات ما وصلت بعد
    else -> Phase.PENDING                            // بانتظار النتيجة
}

/** دقيقة تقريبية محسوبة من وقت البداية (بدون أي طلب للـ API) */
fun Fixture.approxMinute(now: Long): String {
    val mins = ((now - kickoffMs) / 60000).toInt().coerceAtLeast(0)
    return when {
        mins < 45 -> "${mins + 1}'"
        mins < 60 && status != "2H" -> "45+'"
        else -> {
            val m = mins - 15 + 1
            if (m > 90) "90+'" else "${m.coerceAtLeast(46)}'"
        }
    }
}

fun MatchesData.needsLivePolling(now: Long) = fixtures.any {
    it.phase(now) == Phase.LIVE || it.phase(now) == Phase.HALFTIME ||
        (it.phase(now) == Phase.PENDING && now - it.kickoffMs < 8 * 3600_000L) ||
        (it.phase(now) == Phase.UPCOMING && it.kickoffMs - now < 10 * 60 * 1000)
}

// ===================== التحويل من JSON =====================

private fun JSONObject.intOrNull(key: String): Int? = if (isNull(key) || !has(key)) null else optInt(key)

private fun parseTeam(o: JSONObject?): Team = Team(
    id = o?.optInt("id") ?: 0,
    name = o?.optString("name").orEmpty(),
    nameAr = o?.optString("name_ar")?.ifBlank { null } ?: o?.optString("name").orEmpty(),
    logo = o?.optString("logo").orEmpty(),
)

private fun parseInstant(s: String?): Long =
    runCatching { Instant.parse(s).toEpochMilli() }.getOrDefault(0L)

private inline fun <T> JSONArray?.mapObjects(f: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { i -> optJSONObject(i)?.let { runCatching { f(it) }.getOrNull() } }
}

// ===================== تقويم ICS =====================

private val TEAMS_AR = mapOf(
    "nassr" to "النصر", "hilal" to "الهلال", "ittihad" to "الاتحاد", "ahli" to "الأهلي",
    "shabab" to "الشباب", "ettifaq" to "الاتفاق", "fateh" to "الفتح", "taawoun" to "التعاون",
    "fayha" to "الفيحاء", "khaleej" to "الخليج", "riyadh" to "الرياض", "kholood" to "الخلود",
    "okhdood" to "الأخدود", "damac" to "ضمك", "qadsiah" to "القادسية", "hazem" to "الحزم",
    "najma" to "النجمة", "neom" to "نيوم", "diriyah" to "الدرعية", "faisaly" to "الفيصلي",
    "abha" to "أبها", "wehda" to "الوحدة", "orobah" to "العروبة",
    // أندية خارجية (آسيا)
    "ain" to "العين", "sadd" to "السد", "gharafa" to "الغرافة", "wasl" to "الوصل",
    "shamal" to "الشمال", "shababahlidubai" to "شباب الأهلي",
    "pakhtakortashkent" to "باختاكور", "neftchifargona" to "نفتشي",
)

/** مطابقة كاملة على الاسم المبسّط فقط (عشان «شباب الأهلي دبي» ما يصير «الشباب») */
fun teamAr(name: String): String {
    val key = name.lowercase()
        .replace(Regex("\\b(al|fc|sc|club|saudi)\\b"), " ")
        .replace(Regex("[^a-z]"), "")
    return TEAMS_AR[key] ?: name
}

fun competitionAr(name: String): String {
    val n = name.lowercase()
    return when {
        "elite" in n -> "دوري أبطال آسيا للنخبة"
        "champions league two" in n -> "دوري أبطال آسيا 2"
        "champions league" in n -> "دوري أبطال آسيا"
        "super cup" in n -> "كأس السوبر السعودي"
        "king" in n -> "كأس الملك"
        "pro league" in n -> "دوري روشن السعودي"
        "club world cup" in n -> "كأس العالم للأندية"
        "friendl" in n -> "مباراة ودية"
        else -> name
    }
}

private val ICS_DT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
private val SUMMARY_RE = Regex("^(.+?)\\s+-\\s+(.+?)(?:\\s*\\((\\d+)\\s*-\\s*(\\d+)\\))?\\s*$")

private fun icsUnescape(v: String) = v.replace("\\n", "\n").replace("\\N", "\n")
    .replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

fun parseIcs(text: String): List<Fixture> {
    val unfolded = text.replace("\r\n", "\n").replace(Regex("\n[ \t]"), "")
    return unfolded.split("BEGIN:VEVENT").drop(1).mapNotNull { block ->
        runCatching {
            val ev = block.substringBefore("BEGIN:VALARM").substringBefore("END:VEVENT")
            fun field(name: String): String? = ev.lineSequence()
                .firstOrNull { it.startsWith("$name:") || it.startsWith("$name;") }
                ?.substringAfter(":")?.trim()

            val dt = field("DTSTART") ?: return@runCatching null
            val raw = dt.removeSuffix("Z")
            val (ts, tbd) = if (raw.length == 8) {
                LocalDate.parse(raw, DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay().toEpochSecond(ZoneOffset.UTC) to true
            } else {
                LocalDateTime.parse(raw, ICS_DT).toEpochSecond(ZoneOffset.UTC) to raw.endsWith("T000000")
            }

            val summary = icsUnescape(field("SUMMARY").orEmpty()).dropWhile { !it.isLetterOrDigit() }.trim()
            val m = SUMMARY_RE.find(summary) ?: return@runCatching null
            val home = m.groupValues[1].trim()
            val away = m.groupValues[2].trim()
            val gh = m.groupValues[3].toIntOrNull()
            val ga = m.groupValues[4].toIntOrNull()

            val desc = icsUnescape(field("DESCRIPTION").orEmpty())
            val competition = desc.substringAfter("\n", "").trim()
            val uid = field("UID").orEmpty()

            fun team(n: String) = Team(
                id = if (teamAr(n) == "النصر") 1 else n.hashCode(),
                name = n, nameAr = teamAr(n), logo = "",
            )
            Fixture(
                id = uid.substringBefore("-").toLongOrNull() ?: summary.hashCode().toLong(),
                ts = ts,
                status = if (gh != null && ga != null) "FT" else "NS",
                competitionAr = competitionAr(competition),
                roundAr = "",
                venue = icsUnescape(field("LOCATION").orEmpty()).substringBefore(",").trim(),
                home = team(home), away = team(away),
                goalsHome = gh, goalsAway = ga, htHome = null, htAway = null,
                timeTbd = tbd,
                link = field("URL").orEmpty(),
            )
        }.getOrNull()
    }.sortedBy { it.ts }
}

fun matchesFromIcs(text: String): MatchesData {
    val fixtures = parseIcs(text)
    return MatchesData(
        team = Team(1, "Al Nassr FC", "النصر", ""),
        leagueAr = "مواعيد ونتائج النصر",
        fixtures = fixtures,
        standings = emptyList(),
        updatedAtMs = System.currentTimeMillis(),
    )
}

fun parseStandings(json: String): List<StandingTable> =
    JSONObject(json).optJSONArray("tables").mapObjects { t ->
        StandingTable(
            titleAr = t.optString("title_ar"),
            source = t.optString("source"),
            sourceUrl = t.optString("source_url"),
            rows = t.optJSONArray("rows").mapObjects { r ->
                TableRow(
                    rank = r.optInt("rank"),
                    nameAr = r.optString("name_ar").ifBlank { r.optString("name") },
                    isNassr = r.optBoolean("is_nassr"),
                    played = r.optInt("played"), win = r.optInt("win"), draw = r.optInt("draw"),
                    lose = r.optInt("lose"), gd = r.optInt("gd"), points = r.optInt("points"),
                )
            },
        )
    }.filter { it.rows.isNotEmpty() }

fun parseNews(json: String): List<NewsItem> =
    JSONObject(json).optJSONArray("items").mapObjects { n ->
        NewsItem(
            id = n.optString("id"),
            title = n.optString("title"),
            source = n.optString("source"),
            link = n.optString("link"),
            publishedMs = parseInstant(n.optString("published")),
        )
    }.sortedByDescending { it.publishedMs }

// ===================== الجلب مع كاش =====================

class Repository(context: Context) {
    private val prefs = context.getSharedPreferences("cache", Context.MODE_PRIVATE)

    private suspend fun download(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                if (c.responseCode == 200) c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } else null
            } finally {
                c.disconnect()
            }
        }.getOrNull()
    }

    /** يرجع (النص، هل جاء من النت) — وإذا فشل النت يرجع آخر نسخة محفوظة */
    private suspend fun load(url: String, key: String): Pair<String?, Boolean> {
        val fresh = download(url)
        if (fresh != null) {
            prefs.edit().putString(key, fresh).apply()
            return fresh to true
        }
        return prefs.getString(key, null) to false
    }

    suspend fun matches(): Pair<MatchesData?, Boolean> {
        val (txt, online) = load(Urls.MATCHES_ICS, "matches_ics")
        return txt?.let { t -> runCatching { matchesFromIcs(t) }.getOrNull()?.takeIf { it.fixtures.isNotEmpty() } } to online
    }

    suspend fun logos(): Map<String, String>? {
        val (txt, _) = load(Urls.LOGOS, "logos")
        return txt?.let { t ->
            runCatching {
                val o = JSONObject(t).optJSONObject("teams") ?: JSONObject()
                o.keys().asSequence().associateWith { o.optString(it) }.filterValues { it.isNotBlank() }
            }.getOrNull()
        }
    }

    suspend fun standings(): Pair<List<StandingTable>?, Boolean> {
        val (txt, online) = load(Urls.STANDINGS, "standings")
        return txt?.let { runCatching { parseStandings(it) }.getOrNull() } to online
    }

    suspend fun news(): Pair<List<NewsItem>?, Boolean> {
        val (txt, online) = load(Urls.NEWS, "news")
        return txt?.let { runCatching { parseNews(it) }.getOrNull() } to online
    }
}

// ===================== ViewModel =====================

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)

    private val _matches = MutableStateFlow(UiState<MatchesData>())
    val matches: StateFlow<UiState<MatchesData>> = _matches

    private val _news = MutableStateFlow(UiState<List<NewsItem>>())
    val news: StateFlow<UiState<List<NewsItem>>> = _news

    private val _logos = MutableStateFlow<Map<String, String>>(emptyMap())
    val logos: StateFlow<Map<String, String>> = _logos

    private val _standings = MutableStateFlow(UiState<List<StandingTable>>())
    val standings: StateFlow<UiState<List<StandingTable>>> = _standings

    init {
        refreshMatches()
        refreshNews()
        refreshStandings()
        viewModelScope.launch { repo.logos()?.let { _logos.value = it } }
        // حول وقت المباراة: نعيد قراءة التقويم كل 10 دقائق (مثل برامج التقويم، بدون إزعاج للمصدر)
        viewModelScope.launch {
            while (true) {
                delay(10 * 60_000L)
                if (_matches.value.data?.needsLivePolling(System.currentTimeMillis()) == true) refreshMatches(quiet = true)
            }
        }
    }

    fun refreshMatches(quiet: Boolean = false) {
        viewModelScope.launch {
            if (!quiet) _matches.value = _matches.value.copy(loading = true)
            val (d, online) = repo.matches()
            _matches.value = UiState(d ?: _matches.value.data, loading = false, failed = !online)
        }
    }

    fun refreshStandings() {
        viewModelScope.launch {
            _standings.value = _standings.value.copy(loading = true)
            val (d, online) = repo.standings()
            _standings.value = UiState(d ?: _standings.value.data, loading = false, failed = !online)
        }
    }

    fun refreshNews() {
        viewModelScope.launch {
            _news.value = _news.value.copy(loading = true)
            val (d, online) = repo.news()
            _news.value = UiState(d ?: _news.value.data, loading = false, failed = !online)
        }
    }
}
