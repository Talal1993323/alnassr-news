#!/usr/bin/env python3
"""
يجلب جداول ترتيب البطولات اللي يشارك فيها النصر من ويكيبيديا (MediaWiki API الرسمي)
ويحفظها في data/standings.json

- البطولات الإقصائية (كأس الملك، السوبر) ما لها جدول، فهي مو هنا
- من صفحة نخبة آسيا ناخذ الجدول اللي فيه النصر فقط (الغرب)
- المحتوى من ويكيبيديا برخصة CC BY-SA، والتطبيق يذكر المصدر تحت الجدول
"""
import json
import re
import sys
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from html.parser import HTMLParser
from pathlib import Path

OUTPUT = Path(__file__).resolve().parent.parent / "data" / "standings.json"
API = "https://en.wikipedia.org/w/api.php"
# سياسة ويكيميديا تطلب User-Agent واضح فيه طريقة تواصل
USER_AGENT = "AlNassrApp/1.0 (https://github.com/Talal1993323/alnassr-news; personal app)"
TIMEOUT = 30


def season_label(now: datetime) -> str:
    y = now.year if now.month >= 7 else now.year - 1
    return f"{y}\u2013{(y + 1) % 100:02d}"


def competitions(now: datetime) -> list[dict]:
    s = season_label(now)
    return [
        {"title_ar": "دوري روشن السعودي", "page": f"{s} Saudi Pro League"},
        {"title_ar": "دوري أبطال آسيا للنخبة — الغرب", "page": f"{s} AFC Champions League Elite"},
    ]


# ===================== الأسماء العربية =====================
TEAMS_AR = {
    "nassr": "النصر", "hilal": "الهلال", "ittihad": "الاتحاد", "ahli": "الأهلي",
    "shabab": "الشباب", "ettifaq": "الاتفاق", "fateh": "الفتح", "taawoun": "التعاون",
    "fayha": "الفيحاء", "khaleej": "الخليج", "riyadh": "الرياض", "kholood": "الخلود",
    "okhdood": "الأخدود", "damac": "ضمك", "qadsiah": "القادسية", "hazem": "الحزم",
    "najma": "النجمة", "neom": "نيوم", "diriyah": "الدرعية", "faisaly": "الفيصلي",
    "abha": "أبها", "wehda": "الوحدة", "orobah": "العروبة", "raed": "الرائد",
    # آسيا
    "ain": "العين", "sadd": "السد", "gharafa": "الغرافة", "wasl": "الوصل",
    "shamal": "الشمال", "shababahli": "شباب الأهلي", "shababahlidubai": "شباب الأهلي",
    "esteghlal": "استقلال طهران", "persepolis": "برسبوليس", "tractor": "تراكتور",
    "sepahan": "سباهان", "quwajawiya": "القوة الجوية", "pakhtakor": "باختاكور",
    "pakhtakortashkent": "باختاكور", "neftchi": "نفتشي", "neftchifargona": "نفتشي",
    "duhail": "الدحيل", "rayyan": "الريان", "sharjah": "الشارقة", "wahda": "الوحدة",
    "nasr": "النصر الإماراتي", "zawraa": "الزوراء", "shorta": "الشرطة",
}


def team_ar(name: str) -> str:
    key = name.lower()
    key = re.sub(r"\b(al|fc|sc|club|saudi)\b", " ", key)
    key = re.sub(r"[^a-z]", "", key)
    return TEAMS_AR.get(key, name)


def is_nassr(name: str) -> bool:
    return re.sub(r"[^a-z]", "", name.lower()) in {"alnassr", "nassr", "alnassrfc"}


# ===================== قراءة جداول HTML =====================

class TableParser(HTMLParser):
    """يجمع كل جداول wikitable كقائمة صفوف نصية، ويتجاهل style و sup (المراجع)"""

    SKIP = {"style", "sup", "script"}

    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.tables: list[list[list[str]]] = []
        self.stack: list[bool] = []        # هل الجدول الحالي wikitable
        self.row: list[str] | None = None
        self.cell: list[str] | None = None
        self.skip = 0

    def handle_starttag(self, tag, attrs):
        if tag in self.SKIP:
            self.skip += 1
            return
        if tag == "table":
            cls = dict(attrs).get("class") or ""
            wik = "wikitable" in cls
            self.stack.append(wik)
            if wik:
                self.tables.append([])
        elif not self.stack or not self.stack[-1]:
            return
        elif tag == "tr":
            self.row = []
        elif tag in ("td", "th") and self.row is not None:
            self.cell = []
        elif tag == "br" and self.cell is not None:
            self.cell.append(" ")

    def handle_endtag(self, tag):
        if tag in self.SKIP:
            self.skip = max(0, self.skip - 1)
            return
        if tag == "table":
            if self.stack:
                self.stack.pop()
            return
        if not self.stack or not self.stack[-1]:
            return
        if tag in ("td", "th") and self.cell is not None and self.row is not None:
            self.row.append(re.sub(r"\s+", " ", "".join(self.cell)).strip())
            self.cell = None
        elif tag == "tr" and self.row is not None:
            if self.row:
                self.tables[-1].append(self.row)
            self.row = None

    def handle_data(self, data):
        if self.skip == 0 and self.cell is not None:
            self.cell.append(data)


