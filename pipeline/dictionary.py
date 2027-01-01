"""Checks new words against two dictionaries, so that no wrong article, plural or verb form and no typing mistake reaches the app.

- dictionary.txt.gz: words of the German Wiktionary with up to 12 letters (https://de.wiktionary.org, license CC BY-SA 4.0).
  Row: word|n|genders|plurals   word|v|present|past|participle|auxiliary   word|a|comparative|superlative   word|o
- german.dict: all word forms, from https://github.com/languagetool-org/german-pos-dict (license CC BY-SA 4.0)
Something is right if one of them has it. Both are only used here and are not part of the app.
Make dictionary.txt.gz again from a new dump: python pipeline/dictionary.py dewiktionary-latest-pages-articles.xml.bz2
"""
import bz2, functools, gzip, html, re, sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
WIKTIONARY, FORMS = HERE / "dictionary.txt.gz", HERE / "german.dict"
WORD = "[A-Za-zÄÖÜäöüß]"
GENDER = {"der": "m", "die": "f", "das": "n"}
PREFIXES = tuple("""ab an auf aus bei da dabei daran davon dazu durch ein entgegen fern fest fort frei gegenüber her herab heran herauf heraus herein herum herunter hervor
hin hinab hinauf hinaus hinein hinunter hinzu los mit nach nieder raus rein runter statt teil um unter vor voran voraus vorbei weg weiter wieder zu zurück zusammen""".split())
# Right, but in neither dictionary.
OWN = set("Klimt Oberösterreich Niederösterreich Stephansplatz Karlsplatz Faschiertes Faschierte Faschierten Faschiertem selbe selben oranger oranges orangen".split())
NONE = {"—", "–", "-", ""}
# The dictionaries name haben for these; in Austria they have sein.
AUSTRIAN_SEIN = ("stehen", "sitzen", "liegen", "hängen", "hocken", "knien", "lehnen")


@functools.cache
def wiktionary():
    """word: {kind: [sets of the cells]}"""
    out = {}
    with gzip.open(WIKTIONARY, "rt", encoding="utf-8") as f:
        for line in f:
            if line[0] != "#":
                word, kind, *cells = line.rstrip("\n").split("|")
                out.setdefault(word, {})[kind] = [set(c.split(";")) - {""} for c in cells]
    return out


@functools.cache
def _automaton():
    """german.dict is an automaton in the format CFSA2 of Morfologik: (bytes of the arcs, labels)."""
    d = FORMS.read_bytes()
    assert d[:5] == b"\\fsa\xc6" and not d[5] & 1, "unknown format"
    return d[8 + d[7]:], d[8:8 + d[7]]


def _arcs(node):
    """(label, is an end, next node) of each arc."""
    data, labels = _automaton()
    out, o = [], node
    while True:
        flags = data[o]; o += 1
        label = labels[flags & 31] if flags & 31 else data[o]
        o += not flags & 31
        target = None
        if not flags & 128:
            target = shift = 0
            while True:
                b = data[o]; o += 1
                target |= (b & 127) << shift; shift += 7
                if not b & 128:
                    break
        out.append((label, bool(flags & 32), target))
        if flags & 64:
            return [(l, end, o if t is None else t) for l, end, t in out]


@functools.cache
def forms(word):
    """What the form can be: {(basic form, tag)}, for example ("Haus", "SUB:NOM:PLU:NEU") for Häuser."""
    node = _arcs(0)[0][2]
    for b in word.encode() + b"_":
        node = next((n for l, _, n in _arcs(node) if l == b), 0) if node else 0
    out, todo, raw = set(), [(node, b"")] if node else [], word.encode()
    while todo:
        node, tail = todo.pop()
        for l, end, n in _arcs(node):
            t = tail + bytes([l])
            if end:
                change, tag = t.split(b"_", 1)
                out.add(((raw[:len(raw) - (change[0] - 65)] + change[1:]).decode(errors="replace"), tag.decode()))
            if n:
                todo.append((n, t))
    return out


