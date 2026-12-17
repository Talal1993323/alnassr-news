#!/usr/bin/env python3
"""
يجلب مباريات النصر وترتيب دوري روشن من API-Football ويحفظها في data/matches.json

الميزانية (الخطة المجانية = 100 طلب/يوم):
- تحديث كامل (مباريات + ترتيب) كل FULL_REFRESH_HOURS ساعات = طلبين
- وقت المباراة فقط: طلب واحد لكل تشغيل حتى تنتهي (للنتيجة بين الشوطين والنهائية)
- أول تشغيل: طلبين إضافية لمعرفة رقم الدوري والنادي، وبعدها تنحفظ

المفتاح يُقرأ من متغير البيئة API_FOOTBALL_KEY (GitHub Secret)، وإذا ما وُجد يطلع بدون أي تغيير.
"""
import json
import os
import re
import sys
import urllib.parse
import urllib.request
from datetime import datetime, timedelta, timezone
from pathlib import Path

OUTPUT = Path(__file__).resolve().parent.parent / "data" / "matches.json"
API = "https://v3.football.api-sports.io"
COUNTRY = "Saudi-Arabia"
TEAM_SEARCH = "nassr"
FULL_REFRESH_HOURS = 6
LIVE_BEFORE_MIN = 5          # نبدأ نتابع قبل البداية بـ 5 دقائق
LIVE_AFTER_MIN = 150         # ونوقف بعد ساعتين ونص (بحد أقصى)
TIMEOUT = 25

LIVE = {"1H", "HT", "2H", "ET", "BT", "P", "LIVE", "INT", "SUSP"}
FINISHED = {"FT", "AET", "PEN"}
DEAD = {"PST", "CANC", "ABD", "AWD", "WO"}

# ===================== الأسماء العربية =====================
# المطابقة على اسم مبسّط (بدون al / fc / saudi / club / رموز)
TEAMS_AR = {
    "nassr": "النصر", "hilal": "الهلال", "ittihad": "الاتحاد", "ahli": "الأهلي",
    "shabab": "الشباب", "ettifaq": "الاتفاق", "ittifaq": "الاتفاق", "fateh": "الفتح",
    "taawoun": "التعاون", "taawon": "التعاون", "fayha": "الفيحاء", "feiha": "الفيحاء",
    "khaleej": "الخليج", "riyadh": "الرياض", "kholood": "الخلود", "okhdood": "الأخدود",
    "akhdoud": "الأخدود", "damac": "ضمك", "dhamk": "ضمك", "qadsiah": "القادسية",
    "qadisiyah": "القادسية", "qadsia": "القادسية", "hazem": "الحزم", "hazm": "الحزم",
    "najma": "النجمة", "neom": "نيوم", "wehda": "الوحدة", "raed": "الرائد",
    "orobah": "العروبة", "abha": "أبها", "tai": "الطائي", "batin": "الباطن",
    "faisaly": "الفيصلي", "jabalain": "الجبلين", "ula": "العلا", "zulfi": "الزلفي",
}
COMPETITIONS_AR = [
    ("pro league", "دوري روشن السعودي"),
    ("king's cup", "كأس الملك"), ("kings cup", "كأس الملك"),
    ("super cup", "كأس السوبر السعودي"),
    ("champions league elite", "دوري أبطال آسيا للنخبة"),
    ("champions league two", "دوري أبطال آسيا 2"),
    ("champions league", "دوري أبطال آسيا"),
    ("club world cup", "كأس العالم للأندية"),
    ("friendl", "مباراة ودية"),
]


def simple_name(name: str) -> str:
    n = name.lower()
    n = re.sub(r"\b(al|el|fc|sc|saudi|club|jeddah|riyadh fc|saihat|unaizah)\b", " ", n)
    return re.sub(r"[^a-z]", "", n)


def team_ar(name: str) -> str:
    key = simple_name(name)
    for k in sorted(TEAMS_AR, key=len, reverse=True):
        if k in key:
            return TEAMS_AR[k]
    return name


def competition_ar(name: str) -> str:
    low = name.lower()
    for k, v in COMPETITIONS_AR:
        if k in low:
            return v
    return name


