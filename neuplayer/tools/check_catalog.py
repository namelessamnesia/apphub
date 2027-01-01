"""Run with Python 3 from any directory. Verifies catalog integrity, not musical facts."""
from pathlib import Path
import json
import unicodedata
from collections import Counter

assets = Path(__file__).resolve().parents[1] / "app/src/main/assets"
aimp = json.loads((assets / "aimp_playlists.json").read_text(encoding="utf8"))
db = json.loads((assets / "track_filters.json").read_text(encoding="utf8"))
paths = [unicodedata.normalize("NFC", p.split("|", 1)[1]).lower() for p in aimp["files"]]
assert len(paths) == len(set(paths)) == len(db)
assert set(paths) == set(db)
ids = set(aimp["fav"])
for pl in aimp["lists"]:
    ids.update(pl["t"])
assert ids == set(range(len(paths)))
summary = Counter()
for p, r in db.items():
    country, genre, edition, original, vocal, language, estimate, alac = r
    assert not country or all(c.isupper() and len(c) == 2 for c in country.split("+")), p
    assert not original or (1900 <= original <= 2100 and (not edition or edition > original)), p
    assert not edition or 1900 <= edition <= 2100, p
    assert "remaster" not in p or original, p
    assert not alac or p.endswith(".m4a")
    assert vocal != "inst" or language == "zxx", p
    assert vocal in ("", "speech", "male", "female", "sung", "inst", "other", "sample", "group"), p
    if vocal == "speech":
        summary["books"] += 1
        continue
    summary["music"] += 1
    summary["country"] += bool(country)
    summary["genre_track"] += bool(genre and not estimate)
    summary["genre_estimated"] += bool(genre and estimate)
    summary["year"] += bool(edition or original)
    summary["original"] += bool(original)
    summary["voice_or_instrumental"] += bool(vocal)
    summary["language_or_no_words"] += bool(language)
    summary["all_fields_including_voice_type"] += bool(country and genre and not estimate and (original or edition) and language and vocal and vocal != "sung")
print(len(paths), "files,", len(aimp["lists"]), "playlists,", len(aimp["fav"]), "favorites")
print(dict(summary))