def to_int(s: str) -> int | None:
    s = s.replace("\u2212", "-").replace("+", "").strip()
    return int(s) if re.fullmatch(r"-?\d+", s) else None


def parse_standings(html: str) -> list[list[dict]]:
    p = TableParser()
    p.feed(html)
    out = []
    for rows in p.tables:
        if not rows:
            continue
        head = [h.lower().strip() for h in rows[0]]
        # خلية «Team» فيها روابط v·t·e فنطابق بالبداية
        col = {}
        for k in ("pos", "team", "pld", "w", "d", "l", "gf", "ga", "gd", "pts"):
            idx = next((i for i, h in enumerate(head) if h == k or (k == "team" and h.startswith("team"))), None)
            if idx is not None:
                col[k] = idx
        if "pts" not in col or "team" not in col:
            continue
        table = []
        for r in rows[1:]:
            if len(r) < len(col):
                continue
            g = lambda k: r[col[k]] if k in col and col[k] < len(r) else ""
            name = re.sub(r"\s*\([A-Z, ]+\)\s*$", "", g("team")).strip()   # حذف (E) (C) (Q)...
            rank, pts = to_int(g("pos")), to_int(g("pts"))
            if not name or rank is None or pts is None:
                continue
            table.append({
                "rank": rank, "name": name, "name_ar": team_ar(name), "is_nassr": is_nassr(name),
                "played": to_int(g("pld")), "win": to_int(g("w")), "draw": to_int(g("d")),
                "lose": to_int(g("l")), "gf": to_int(g("gf")), "ga": to_int(g("ga")),
                "gd": to_int(g("gd")), "points": pts,
            })
        if table:
            out.append(table)
    return out


# ===================== الجلب =====================

def fetch_page(page: str) -> tuple[str, int]:
    q = urllib.parse.urlencode({
        "action": "parse", "format": "json", "formatversion": "2",
        "prop": "text|revid", "redirects": "1", "page": page,
    })
    req = urllib.request.Request(f"{API}?{q}", headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
        data = json.loads(resp.read().decode("utf-8"))
    if "error" in data:
        raise RuntimeError(data["error"].get("info", "error"))
    return data["parse"]["text"], data["parse"]["revid"]


def main() -> int:
    now = datetime.now(timezone.utc)
    result = []
    for comp in competitions(now):
        try:
            html, revid = fetch_page(comp["page"])
            tables = parse_standings(html)
            mine = next((t for t in tables if any(r["is_nassr"] for r in t)), None)
            if not mine:
                print(f"✗ {comp['page']}: ما لقيت جدول فيه النصر", file=sys.stderr)
                continue
            result.append({
                "title_ar": comp["title_ar"],
                "source": "ويكيبيديا",
                "source_url": "https://en.wikipedia.org/wiki/" + urllib.parse.quote(comp["page"].replace(" ", "_")),
                "revid": revid,
                "rows": mine,
            })
            me = next(r for r in mine if r["is_nassr"])
            print(f"✓ {comp['page']}: {len(mine)} فريق — النصر #{me['rank']} ({me['points']} نقطة)")
        except Exception as e:
            print(f"✗ {comp['page']}: {e}", file=sys.stderr)

    if not result:
        print("ما فيه أي جدول، الملف القديم ما تغيّر", file=sys.stderr)
        return 1

    old = None
    if OUTPUT.exists():
        try:
            old = json.loads(OUTPUT.read_text(encoding="utf-8"))
        except json.JSONDecodeError:
            pass
    if old and old.get("tables") == result:
        print("لا تغيير")
        return 0

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(json.dumps({
        "updated_at": now.strftime("%Y-%m-%dT%H:%M:%SZ"),
        "tables": result,
    }, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"تم الحفظ: {len(result)} جدول")
    return 0


if __name__ == "__main__":
    sys.exit(main())
