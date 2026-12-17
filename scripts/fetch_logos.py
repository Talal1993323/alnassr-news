#!/usr/bin/env python3
"""
يجيب روابط شعارات الأندية (اللي يواجهها النصر أو في جداوله) من API-Football ويحفظها في data/logos.json
المفتاح: API_FOOTBALL_KEY. البحث عن الفرق متاح في الخطة المجانية (~20 طلب لكل تشغيل).
التطبيق يعرض الشعار من الرابط مباشرة، وإذا ما لقى شعار يعرض أول حرف.
"""
import json
import os
import re
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

OUTPUT = Path(__file__).resolve().parent.parent / "data" / "logos.json"
API = "https://v3.football.api-sports.io"
SA, AE, QA, UZ, IR, IQ = "Saudi-Arabia", "United-Arab-Emirates", "Qatar", "Uzbekistan", "Iran", "Iraq"

# (الاسم العربي كما يظهر في التطبيق، كلمات البحث في اسم الفريق، الدولة، نص البحث)
TARGETS = [
    ("النصر", ["nassr"], SA, "Nassr"),
    ("الهلال", ["hilal"], SA, "Hilal"),
    ("الاتحاد", ["ittihad"], SA, "Ittihad"),
    ("الأهلي", ["ahli"], SA, "Ahli"),
    ("الشباب", ["shabab"], SA, "Shabab"),
    ("الاتفاق", ["ettifaq", "ittifaq"], SA, "Ettifaq"),
    ("الفتح", ["fateh", "fatah"], SA, "Fateh"),
    ("التعاون", ["taawo", "taawu"], SA, "Taawoun"),
    ("الفيحاء", ["fayha", "feiha", "faiha"], SA, "Fayha"),
    ("الخليج", ["khaleej", "khalij"], SA, "Khaleej"),
    ("الرياض", ["riyadh"], SA, "Riyadh"),
    ("الخلود", ["kholood", "khulud"], SA, "Kholood"),
    ("الأخدود", ["okhdood", "akhdoud", "ukhdood"], SA, "Okhdood"),
    ("ضمك", ["damac", "dhamk"], SA, "Damac"),
    ("القادسية", ["qadisiya", "qadsiah", "qadsia", "qadisiyah"], SA, "Qadsiah"),
    ("الحزم", ["hazem", "hazm"], SA, "Hazem"),
    ("النجمة", ["najma"], SA, "Najma"),
    ("نيوم", ["neom"], SA, "Neom"),
    ("الدرعية", ["diriyah", "diriya"], SA, "Diriyah"),
    ("الفيصلي", ["faisaly", "faysali"], SA, "Faisaly"),
    ("أبها", ["abha"], SA, "Abha"),
    ("العروبة", ["orobah", "urubah", "oruba"], SA, "Orobah"),
    ("الوحدة", ["wehda", "wahda"], SA, "Wehda"),
    ("الرائد", ["raed"], SA, "Raed"),
    # آسيا
    ("العين", ["alain"], AE, "Al Ain"),
    ("الوصل", ["wasl"], AE, "Wasl"),
    ("شباب الأهلي", ["shababalahli", "shababahli"], AE, "Shabab Al Ahli"),
    ("السد", ["sadd"], QA, "Sadd"),
    ("الغرافة", ["gharafa"], QA, "Gharafa"),
    ("الشمال", ["shamal"], QA, "Shamal"),
    ("باختاكور", ["pakhtakor", "paxtakor"], UZ, "Pakhtakor"),
    ("نفتشي", ["neftchi"], UZ, "Neftchi"),
    ("استقلال طهران", ["esteghlal"], IR, "Esteghlal"),
    ("تراكتور", ["tractor"], IR, "Tractor"),
    ("القوة الجوية", ["quwa", "jawiya", "airforce"], IQ, "Quwa"),
]


def simple(name: str) -> str:
    return re.sub(r"[^a-z]", "", name.lower())


class Api:
    def __init__(self, key: str):
        self.key = key
        self.calls = 0

    def get(self, path: str, **params) -> list:
        url = f"{API}{path}?{urllib.parse.urlencode(params)}"
        req = urllib.request.Request(url, headers={"x-apisports-key": self.key})
        with urllib.request.urlopen(req, timeout=25) as r:
            data = json.loads(r.read().decode("utf-8"))
        self.calls += 1
        if data.get("errors"):
            print(f"✗ {path} {params}: {data['errors']}", file=sys.stderr)
        time.sleep(7)  # الخطة المجانية: 10 طلبات بالدقيقة
        return data.get("response") or []


def pick(teams: list, keys: list[str], country: str):
    for t in teams:
        tm = t.get("team", {})
        if tm.get("country") != country or not tm.get("logo"):
            continue
        n = simple(tm.get("name", ""))
        if any(k in n for k in keys):
            return tm
    return None


def main() -> int:
    key = os.environ.get("API_FOOTBALL_KEY", "").strip()
    if not key:
        print("لا يوجد API_FOOTBALL_KEY — تم التخطي")
        return 0
    api = Api(key)

    old = {}
    if OUTPUT.exists():
        try:
            old = json.loads(OUTPUT.read_text(encoding="utf-8")).get("teams", {})
        except json.JSONDecodeError:
            old = {}

    # الدوري السعودي (موسم 2024 متاح مجاناً) يغطي أغلب الأندية بطلب واحد
    league = api.get("/teams", league=307, season=2024)
    found: dict[str, str] = {}
    for ar, keys, country, term in TARGETS:
        tm = pick(league, keys, country) if country == SA else None
        if not tm and ar not in old:
            tm = pick(api.get("/teams", search=term), keys, country)
        if tm:
            found[ar] = tm["logo"]
            print(f"✓ {ar}: {tm['name']}")
        elif ar in old:
            found[ar] = old[ar]
        else:
            print(f"✗ {ar}: ما لقيت شعار", file=sys.stderr)

    if not found:
        return 1
    if found == old:
        print(f"لا تغيير ({api.calls} طلب)")
        return 0
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(json.dumps({"teams": found}, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"تم الحفظ: {len(found)} شعار ({api.calls} طلب)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