def round_ar(r: str) -> str:
    m = re.search(r"Regular Season\s*-\s*(\d+)", r or "")
    if m:
        return f"الجولة {m.group(1)}"
    m = re.search(r"League Stage\s*-\s*(\d+)", r or "")
    if m:
        return f"مرحلة الدوري - الجولة {m.group(1)}"
    mapping = {"final": "النهائي", "semi-finals": "نصف النهائي", "quarter-finals": "ربع النهائي",
               "round of 16": "دور الـ16", "round of 32": "دور الـ32"}
    low = (r or "").lower()
    for k, v in mapping.items():
        if k in low:
            return v
    return r or ""


# ===================== الاتصال =====================

class Api:
    def __init__(self, key: str):
        self.key = key
        self.calls = 0
        self.errors: list[str] = []

    def get(self, path: str, **params) -> list:
        url = f"{API}{path}?{urllib.parse.urlencode(params)}"
        req = urllib.request.Request(url, headers={"x-apisports-key": self.key})
        with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        self.calls += 1
        errs = data.get("errors")
        if errs:
            msg = json.dumps(errs, ensure_ascii=False)
            self.errors.append(f"{path} {params}: {msg}")
            print(f"✗ {path} {params}: {msg}", file=sys.stderr)
        return data.get("response") or []


# ===================== التحويل =====================

def side(t: dict) -> dict:
    # name_ar يتعبّى في localize() للأندية السعودية فقط (عشان «شباب الأهلي» الإماراتي ما يصير «الشباب»)
    return {"id": t.get("id"), "name": t.get("name", ""),
            "name_ar": t.get("name", ""), "logo": t.get("logo", "")}


def localize(data: dict, team_id) -> None:
    saudi_ids = {r["team"]["id"] for r in data.get("standings", [])}
    if team_id:
        saudi_ids.add(team_id)
    sides = [r["team"] for r in data.get("standings", [])]
    for f in data.get("fixtures", []):
        sides += [f["home"], f["away"]]
    if data.get("team"):
        sides.append(data["team"])
    for s in sides:
        if s.get("id") in saudi_ids:
            s["name_ar"] = team_ar(s["name"])


