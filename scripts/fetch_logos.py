#!/usr/bin/env python3
"""
يجيب شعارات الأندية من TheSportsDB (الـ API المجاني، المفتاح العام 123) ويحفظها في data/logos.json

الخطة المجانية محدودة: البحث في الدوري يرجع أول 10 أندية فقط، والترتيب أول 5،
فالتغطية جزئية. نحتفظ بأي شعار انحفظ سابقاً، ونضيف الجديد.
طلبات قليلة جداً مع انتظار بينها احتراماً لحدود الموقع.
"""
import json
import re
import sys
import time
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

OUTPUT = Path(__file__).resolve().parent.parent / "data" / "logos.json"
BASE = "https://www.thesportsdb.com/api/v1/json/123/"
UA = "AlNassrApp/1.0 (https://github.com/Talal1993323/alnassr-news)"
PAUSE = 4

# (الاسم العربي في التطبيق، كلمات مطابقة في الاسم الإنجليزي بعد التبسيط)
TEAMS = [
    ("النصر", ["alnassr"]), ("الهلال", ["alhilal"]), ("الاتحاد", ["alittihad"]),
    ("الأهلي", ["alahli"]), ("الشباب", ["alshabab"]), ("الاتفاق", ["alettifaq", "alittifaq"]),
    ("الفتح", ["alfateh"]), ("التعاون", ["altaawoun", "altaawon"]), ("الفيحاء", ["alfayha", "alfeiha"]),
    ("الخليج", ["alkhaleej"]), ("الرياض", ["alriyadh"]), ("الخلود", ["alkholood"]),
    ("الأخدود", ["alokhdood", "alakhdoud"]), ("ضمك", ["damac", "dhamk"]),
    ("القادسية", ["alqadsiah", "alqadisiyah", "alqadsia"]), ("الحزم", ["alhazem", "alhazm"]),
    ("النجمة", ["alnajma"]), ("نيوم", ["neom"]), ("الدرعية", ["aldiriyah"]),
    ("الفيصلي", ["alfaisaly"]), ("أبها", ["abha"]), ("العروبة", ["alorobah", "aluruba"]),
    ("الوحدة", ["alwehda"]), ("الرائد", ["alraed"]),
    # آسيا
    ("العين", ["alain"]), ("الوصل", ["alwasl"]), ("شباب الأهلي", ["shababalahli"]),
    ("السد", ["alsadd"]), ("الغرافة", ["algharafa"]), ("الشمال", ["alshamal"]),
    ("باختاكور", ["pakhtakor", "paxtakor"]), ("نفتشي", ["neftchi"]),
    ("استقلال طهران", ["esteghlal"]), ("تراكتور", ["tractor"]), ("القوة الجوية", ["alquwa", "airforce"]),
]

SAUDI_COUNT = 24  # أول 24 في القائمة أندية سعودية

# مصادر قليلة: كل طلب يرجع مجموعة أندية
SEARCH_LEAGUES = ["Saudi-Arabian Pro League", "UAE Pro League", "Qatar Stars League"]
SPL_ID = "4668"


def season_label() -> str:
    now = datetime.now(timezone.utc)
    y = now.year if now.month >= 7 else now.year - 1
    return f"{y}-{y + 1}"


def get(path: str) -> dict:
    req = urllib.request.Request(BASE + path, headers={"User-Agent": UA})
    try:
        with urllib.request.urlopen(req, timeout=25) as r:
            return json.loads(r.read().decode("utf-8")) or {}
    except Exception as e:
        print(f"✗ {path}: {e}", file=sys.stderr)
        return {}
    finally:
        time.sleep(PAUSE)


def simple(name: str) -> str:
    return re.sub(r"[^a-z]", "", (name or "").lower())


def main() -> int:
    old = {}
    if OUTPUT.exists():
        try:
            old = json.loads(OUTPUT.read_text(encoding="utf-8")).get("teams", {})
        except json.JSONDecodeError:
            old = {}

    # (اسم إنجليزي, رابط الشعار, هل هو سعودي) — عشان «الأهلي» القطري ما يغطي على السعودي
    candidates: list[tuple[str, str, bool]] = []
    for lg in SEARCH_LEAGUES:
        for t in (get("search_all_teams.php?l=" + urllib.parse.quote(lg)).get("teams") or []):
            candidates.append((t.get("strTeam", ""), t.get("strBadge") or "", lg == SEARCH_LEAGUES[0]))
    for t in (get(f"lookuptable.php?l={SPL_ID}&s={season_label()}").get("table") or []):
        candidates.append((t.get("strTeam", ""), t.get("strBadge") or "", True))

    found = dict(old)
    for name, badge, saudi in candidates:
        if not badge:
            continue
        key = simple(name)
        for i, (ar, keys) in enumerate(TEAMS):
            if (i < SAUDI_COUNT) != saudi:
                continue
            if any(k == key or key.startswith(k) for k in keys):
                url = badge.rstrip("/") + "/small"
                if found.get(ar) != url:
                    print(f"✓ {ar} ← {name}")
                found[ar] = url
                break

    missing = [ar for ar, _ in TEAMS if ar not in found]
    print(f"شعارات متوفرة: {len(found)} — بدون شعار: {', '.join(missing) or 'لا يوجد'}")
    if found == old:
        print("لا تغيير")
        return 0
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(json.dumps({"source": "TheSportsDB", "teams": found}, ensure_ascii=False, indent=2), encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
