#!/usr/bin/env python3
"""Проверка учебного контента 4hand. Запуск из корня проекта: python3 tools/validate_content.py"""
import json, os, re, sys, glob

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets")
KINDS = {"LINES_PARALLEL", "LINES_HORIZONTAL", "WAVES", "ARCS", "CIRCLES", "LOOPS", "SPIRAL", "LETTER_ROW", "JOINS",
         "WORDS", "SENTENCES", "TEXT", "SLANT", "SPEED", "GLYPH", "NONE"}
PAPER = {"ruled", "grid", "blank", "planner", "notebook"}
FONTS_CYR = {"marck", "badscript", "caveat"}
FONTS_LAT = {"fondamento", "italianno", "pinyon", "tangerine", "allura", "mrdehaviland", "unifraktur", "kaushan"}
DRILLS = {"lines_vertical", "lines_slanted", "lines_horizontal", "waves", "arcs", "circles", "ovals", "loops", "spiral", "zigzag", "ladder", "chain"}
PENS = {"fine", "broad30", "broad45", "pointed", "brush"}
DEFECTS = {"slant", "height", "baseline", "spacing", "size"}
STYLES = {"italic", "foundational", "copperplate", "spencerian", "gothic", "brush", "cyrillic"}
NEED_TEXT = {"WORDS", "SENTENCES", "TEXT", "SPEED", "GLYPH"}
EMOJI = re.compile("[\U0001F300-\U0001FAFF☀-➿⭐✅❌]")
LETTERS = list("абвгдеёжзийклмнопрстуфхцчшщъыьэюя")

errors, warnings = [], []
def err(m): errors.append(m)
def warn(m): warnings.append(m)

def load(path):
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except Exception as e:
        err(f"{path}: не читается JSON: {e}")
        return None

def glyph_ids():
    p = os.path.join(ROOT, "glyphs", "ru.txt")
    ids = set()
    if os.path.exists(p):
        for line in open(p, encoding="utf-8"):
            if line.startswith("G "):
                ids.add(line.split()[1])
    return ids

GLYPHS = glyph_ids()
def s(o, k, where, req=True, mn=1):
    v = o.get(k)
    if v is None or not isinstance(v, str) or len(v.strip()) < mn:
        if req: err(f"{where}: поле «{k}» обязательно (строка)")
        return ""
    if EMOJI.search(v): err(f"{where}: эмодзи в «{k}»")
    return v

def check_block(b, where):
    t = b.get("t")
    if t == "text": s(b, "body", where, mn=20); s(b, "title", where, req=False)
    elif t in ("tip", "warn"): s(b, "body", where, mn=10)
    elif t == "steps":
        it = b.get("items")
        if not isinstance(it, list) or len(it) < 2: err(f"{where}: steps.items — список от 2 пунктов")
        else:
            for x in it:
                if not isinstance(x, str) or not x.strip(): err(f"{where}: пустой пункт steps")
                elif EMOJI.search(x): err(f"{where}: эмодзи в steps")
                elif re.match(r"^\s*\d+[.)]", x): warn(f"{where}: номер в тексте шага — приложение нумерует само")
    elif t == "sample":
        txt = s(b, "text", where); f = b.get("font")
        if f in FONTS_LAT:
            if re.search("[а-яА-ЯёЁ]", txt): err(f"{where}: шрифт {f} — только латиница")
        elif f not in FONTS_CYR: err(f"{where}: неизвестный font «{f}»")
    elif t == "glyph":
        g = b.get("g")
        if not g: err(f"{where}: glyph.g обязателен")
        elif GLYPHS and g not in GLYPHS: err(f"{where}: нет глифа «{g}» в glyphs/ru.txt")
    elif t == "drill":
        if b.get("d") not in DRILLS: err(f"{where}: неизвестный drill «{b.get('d')}»")
        if b.get("pen", "fine") not in PENS: err(f"{where}: неизвестный pen «{b.get('pen')}»")
    elif t == "compare":
        if b.get("defect") not in DEFECTS: err(f"{where}: неизвестный defect «{b.get('defect')}»")
        txt = s(b, "text", where)
        if not re.search("[а-яё]", txt): err(f"{where}: compare.text — русские слова")
        if len(txt) > 30: err(f"{where}: compare.text слишком длинный (до 30 символов)")
    elif t == "mistakes":
        it = b.get("items")
        if not isinstance(it, list) or not it: err(f"{where}: mistakes.items пуст")
        else:
            for x in it:
                if not isinstance(x, dict) or not x.get("bad") or not x.get("fix"): err(f"{where}: mistakes.items[]: нужны bad и fix")
    else:
        err(f"{where}: неизвестный тип блока «{t}»")
    for k in ("caption",):
        if k in b and isinstance(b[k], str) and EMOJI.search(b[k]): err(f"{where}: эмодзи в caption")

