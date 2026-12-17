#!/usr/bin/env python3
"""
يجلب أخبار نادي النصر من Google News RSS ويحفظها في data/news.json

- بدون مكتبات خارجية (Python 3.9+ فقط)
- يدمج الأخبار الجديدة مع القديمة، ويحذف المكرر والأقدم من MAX_AGE_DAYS
- لا يكتب الملف إذا ما فيه أخبار جديدة (عشان ما يصير commit كل نص ساعة)
- إذا فشلت كل الطلبات يطلع بخطأ ويترك الملف القديم كما هو
"""
import hashlib
import json
import re
import sys
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone
from email.utils import parsedate_to_datetime
from pathlib import Path

# ===================== الإعدادات =====================

OUTPUT = Path(__file__).resolve().parent.parent / "data" / "news.json"

# كل استعلام = طلب واحد لـ Google News
QUERIES = [
    '"نادي النصر"',
    '"النصر السعودي"',
    'النصر دوري روشن',
]

WINDOW = "when:2d"                 # أخبار آخر يومين فقط في كل طلب
LOCALE = "hl=ar&gl=SA&ceid=SA:ar"  # النسخة السعودية العربية

# لازم العنوان يحتوي واحدة من هذي (تلقط: النصر، بالنصر، والنصر، النصراوي، للنصر، لرونالدو)
TITLE_MUST_HAVE = ["النصر", "للنصر", "رونالدو"]

# أندية أخرى بنفس الاسم
TITLE_EXCLUDE = [
    "النصر الإماراتي", "نصر دبي", "النصر الليبي",
    "النصر العماني", "النصر الكويتي", "النصر البنغازي",
]

MAX_ITEMS = 300
MAX_AGE_DAYS = 7
TIMEOUT = 20
USER_AGENT = "Mozilla/5.0 (compatible; AlNassrNewsBot/1.0)"

# =====================================================

_ARABIC_DIACRITICS = re.compile(r"[\u064B-\u0652\u0640]")  # التشكيل والتطويل
_NON_WORD = re.compile(r"[^\w]+", re.UNICODE)


def build_url(query: str) -> str:
    q = urllib.parse.quote(f"{query} {WINDOW}")
    return f"https://news.google.com/rss/search?q={q}&{LOCALE}"


def fetch(url: str) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
        return resp.read()


def normalize(text: str) -> str:
    """للمقارنة فقط: يشيل التشكيل والرموز ويوحّد الهمزات والتاء المربوطة"""
    t = _ARABIC_DIACRITICS.sub("", text)
    t = re.sub("[أإآ]", "ا", t).replace("ة", "ه").replace("ى", "ي")
    return _NON_WORD.sub("", t).lower()


def clean_title(title: str, source: str) -> str:
    """Google يضيف ' - اسم الموقع' في آخر العنوان، نشيله"""
    title = title.strip()
    if source:
        suffix = f" - {source}"
        if title.endswith(suffix):
            title = title[: -len(suffix)].strip()
    return title


def is_relevant(title: str) -> bool:
    if any(bad in title for bad in TITLE_EXCLUDE):
        return False
    return any(word in title for word in TITLE_MUST_HAVE)


def parse_feed(xml_bytes: bytes) -> list[dict]:
    root = ET.fromstring(xml_bytes)
    items = []
    for it in root.iter("item"):
        raw_title = (it.findtext("title") or "").strip()
        link = (it.findtext("link") or "").strip()
        pub = it.findtext("pubDate")
        src_el = it.find("source")
        source = (src_el.text or "").strip() if src_el is not None else ""
        source_url = src_el.get("url", "") if src_el is not None else ""

        if not raw_title or not link or not pub:
            continue
        try:
            published = parsedate_to_datetime(pub).astimezone(timezone.utc)
        except (TypeError, ValueError):
            continue

        title = clean_title(raw_title, source)
        if not is_relevant(title):
            continue

        items.append({
            "id": hashlib.sha1(normalize(title).encode()).hexdigest()[:16],
            "title": title,
            "source": source,
            "source_url": source_url,
            "link": link,
            "published": published.strftime("%Y-%m-%dT%H:%M:%SZ"),
        })
    return items


def load_existing() -> dict:
    if OUTPUT.exists():
        try:
            return json.loads(OUTPUT.read_text(encoding="utf-8"))
        except json.JSONDecodeError:
            print("تنبيه: الملف القديم تالف، بنبدأ من جديد", file=sys.stderr)
    return {"items": []}


def main() -> int:
    fresh, ok = [], 0
    for q in QUERIES:
        try:
            batch = parse_feed(fetch(build_url(q)))
            fresh.extend(batch)
            ok += 1
            print(f"✓ {q}: {len(batch)} خبر")
        except Exception as e:  # طلب واحد فاشل ما يوقف الباقي
            print(f"✗ {q}: {e}", file=sys.stderr)

    if ok == 0:
        print("فشلت كل الطلبات، الملف القديم ما تغيّر", file=sys.stderr)
        return 1

    existing = load_existing()
    old_items = existing.get("items", [])

    # الدمج: القديم أولاً، والجديد ما يغيّر خبر موجود بنفس المعرّف
    merged = {it["id"]: it for it in old_items}
    for it in fresh:
        merged.setdefault(it["id"], it)

    cutoff = (datetime.now(timezone.utc) - timedelta(days=MAX_AGE_DAYS)).strftime("%Y-%m-%dT%H:%M:%SZ")
    items = [it for it in merged.values() if it["published"] >= cutoff]
    items.sort(key=lambda it: it["published"], reverse=True)
    items = items[:MAX_ITEMS]

    if items == old_items:
        print("لا جديد، ما تم تعديل الملف")
        return 0

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    payload = {
        "updated_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "count": len(items),
        "items": items,
    }
    OUTPUT.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
    new_count = len({it["id"] for it in items} - {it["id"] for it in old_items})
    print(f"تم الحفظ: {len(items)} خبر ({new_count} جديد)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