def noun(word):
    """(genders, plurals) or None if it is in neither dictionary."""
    here = wiktionary().get(word, {}).get("n")
    singular = {t.split(":")[3] for base, t in forms(word) if base == word and t.startswith("SUB:NOM:SIN")}
    plural_only = any(t.startswith("SUB:NOM:PLU") for _, t in forms(word))
    if here is None and not singular and not plural_only:
        return None
    genders, plurals = here or (set(), set())
    return genders | {g[0].lower() for g in singular}, plurals


def compound(word):
    """(first part, noun at the end) of a word that is only made of known ones, such as Dienst + Plan."""
    for i in range(4, len(word) - 3):  # with shorter parts, Banhof would be a Hof
        head, tail = word[:i], word[i:].capitalize()
        if noun(tail) and any(noun(h) or forms(h.lower() + "en") for h in {head, re.sub("(s|n|en|es)$", "", head)} if len(h) > 2):
            return head, tail
    return None


@functools.cache
def more_forms():
    """The plurals, verb and adjective forms that the Wiktionary names."""
    return {part for kinds in wiktionary().values() for cells in kinds.values() for cell in cells for form in cell for part in form.split() if len(part) > 1}


@functools.cache
def known(word):
    """Is this a correct form of some word? At the start of a sentence every word has a capital letter."""
    listed = lambda w: w in OWN or w in wiktionary() or w in more_forms() or bool(forms(w))
    small = word[0].lower() + word[1:]
    if listed(word) or listed(small):
        return True
    if small.startswith(PREFIXES):  # separable verbs: mitkommst, hinunterzufahren
        rest = [small.removeprefix(p) for p in PREFIXES if small.startswith(p)]
        if any(t.startswith("VER") for r in rest for f in (r, r.removeprefix("zu")) if len(f) > 2 for _, t in forms(f)):
            return True
    endings = ("s", "es", "n", "en") if word[0].isupper() else ("e", "er", "es", "en", "em")
    if any(word.endswith(e) and (stem := word.removesuffix(e)) and len(stem) > 2 and
           (stem in more_forms() or set(wiktionary().get(stem, {})) & set("no" if word[0].isupper() else "ao")) for e in endings):
        return True
    return word[0].isupper() and compound(word) is not None


def misspelled(text):
    """Words of the text that are in no dictionary. Abbreviations such as ÖBB are fine."""
    return [w for w in re.findall(rf"(?<![\w'’-]){WORD}{{2,}}(?![\w'’-])", re.sub(r"[\[\]]", "", text)) if not w.isupper() and not known(w)]


def noun_problem(word, article, form):
    prefix, base, entry = "", word, noun(word)
    if entry is None and (parts := compound(word)):
        prefix, base = parts
        entry = noun(base)
    if entry is None:
        return "not in the dictionary"
    genders, plurals = entry
    if genders & set("mfn") and GENDER[article] not in genders and not (article == "die" and "Plural" in form):
        return f"article {article}, dictionary: {', '.join(sorted(genders))}"
    m = re.match(rf"die ({WORD}+)", form)
    if m and "Plural" not in form:
        plural = m[1]
        if prefix:
            plural = plural.removeprefix(prefix).capitalize()
        if plural not in plurals and not any(b == base and t.startswith("SUB:NOM:PLU") for b, t in forms(plural)):
            return f"plural {m[1]}, dictionary: {', '.join(sorted(plurals)) or 'none'}"


def verb_problem(word, form):
    clean = lambda s: re.sub(r"\b(sich|mich) ?|[!’]", "", s).strip()
    word, parts = clean(word), [clean(p) for p in re.sub(r"\(.*?\)|er/sie(/es)? |^(er|es) ", "", form).split(",")]
    entry = wiktionary().get(word, {}).get("v")
    if entry is None:
        return None if any(t.startswith("VER:INF") for _, t in forms(word)) else "not in the dictionary"
    if len(parts) != 3:
        return "three verb forms are needed"
    helper, _, participle = parts[2].partition(" ")
    for mine, right in zip((parts[0], parts[1], participle), entry):
        if right and mine not in map(clean, right):
            return f"form {mine}, dictionary: {', '.join(sorted(right))}"
    if entry[3] and {"hat": "haben", "ist": "sein"}.get(helper) not in entry[3] and not (helper == "ist" and word.endswith(AUSTRIAN_SEIN)):
        return f"{parts[2]}, dictionary: {', '.join(sorted(entry[3]))}"