def check_task(tk, where):
    if tk is None: err(f"{where}: нет задания"); return
    k = tk.get("kind")
    if k not in KINDS: err(f"{where}: неизвестный kind «{k}»"); return
    for key in ("what", "reps", "success"): s(tk, key, where + ".task")
    p = tk.get("paper")
    if not isinstance(p, list) or not p or any(x not in PAPER for x in p): err(f"{where}.task: paper — список из {sorted(PAPER)}")
    for key, lo in (("watch", 2), ("mistakes", 2), ("selfcheck", 2)):
        v = tk.get(key)
        if not isinstance(v, list) or len(v) < lo or any(not isinstance(x, str) or not x.strip() for x in v):
            err(f"{where}.task: {key} — список из {lo}+ строк")
        elif any(EMOJI.search(x) for x in v): err(f"{where}.task: эмодзи в {key}")
    if k in NEED_TEXT: s(tk, "text", where + ".task")
    if k == "SLANT" and not isinstance(tk.get("targetSlant"), (int, float)): err(f"{where}.task: SLANT требует targetSlant")
    tm = tk.get("timeMin")
    if tm is not None and not (isinstance(tm, (int, float)) and 1 <= tm <= 60): err(f"{where}.task: timeMin 1..60")
    if k == "GLYPH" and GLYPHS and not any(g.endswith("." + tk.get("text", "")) for g in GLYPHS): err(f"{where}.task: для GLYPH нет глифа «{tk.get('text')}»")

ids = set()
files = sorted(glob.glob(os.path.join(ROOT, "content", "courses", "*.json")))
if not files: warn("нет файлов курсов")
for path in files:
    c = load(path)
    if c is None: continue
    name = os.path.basename(path)
    cid = c.get("id")
    if cid + ".json" != name: err(f"{name}: id «{cid}» должен совпадать с именем файла")
    if c.get("track") not in ("writing", "calligraphy"): err(f"{name}: track")
    if not isinstance(c.get("order"), int): err(f"{name}: order (int)")
    s(c, "title", name); s(c, "subtitle", name); s(c, "summary", name)
    if c.get("track") == "calligraphy" and c.get("style") not in STYLES: err(f"{name}: style")
    ls = c.get("lessons")
    if not isinstance(ls, list): err(f"{name}: lessons — список"); continue
    if not ls and cid != "s3": err(f"{name}: нет уроков")
    for i, l in enumerate(ls):
        lid = l.get("id", "?"); where = f"{name}/{lid}"
        if not re.fullmatch(re.escape(cid) + r"-\d\d", lid or ""): err(f"{where}: id должен быть «{cid}-NN»")
        if lid in ids: err(f"{where}: повтор id")
        ids.add(lid)
        s(l, "title", where); s(l, "subtitle", where)
        m = l.get("minutes")
        if not isinstance(m, int) or not 3 <= m <= 30: err(f"{where}: minutes 3..30")
        bl = l.get("blocks")
        if not isinstance(bl, list) or len(bl) < 2: err(f"{where}: blocks — от 2 блоков"); bl = []
        for j, b in enumerate(bl): check_block(b, f"{where}.blocks[{j}]")
        check_task(l.get("task"), where)

lp = os.path.join(ROOT, "content", "letters.json")
if os.path.exists(lp):
    d = load(lp)
    if d:
        L = d.get("letters", [])
        got = [x.get("id") for x in L]
        if sorted(got) != sorted(LETTERS): err(f"letters.json: ожидалось 33 буквы, есть {len(got)}; не хватает {set(LETTERS) - set(got)}, лишние {set(got) - set(LETTERS)}")
        if sorted(x.get("order", 0) for x in L) != list(range(1, len(L) + 1)): err("letters.json: order 1..N без повторов")
        for x in L:
            w = "letters.json/" + str(x.get("id"))
            for k in ("lower", "upper", "group", "proportions", "elements", "strokes", "joins", "drill", "tip"): s(x, k, w)
            s(x, "printDiff", w, req=False)
            if not isinstance(x.get("mistakes"), list) or len(x["mistakes"]) < 2: err(f"{w}: mistakes — от 2 пунктов")
else:
    warn("нет content/letters.json")

wp = os.path.join(ROOT, "content", "words.json")
if os.path.exists(wp):
    d = load(wp)
    if d:
        for k in ("simple", "long", "joins", "mixed", "tall", "round"):
            v = d.get("words", {}).get(k)
            if not isinstance(v, list) or len(v) < 15: err(f"words.json: words.{k} — минимум 15")
            elif any(not isinstance(x, str) or not x.strip() for x in v): err(f"words.json: words.{k}: пустые элементы")
        if not isinstance(d.get("pairs"), list) or len(d["pairs"]) < 20: err("words.json: pairs — минимум 20")
        for k in ("short", "rhythm", "proverbs"):
            v = d.get("sentences", {}).get(k)
            if not isinstance(v, list) or len(v) < 10: err(f"words.json: sentences.{k} — минимум 10")
        if not isinstance(d.get("texts"), list) or len(d["texts"]) < 8: err("words.json: texts — минимум 8")
        else:
            for t in d["texts"]:
                for k in ("id", "title", "author", "kind", "body"): s(t, k, "words.json/texts")
        for k in ("diary", "letter", "notes", "free"):
            v = d.get("prompts", {}).get(k)
            if not isinstance(v, list) or len(v) < 6: err(f"words.json: prompts.{k} — минимум 6")
        if not isinstance(d.get("rhythm"), list) or len(d["rhythm"]) < 10: err("words.json: rhythm — минимум 10")
else:
    warn("нет content/words.json")

for m in warnings: print("предупреждение:", m)
for m in errors: print("ОШИБКА:", m)
print(f"курсов: {len(files)}, уроков с алфавитом: {len(ids) + len(LETTERS)}, ошибок: {len(errors)}, предупреждений: {len(warnings)}")
sys.exit(1 if errors else 0)
