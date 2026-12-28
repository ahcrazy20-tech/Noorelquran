"""Writes the preferences of someone who has used the daily pages for three weeks. Usage: device-seed.py <dir> <now-seconds>"""
import json, sys, time
from xml.sax.saxutils import escape

out, now = sys.argv[1], int(sys.argv[2])
today = (now + 2 * 3600) // 86400  # Cairo


def prefs(name, strings=(), bools=(), sets=()):
    body = "".join(f'<string name="{k}">{escape(v)}</string>' for k, v in dict(strings).items())
    body += "".join(f'<boolean name="{k}" value="{str(v).lower()}" />' for k, v in dict(bools).items())
    body += "".join(f'<set name="{k}">' + "".join(f"<string>{x}</string>" for x in v) + "</set>" for k, v in dict(sets).items())
    open(f"{out}/{name}.xml", "w", encoding="utf-8").write(f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>{body}</map>")


prefs("noor_khatmat", {"list": json.dumps([{
    "id": "k1", "title": "ختمة رجب", "kind": "READING", "start": today - 14, "target": today + 15, "pages": "1" * 293 + "0" * 311,
    "last": 293, "rs": 18, "ra": 10, "rt": now * 1000, "log": {str(today - i): 20 for i in range(1, 15)} | {str(today): 8}}], ensure_ascii=False)}, {"migrated": True})
# Juz 30 is memorised, two pages of it this week.
prefs("noor_hifz", {"cards": json.dumps({str(p): {
    "e": 2.5, "i": 10, "r": 3, "d": (now + (p % 5 - 2) * 86400) * 1000, "l": 0, "t": (now - (p % 9 + 1) * 86400) * 1000, "s": 10.0, "df": 5.0} for p in range(582, 605)})})
prefs("noor_hifz_plan", {"learned": json.dumps({"603": today - 2, "604": today - 1}), "done_days": ",".join(str(today - i) for i in range(1, 6)), "rest": ""}, {"active": True})
days = {str(today - i): ("11221", "22222", "12321", "22422", "11111")[i % 5] + str((13, 4, 0, 9)[i % 4]) for i in range(1, 25)}
days[str(today)] = "120000"
prefs("noor_salah", {"days": json.dumps(days), "qada": json.dumps({"ASR": 5, "FAJR": 3})})
prefs("noor_qiyam", {"nights": json.dumps({str(today - i): (10, 100, 40, 0, 200)[i % 5] for i in range(1, 14)})})
prefs("noor_fasting", {"days": json.dumps({str(today - i): k for i, k in ((3, "3"), (6, "4"), (10, "3"))})})
prefs("noor_ramadan", {"prep": ""})
prefs("noor_zakat", {"cash": "120000", "g21": "100", "gold_price": "7000"})
# Sixty days with the mushaf, with a gap now and then, al-Kahf every Friday, and some listening.
read = {}
for i in range(60, 0, -1):
    if i % 11 == 0:
        continue
    day = today - i
    pages = {(60 - i) * 4 % 290 + k for k in range(1, 5)}
    if (day + 4) % 7 == 5:
        pages |= set(range(293, 305))
    read["pages|" + time.strftime("%Y%m%d", time.gmtime(day * 86400))] = sorted(pages)
seen = {p for v in read.values() for p in v}
prefs("noor_stats", {"ever": "".join("1" if p in seen else "0" for p in range(1, 605))}, sets=read)
reciter = next(r for r in __import__("re").findall(r'id = "([^"]+)"', open("app/src/main/java/com/example/data/local/QuranStaticCatalog.kt", encoding="utf-8").read()))
prefs("noor_listening", {str(today - i): f"18|{reciter}|{(i % 5 + 3) * 180000};{i % 20 + 2}|{reciter}|400000" for i in range(1, 40, 2)})