def adjective_problem(word, form):
    entry = wiktionary().get(word, {}).get("a")
    if entry is None:
        return None if known(word) else "not in the dictionary"
    parts = [p.strip() for p in re.sub(r"\(.*?\)", "", form).split(",")]
    if not any(p.startswith("am ") for p in parts):
        return None
    mine = [{p for p in parts if not p.startswith("am ") and p != word}, {p.removeprefix("am ") for p in parts if p.startswith("am ")}]
    for m, right in zip(mine, entry):
        if m and right and not m <= {r.removeprefix("am ") for r in right} :
            return f"form {', '.join(sorted(m))}, dictionary: {', '.join(sorted(right - NONE)) or 'none'}"


def without_rare_plural(cols):
    """Where the Wiktionary says that a noun has no plural, german.dict may still list one that nobody uses (die Abwehren)."""
    plurals = wiktionary().get(cols[0], {}).get("n", [set(), set()])[1]
    if cols[2] == "noun" and plurals and plurals <= NONE and re.fullmatch(rf"die {WORD}+", cols[4]):
        return [*cols[:4], "kein Plural üblich", *cols[5:]]
    return cols


def problem(cols):
    """What is wrong with a row of words.txt, or None."""
    word, kind, article, form = cols[0], cols[2], cols[3], cols[4]
    reason = noun_problem(word, article, form) if kind == "noun" else verb_problem(word, form) if kind == "verb" \
        else adjective_problem(word, form) if kind == "adj" else None if known(word) else "not in the dictionary"
    if reason:
        return reason
    if wrong := misspelled(cols[8] + " " + cols[9]):
        return f"unknown word in its texts: {', '.join(wrong)}"


def build(dump):
    """Reads a dump of the German Wiktionary; takes about two minutes."""
    def cell(text, name):
        values = re.findall(rf"\|{name}(?: ?\d|\*+)*\s*=\s*([^\n|}}]*)", text)
        clean = [re.sub(r"<[^>]*>.*|'''?|\[|\]", "", v).strip().replace(";", ",") for v in values]
        return ";".join(sorted(set(v for v in clean if v)))
    rows, title, page = [], None, []
    for line in bz2.open(dump, "rt", encoding="utf-8"):
        if line.startswith("    <title>"):
            title = html.unescape(line[11:line.index("</title>")])
            page = [] if re.fullmatch(f"{WORD}{{2,12}}", title) else None
        elif title and page is not None:
            page.append(line)
            if "</page>" in line:
                rows += entry(title, html.unescape(re.sub(r"<text[^>]*>", "\n", "".join(page))), cell)
                title = None
    with gzip.GzipFile(WIKTIONARY, "wb", mtime=0) as f:
        f.write(("# From the German Wiktionary, https://de.wiktionary.org, license CC BY-SA 4.0. Made by dictionary.py\n" + "\n".join(sorted(rows)) + "\n").encode())
    print(f"{len(rows)} entries")


def entry(title, text, cell):
    kinds = {}
    for language in re.split(r"(?m)^== (?=[^=])", text):
        if "({{Sprache|Deutsch}})" not in language.split("\n")[0]:
            continue
        for part in re.split(r"(?m)^=== (?=[^=])", language)[1:]:
            types = set(re.findall(r"\{\{Wortart\|([^|}]*)\|Deutsch", part.split("\n")[0]))
            if types & {"Nachname", "Abkürzung", "Deklinierte Form", "Konjugierte Form"}:
                continue
            kind = "o" if types & {"Vorname", "Toponym", "Eigenname"} else "n" if "Substantiv" in types else "v" if "Verb" in types else "a" if "Adjektiv" in types else "o"
            kinds[kind] = kinds.get(kind, "") + part
    cells = {"n": ("Genus", "Nominativ Plural"), "v": ("Präsens_er, sie, es", "Präteritum_ich", "Partizip II", "Hilfsverb"), "a": ("Komparativ", "Superlativ"), "o": ()}
    return ["|".join([title, kind, *(cell(part, c) for c in cells[kind])]) for kind, part in kinds.items()]


if __name__ == "__main__":
    build(sys.argv[1])