def to_fixture(f: dict) -> dict:
    fx, lg, teams = f["fixture"], f["league"], f["teams"]
    ht = (f.get("score") or {}).get("halftime") or {}
    return {
        "id": fx["id"],
        "date": datetime.fromtimestamp(fx["timestamp"], timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "ts": fx["timestamp"],
        "status": fx["status"]["short"],
        "elapsed": fx["status"].get("elapsed"),
        "venue": (fx.get("venue") or {}).get("name") or "",
        "competition": lg.get("name", ""),
        "competition_ar": competition_ar(lg.get("name", "")),
        "competition_logo": lg.get("logo", ""),
        "round": lg.get("round", ""),
        "round_ar": round_ar(lg.get("round", "")),
        "home": side(teams["home"]),
        "away": side(teams["away"]),
        "goals": {"home": f["goals"]["home"], "away": f["goals"]["away"]},
        "ht": {"home": ht.get("home"), "away": ht.get("away")},
    }


def to_standings(resp: list) -> list:
    if not resp:
        return []
    groups = resp[0]["league"].get("standings") or []
    rows = groups[0] if groups else []
    out = []
    for r in rows:
        a = r.get("all") or {}
        out.append({
            "rank": r["rank"],
            "team": side(r["team"]),
            "played": a.get("played"), "win": a.get("win"),
            "draw": a.get("draw"), "lose": a.get("lose"),
            "gd": r.get("goalsDiff"), "points": r.get("points"),
            "form": r.get("form") or "",
        })
    return out


# ===================== المنطق =====================

def now_utc() -> datetime:
    return datetime.now(timezone.utc)


def iso(dt: datetime) -> str:
    return dt.strftime("%Y-%m-%dT%H:%M:%SZ")


def resolve_ids(api: Api, meta: dict) -> None:
    """أول مرة فقط: رقم الدوري والموسم الحالي ورقم النادي"""
    if not meta.get("league_id") or not meta.get("season"):
        leagues = api.get("/leagues", country=COUNTRY, type="league", current="true")
        pro = next((l for l in leagues if "pro league" in l["league"]["name"].lower()), None)
        if pro:
            meta["league_id"] = pro["league"]["id"]
            meta["league_name"] = pro["league"]["name"]
            meta["league_logo"] = pro["league"]["logo"]
            cur = next((s for s in pro["seasons"] if s.get("current")), pro["seasons"][-1])
            meta["season"] = cur["year"]
    if not meta.get("team_id"):
        teams = api.get("/teams", search=TEAM_SEARCH)
        t = next((x["team"] for x in teams if x["team"].get("country") == COUNTRY), None)
        if t:
            meta["team_id"] = t["id"]
            meta["team"] = side(t)


def in_live_window(fx: dict, now: datetime) -> bool:
    if fx["status"] in FINISHED or fx["status"] in DEAD:
        return False
    start = datetime.fromtimestamp(fx["ts"], timezone.utc)
    return start - timedelta(minutes=LIVE_BEFORE_MIN) <= now <= start + timedelta(minutes=LIVE_AFTER_MIN)


def main() -> int:
    key = os.environ.get("API_FOOTBALL_KEY", "").strip()
    if not key:
        print("لا يوجد API_FOOTBALL_KEY في الـ Secrets — تم التخطي")
        return 0

    old = {}
    if OUTPUT.exists():
        try:
            old = json.loads(OUTPUT.read_text(encoding="utf-8"))
        except json.JSONDecodeError:
            old = {}

    data = json.loads(json.dumps(old)) if old else {}
    meta = data.setdefault("meta", {})
    fixtures = {f["id"]: f for f in data.get("fixtures", [])}
    api = Api(key)
    now = now_utc()

    last_full = meta.get("last_full")
    need_full = (not last_full or
                 now - datetime.fromisoformat(last_full.replace("Z", "+00:00")) > timedelta(hours=FULL_REFRESH_HOURS))
    live_ids = [fid for fid, f in fixtures.items() if in_live_window(f, now)]

    if need_full:
        resolve_ids(api, meta)
        if not (meta.get("team_id") and meta.get("season")):
            print("ما قدرت أحدد رقم النادي أو الموسم", file=sys.stderr)
        else:
            resp = api.get("/fixtures", team=meta["team_id"], season=meta["season"])
            if resp:
                fixtures = {f["fixture"]["id"]: to_fixture(f) for f in resp}
            if meta.get("league_id"):
                st = to_standings(api.get("/standings", league=meta["league_id"], season=meta["season"]))
                if st:
                    data["standings"] = st
        meta["last_full"] = iso(now)  # حتى لو فشل: ننتظر الدورة الجاية بدل ما نستهلك الطلبات
        print("تحديث كامل")
    elif live_ids:
        ids = "-".join(str(i) for i in live_ids[:20])
        finished_now = False
        for f in api.get("/fixtures", ids=ids):
            nf = to_fixture(f)
            if nf["status"] in FINISHED and fixtures.get(nf["id"], {}).get("status") not in FINISHED:
                finished_now = True
            fixtures[nf["id"]] = nf
        if finished_now and meta.get("league_id"):  # المباراة خلصت: حدّث الترتيب
            st = to_standings(api.get("/standings", league=meta["league_id"], season=meta["season"]))
            if st:
                data["standings"] = st
        print(f"متابعة مباشرة: {len(live_ids)} مباراة")
    else:
        print("لا شيء يحتاج تحديث الآن")
        return 0

    data["team"] = meta.get("team") or data.get("team")
    data["league"] = {"id": meta.get("league_id"), "name": meta.get("league_name", ""),
                      "name_ar": "دوري روشن السعودي", "logo": meta.get("league_logo", ""),
                      "season": meta.get("season")}
    data["fixtures"] = sorted(fixtures.values(), key=lambda f: f["ts"])
    data.setdefault("standings", [])
    data["api_errors"] = api.errors
    localize(data, meta.get("team_id"))

    # المقارنة بدون حقول الوقت، عشان ما نسوي commit بلا تغيير حقيقي
    def comparable(d: dict) -> str:
        d = json.loads(json.dumps(d))
        d.pop("updated_at", None)
        d.get("meta", {}).pop("last_full", None)
        return json.dumps(d, sort_keys=True, ensure_ascii=False)

    # بعد التحديث الكامل لازم نحفظ حتى لو ما تغيّر شي (عشان last_full، وإلا نعيده كل تشغيل)
    if not need_full and old and comparable(old) == comparable(data):
        print(f"لا تغيير في البيانات ({api.calls} طلب)")
        return 0

    data["updated_at"] = iso(now)
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"تم الحفظ: {len(data['fixtures'])} مباراة، {len(data['standings'])} فريق في الترتيب ({api.calls} طلب)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
