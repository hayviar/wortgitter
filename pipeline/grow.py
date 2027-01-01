"""Adds new content every day, after trends.py: words for the topics, exam areas and jobs, and grammar questions.

To keep the costs low, words, grammar and verb families take turns: each of them grows every third day.
Words: three of the 20 lists take turns, so each one grows about every three weeks. The words go to content/news-words.txt;
which exam area or job they belong to is in content/more-lists.txt.
Grammar: the level with the fewest added questions gets new ones in all its topics (content/more-grammar.txt). Questions
about forms are made from the words by grammar.py, those about prepositions are written by Claude. Then Claude answers all of them
in a second request without seeing the solutions. A question is only kept if exactly the expected option is right.
Verb families: new families and the missing verbs of a listed one, until all common verbs are there; then further meanings
(content/more-families.txt, same rows as families.txt), checked in the same way. Which verbs there are, their forms and what they mean
come from the German Wiktionary (verbs.txt); a row that does not agree with it is not used.
New words and all new sentences are also checked against dictionaries (dictionary.py) and for grammar mistakes (languagetool.py), and so are the wrong options for articles and plurals.
The three files begin with the date, also if it was not their turn, so each part runs once a day and is tried again by the next run if it failed.
"""
import collections, datetime, hashlib, json, os, random, re, sys
from typing import Literal

import dictionary, grammar, languagetool, trends
from trends import ROOT, ask, rows_of

LISTS, GRAMMAR, COLLECTION, FAMILIES = (ROOT / "content" / n for n in ("more-lists.txt", "more-grammar.txt", "news-words.txt", "more-families.txt"))
AREAS = {  # list: (what it is about, allowed themes). Same names as Topic, ExamArea and JobArea in the app.
    "TOPIC_EVERYDAY": ("everyday life: food, home, people, time", {"food", "home", "people", "time"}),
    "TOPIC_WORK": ("work, economy and education", {"work", "economy", "education"}),
    "TOPIC_TRAVEL": ("travel, transport and tourism", {"travel"}),
    "TOPIC_HEALTH": ("health and the body", {"health"}),
    "TOPIC_NATURE": ("nature, animals and weather", {"nature", "weather"}),
    "TOPIC_TECH": ("technology and science", {"tech", "science"}),
    "TOPIC_SPORT": ("sport and exercise", {"sport"}),
    "TOPIC_CULTURE": ("culture, music, art and traditions", {"culture"}),
    "TOPIC_LAW": ("law, rights, contracts and courts, levels A2 and B1", {"law"}),
    "EXAM_OFFICE": ("B1 exam topic: offices, forms and authorities, level B1 or A2", None),
    "EXAM_WORK": ("B1 exam topic: jobs and applying for one, level B1 or A2", None),
    "EXAM_HEALTH": ("B1 exam topic: health and going to the doctor, level B1 or A2", None),
    "EXAM_HOME": ("B1 exam topic: housing, shopping and money, level B1 or A2", None),
    "EXAM_SOCIETY": ("B1 exam topic: living together, state, media and environment, level B1 or A2", None),
    "JOB_CARE": ("a job in care for old or ill people", None),
    "JOB_HOSPITALITY": ("a job in a restaurant, café or hotel", None),
    "JOB_CLEANING": ("a job as a cleaner", None),
    "JOB_CONSTRUCTION": ("a job on a building site", None),
    "JOB_RETAIL": ("a job in a shop or supermarket", None),
    "JOB_CHILDCARE": ("a job in a kindergarten or after-school care", None),
}
LISTS_PER_DAY, WORDS_PER_LIST, B1_PER_LIST = 3, 4, 3
TOPICS = {"A1": "ARTICLE PLURAL PRESENT PERFECT CASES PREPOSITION".split(), "A2": "ARTICLE PLURAL PERFECT COMPARISON CASES PREPOSITION".split(),
          "B1": "ARTICLE PERFECT PAST COMPARISON CASES PREPOSITION".split()}
PER_TOPIC, TRIES = 5, 9  # questions to add per topic, and how many are checked to get them
VERBS_AT_ONCE, NEW_MEANINGS, LEAST_VERBS = 12, 3, 3  # LEAST_VERBS: a new family needs that many
MOST = 300  # added questions per topic and level; the phones load the whole file

WORDS_PROMPT = """You write vocabulary entries for a German crossword app. Learners live in Austria and are at level A1 to B1.

Write {count} new entries for each of these word lists:
{areas}

- topic: the number of the list the word is for. topic_label is empty.
- Choose the most useful words that are still missing. Mix nouns, verbs and adjectives.
- Level: the app has too few B1 words. For each list, at least {b1} of the {count} words are common B1 words, as in the usual word \
lists for the B1 exam; the others are A1 or A2. Give each word its true level; never call an easy word B1 to reach the number.
- Common words that people really use, not rare technical terms. No names, abbreviations or inflected forms.
- If one of these verbs fits a list, take one or two of them first, at their true level: {verbs}
- Rather return fewer words than ones that are not useful.
{rules}- Skip these words, the app already has them: {known}"""

PREP_RULES = {"ACC": "für, um, durch, gegen, ohne + Akkusativ", "DAT": "aus, bei, mit, nach, seit, von, zu + Dativ", "WHERE": "place, Wo? + Dativ",
              "WHERETO": "movement, Wohin? + Akkusativ with in, an, auf, über, unter, vor, hinter, neben, zwischen", "GO": "nach or zu for a destination",
              "TIME": "time", "GEN": "während, wegen, trotz, statt, innerhalb, außerhalb + Genitiv (only B1)",
              "VERB": "fixed preposition of a verb or adjective (only A2 and B1)"}
PREP_PROMPT = """You write exercises about German prepositions for learners in Austria at level {level}. Write {count} new ones.

- sentence: one natural everyday sentence in easy German at level {level}, up to 80 characters, with the preposition in [square brackets]. \
Contracted forms such as im, am, zum, ins are fine. No names of real people.
- wrong: three other prepositions that are clearly wrong in this sentence. Neither grammar nor meaning may allow them, not even in \
Austrian or spoken German, and none may make the sentence offensive. Prefer mistakes that learners really make.
- rule: one of these:
{rules}
- detail: a short German note like in the examples.
- en, ar, uk, id: natural translation into English, Modern Standard Arabic, Ukrainian and Indonesian.
- Vary the prepositions and rules. Every sentence must differ clearly from the existing ones.

Examples (sentence|wrong|rule|detail):
{examples}

Existing sentences: {known}"""

FAMILY_PROMPT = """You extend a list of German verb families for learners in Austria at level A1 to B1: basic verbs that get another meaning with a prefix.

Write new entries, each for one meaning of one verb:
{tasks}

- Take the verbs and meanings only from the dictionary below. For each verb take the meaning that people hear most in everyday life. \
Leave out rare, technical, vulgar or dated meanings. At most one entry per verb.
- base: the basic verb. prefix: the prefix without a hyphen.
- splits: true if the prefix is separable in the meaning given. aux: hat or ist, as used in Austria, for this meaning.
- level: the true level, A1, A2 or B1; also B1 if the verb is harder.
- en, ar, uk, id: the meaning, short, clearly different from the listed meanings of the same verb, in English (with "to"), Modern Standard Arabic (third person singular), Ukrainian (infinitive) and Indonesian.
- sentence: one natural everyday sentence in easy German, up to 80 characters, with this verb in this meaning. Only the prefix is in [square brackets], \
where it stands: "Ich mache die Tür [zu]." or "Willst du [mit]machen?" or "Ich [ver]stehe dich." Not a form with ge or zu between prefix and verb. \
No names of real people.
- wrong: three other prefixes that are clearly wrong in this sentence. None may give a sentence that is possible with another meaning, and none may be offensive. \
For a verb that does not split, take other prefixes that do not split.
- similar: verbs of the same family whose meaning is close to this one, so that both could be accepted as its translation; usually empty.
- use: how the verb is used in this meaning, in German, up to 40 characters, for example "mit jemandem umgehen", "sich umziehen", \
"einen Termin ausmachen". Empty if it needs nothing special.
- sentence_en, sentence_ar, sentence_uk, sentence_id: natural translations of the sentence.

Examples (prefix|level|t = splits, u = does not|aux|en|ar|uk|id|sentence|wrong|translations|similar|use):
{examples}

What these families have so far, do not repeat a meaning:
{known}

Dictionary (prefix|t or u|present|past|participle|auxiliary|meanings):
{source}"""

CHECK_PROMPT = """You check exercises for learners of German. For each question, find ALL options that are correct in the gap ___.

- An option is correct if it gives a grammatical and sensible German sentence or form, also if it is a less common variant, or only usual in \
Austria. Think of nouns with two genders or two plurals, singular and plural with the same form, verbs with haben and sein, and \
prepositions that are possible with another meaning.
- If a meaning is given in (= …), only options that fit this meaning are correct.
- If a question asks what a verb means, the options are English meanings. Every one that fits the verb in this sentence is correct.
- "→" asks for a form of the word: plural, er/sie/es in the present, perfect or past, or comparative and superlative.
- correct: every correct option, written exactly as given. Empty if there is none or if the question itself has a mistake.
- case: for a question whose options are articles in a sentence, the case of the noun (N, A, D or G); otherwise empty.

{questions}"""


def day():
    return str(datetime.date.today())


def turn():
    """Counts the turns of a part, which comes every third day."""
    return trends.today() // 3


def done(path):
    return path.exists() and path.read_text("utf-8").startswith(f"# {day()}\n")


def write(path, rows):
    path.write_text("\n".join([f"# {day()}", *rows]) + "\n", "utf-8")


# --- Words ---

def areas_today(ordinal):
    names = list(AREAS)
    return [names[(ordinal * LISTS_PER_DAY + i) % len(names)] for i in range(LISTS_PER_DAY)]


def family_verbs(known):
    """Verbs of content/families.txt that are short enough for a grid but not in the word list yet."""
    out, base, have = [], "", {l.split("|")[0] for l in known}
    for l in rows_of(ROOT / "content/families.txt") + rows_of(FAMILIES):
        c = l.split("|")
        if l[0] == "=":
            base = c[0][1:]
        elif l[0] != "~" and c[0] + base not in have and len(c[0] + base) <= 10:
            have.add(c[0] + base)  # further meanings have rows of their own
            out.append(f"{c[0]}{base} ({c[1]})")
    return out


def write_words(areas, known, client=None):
    """New rows, each with the list it is for."""
    listed = "\n".join(f"{i}. {AREAS[a][0]}" + (f" (theme: {' or '.join(sorted(AREAS[a][1]))})" if AREAS[a][1] else "") for i, a in enumerate(areas))
    prompt = WORDS_PROMPT.format(count=WORDS_PER_LIST, b1=B1_PER_LIST, areas=listed, rules=trends.RULES, verbs=", ".join(family_verbs(known)) or "none", known=", ".join(l.split("|")[0] for l in known))
    text = ask(prompt, trends.entries_model(), client)
    out, count = [], collections.Counter()
    area = {e["word"].strip(): areas[e["topic"]] for e in json.loads(text)["entries"] if 0 <= e["topic"] < len(areas)}
    for row in trends.build_rows(text, [{"url": ""} for _ in areas], known):
        c = row.split("|"); a = area[c[0]]
        fits = c[5] in AREAS[a][1] if AREAS[a][1] else not (a.startswith("EXAM") and c[1] == "A1")
        if fits and count[a] < WORDS_PER_LIST:
            count[a] += 1
            out.append((a, row))
    return out


def add_words():
    lexicon, collection = rows_of(ROOT / "content/words.txt"), rows_of(COLLECTION)
    new = write_words(areas_today(turn()), lexicon + collection)
    lists = {l.split("|")[0]: l.split("|")[1].split(", ") for l in rows_of(LISTS)}
    for a, row in new:
        if not a.startswith("TOPIC"):  # the theme says which topic a word belongs to
            lists.setdefault(a, []).append(row.split("|")[0])
    trends.write_collection(COLLECTION, trends.collect_words(collection, [r for _, r in new], lexicon))
    write(LISTS, [f"{a}|{', '.join(ws)}" for a, ws in lists.items()])
    print("New words: " + ", ".join(f"{r.split('|')[0]} ({a})" for a, r in new))


# --- Grammar ---

def word_of(row):
    c = row.split("|")
    return dict(word=c[0], level=c[1], kind=c[2], article=c[3], form=c[4], sentence=c[9])


def possible_cases(w):
    """The article before the word in its sentence, and the cases it can stand for."""
    m = re.search(r"\b(\w+) \[", w["sentence"])
    shown = m[1].lower() if m else ""
    if w["kind"] != "noun" or not re.fullmatch("der|die|das|den|dem|ein|eine|einen|einem|einer|des|eines", shown):
        return ""
    return "".join(c for c, f in zip("NADG", grammar.FORMS[(w["article"], int(shown[0] == "d"))].split()) if f == shown)


def form_question(topic, level, w):
    """A question like those in grammar.txt, or None if the word is not suited."""
    form = re.sub(r" \(.*?\)", "", w["form"]).removeprefix("er/sie ")
    fits = {"ARTICLE": w["kind"] == "noun", "PLURAL": w["kind"] == "noun" and re.fullmatch(r"die \w+", form), "CASES": possible_cases(w),
            "COMPARISON": w["kind"] == "adj" and re.fullmatch(r"\w+, am \w+", form)}.get(topic, w["kind"] == "verb" and re.fullmatch(r"\w+( \w+)?, \w+( \w+)?, (hat|ist) \w+", form))
    if not fits:
        return None
    try:
        if topic == "CASES":
            q = grammar.case(w, possible_cases(w)[0], re.sub(r"(\w+) \[(\w+)\]", r"[\1] \2", w["sentence"]))
        else:
            q = {"ARTICLE": grammar.article, "PLURAL": grammar.plural, "PRESENT": grammar.present, "PERFECT": grammar.perfect, "PAST": grammar.past,
                 "COMPARISON": grammar.superlative if level == "B1" else grammar.comparative}[topic]({**w, "form": form})
    except (AssertionError, IndexError, ValueError, TypeError):  # a form these rules do not know
        return None
    question, right, wrong, rule, detail = q
    genders, plurals = dictionary.noun(w["word"]) or (set(), set())
    if topic == "ARTICLE" and any(dictionary.GENDER[a] in genders for a in wrong) or topic == "PLURAL" and plurals & set(wrong):
        return None  # der or das Joghurt: a wrong option would be right too
    return [level, topic, w["word"], question, right, ";".join(wrong), rule, detail, "", "", "", ""]


def form_questions(level, topic, words, used, rnd):
    """Words of this level first, then easier ones. Each word is asked once per topic."""
    pool = [w for w in words if w["level"] <= level and w["word"] not in used]
    rnd.shuffle(pool)
    pool.sort(key=lambda w: w["level"], reverse=True)
    if topic == "CASES":  # an article at the start of the sentence is nearly always the nominative
        pool.sort(key=lambda w: bool(re.match(r"\w+ \[", w["sentence"])))
    return [q for w in pool if (q := form_question(topic, level, w))][:TRIES]


def preposition_model():
    from pydantic import BaseModel, ConfigDict

    class Item(BaseModel):
        model_config = ConfigDict(extra="forbid")
        sentence: str
        wrong: list[str]
        rule: Literal["ACC", "DAT", "WHERE", "WHERETO", "GO", "TIME", "GEN", "VERB"]
        detail: str
        en: str
        ar: str
        uk: str
        id: str

    class Items(BaseModel):
        model_config = ConfigDict(extra="forbid")
        items: list[Item]

    return Items


def write_prepositions(level, known, client=None):
    lines = [l for l in rows_of(ROOT / "content/prepositions.txt") if l.startswith(level + "|")]
    prompt = PREP_PROMPT.format(level=level, count=TRIES, rules="\n".join(f"  {k}: {v}" for k, v in PREP_RULES.items()),
                                examples="\n".join("|".join(l.split("|")[1:5]) for l in lines[::4]), known=" / ".join(sorted(known)))
    out, seen = [], set(known)
    for i in preposition_model().model_validate_json(ask(prompt, preposition_model(), client)).items:
        gaps = re.findall(r"\[(\w+)\]", i.sentence)
        question = re.sub(r"\[\w+\]", "___", i.sentence.strip())
        wrong = [w.strip() for w in i.wrong]
        cells = [question, i.detail.strip(), *(t.strip() for t in (i.en, i.ar, i.uk, i.id))]
        if len(gaps) != 1 or dictionary.misspelled(i.sentence) or languagetool.mistakes(i.sentence) or len(set(wrong)) != 3 or gaps[0] in wrong or question in seen or len(question) > 100 \
                or not all(re.fullmatch("[a-zäöüß]+", w) for w in [*wrong, *gaps]) or not all(cells) or any(s in c for c in cells for s in "|\n[]"):
            print(f"Skipped: {i.sentence}", file=sys.stderr)
            continue
        seen.add(question)
        name = gaps[0] + "-" + hashlib.sha256(question.encode()).hexdigest()[:8]  # part of the saved progress, so it never changes
        out.append([level, "PREPOSITION", name, question, gaps[0], ";".join(wrong), "PREP_" + i.rule, *cells[1:]])
    return out


def check_model():
    from pydantic import BaseModel, ConfigDict

    class Answer(BaseModel):
        model_config = ConfigDict(extra="forbid")
        number: int
        correct: list[str]
        case: Literal["N", "A", "D", "G", ""]

    class Answers(BaseModel):
        model_config = ConfigDict(extra="forbid")
        answers: list[Answer]

    return Answers


def checked(rows, words, rnd, client=None):
    """Only the rows for which Claude, without knowing the solution, finds the same single right option."""
    def shown(i, r):
        options = [r[4], *r[5].split(";")]
        rnd.shuffle(options)
        tense = {"PRESENT": " (Präsens)", "PERFECT": " (Perfekt)", "PAST": " (Präteritum)"}.get(r[1], "")  # the app names it above the question
        return f"{i}. {r[3]}{tense}   Options: {' / '.join(options)}"
    text = ask(CHECK_PROMPT.format(questions="\n".join(shown(i, r) for i, r in enumerate(rows))), check_model(), client)
    answers = {a.number: a for a in check_model().model_validate_json(text).answers}
    by_name, good = {w["word"]: w for w in words}, []
    for i, r in enumerate(rows):
        a = answers.get(i)
        ok = a is not None and [c.strip() for c in a.correct] == [r[4]]
        if ok and r[1] == "CASES":  # "die" can be two cases; the answer tells which rule to show
            ok = a.case != "" and a.case in possible_cases(by_name[r[2]]) and (a.case != "G" or r[0] == "B1")
            r = [*r[:6], f"CASE_{a.case}", *r[7:]]
        if ok:
            good.append(r)
        else:
            print(f"Dropped: {r[3]} {r[4]} / {r[5]}, checked: {a and a.correct}", file=sys.stderr)
    return good


def add_grammar():
    old = [r.split("|") for r in rows_of(GRAMMAR)]
    every = [r.split("|") for r in rows_of(ROOT / "content/grammar.txt")] + old
    words = [word_of(r) for r in rows_of(ROOT / "content/words.txt") + rows_of(COLLECTION)]
    size = collections.Counter((r[0], r[1]) for r in old)
    level = min(TOPICS, key=lambda l: sum(size[l, t] for t in TOPICS[l]))
    rnd, rows = random.Random(day()), []
    for topic in TOPICS[level]:
        if size[level, topic] >= MOST:
            continue
        if topic == "PREPOSITION":
            rows += write_prepositions(level, {r[3] for r in every if r[1] == topic})
        else:
            rows += form_questions(level, topic, words, {r[2] for r in every if r[1] == topic}, rnd)
    count, new = collections.Counter(), []
    for r in checked(rows, words, rnd) if rows else []:
        if count[r[1]] < PER_TOPIC:
            count[r[1]] += 1
            new.append(r)
    write(GRAMMAR, ["|".join(r) for r in old + new])
    print(f"New grammar questions for {level}: {dict(count)}")


# --- Verb families ---

def families_of(*paths):
    """Basic verb: (its line, the lines of its members)."""
    out, base = {}, None
    for l in (l for p in paths for l in rows_of(p)):
        if l[0] == "=":
            base = l[1:].split("|")[0]
            out.setdefault(base, (l, []))
        elif l[0] != "~":
            out[base][1].append(l)
    return out


def verbs_source():
    """The dictionary: basic verb: (its line, the lines of its verbs), most useful families first."""
    return families_of(ROOT / "pipeline/verbs.txt")


def in_source(row, base, head, source):
    """The dictionary has this verb with these forms. For stehen it names haben, but Austria uses sein."""
    c = row.split("|")
    return base in source and source[base][0] == head and any(
        s[:2] == [c[0], c[2]] and ({"hat": "haben", "ist": "sein"}[c[3]] in s[5] or base == "stehen") for s in (l.split("|") for l in source[base][1]))


def family_model():
    from pydantic import BaseModel, ConfigDict

    class Verb(BaseModel):
        model_config = ConfigDict(extra="forbid")
        base: str
        prefix: str
        splits: bool
        aux: Literal["hat", "ist"]
        level: Literal["A1", "A2", "B1"]
        en: str
        ar: str
        uk: str
        id: str
        sentence: str
        wrong: list[str]
        similar: list[str]
        use: str
        sentence_en: str
        sentence_ar: str
        sentence_uk: str
        sentence_id: str

    class Verbs(BaseModel):
        model_config = ConfigDict(extra="forbid")
        verbs: list[Verb]

    return Verbs


def family_row(v, source, level=None):
    """(basic verb, its line, the member's line), or None if something does not fit."""
    word = "[a-zäöüß]+"
    base, prefix, wrong = v.base.strip(), v.prefix.strip(), [w.strip() for w in v.wrong]
    cells = [t.strip() for t in (v.en, v.ar, v.uk, v.id, v.sentence, v.sentence_en, v.sentence_ar, v.sentence_uk, v.sentence_id)]
    sentence, use = cells[4], v.use.strip()
    ok = base in source and all(re.fullmatch(word, x) for x in [prefix, *wrong]) \
        and len(set(wrong)) == 3 and prefix not in wrong and all(cells) and not any(s in c for c in [*cells, use] for s in "|\n_") \
        and re.findall(r"\[(.*?)\]", sentence) == [prefix] and sentence.count("[") == 1 and len(sentence) <= 100 \
        and not any("[" in c for i, c in enumerate(cells) if i != 4) and "[" not in use and len(use) <= 50 \
        and all(re.search("[\u0600-\u06ff]", cells[i]) for i in (1, 6)) and all(re.search("[\u0400-\u04ff]", cells[i]) for i in (2, 7)) \
        and (v.splits or re.search(rf"\[{prefix}\]\w", sentence)) and not dictionary.misspelled(sentence) and not languagetool.mistakes(sentence)
    if not ok:
        return None
    similar = ";".join(s.strip() for s in v.similar if re.fullmatch(word, s.strip()) and s.strip().endswith(base) and s.strip() != prefix + base)
    row = "|".join([prefix, level or v.level, "t" if v.splits else "u", v.aux, *cells[:5], ";".join(wrong), *cells[5:], similar, use])
    return (base, source[base][0], row) if in_source(row, base, source[base][0], source) else None


def family_questions(base, head, row, others=()):
    """What the second request has to find out: the prefix, the present, the perfect, and which of its meanings the verb has here
    if there are [others]. Same cells as a grammar row; the third one is the row itself."""
    c, (_, present, _, participle) = row.split("|"), head.split("|")
    prefix, verb, other = c[0], c[0] + base, {"hat": "ist", "ist": "hat"}[c[3]]
    apart, joined = f"{present} {prefix}", prefix + present
    bare = participle.removeprefix("ge")
    good, bad = (prefix + participle, prefix + bare) if c[2] == "t" else (prefix + bare, prefix + participle)
    if good == bad:  # studiert
        bad = "ge" + good
    q = lambda question, right, *wrong: ["", "FAMILY", row, question, right, ";".join(wrong)]
    out = [q(f"{c[8].replace(f'[{prefix}]', '___')} (= {c[10]})", prefix, *c[9].split(";")),
           q(f"{verb} (= {c[4]}) → er ___", *((apart, joined) if c[2] == "t" else (joined, apart))),
           q(f"{verb} (= {c[4]}) → er ___", f"{c[3]} {good}", f"{other} {good}", f"{c[3]} {bad}")]
    if others:
        plain = lambda t: t.replace(";", ",")  # ; stands between the options
        out.append(q(f"{re.sub('[][]', '', c[8])} What does {verb} mean here? ___", plain(c[4]), *map(plain, others)))
    return out


def missing_verbs(families, source):
    """Basic verb: its verbs that the dictionary has and we do not, the most common ones first."""
    have = {b: {r.split("|")[0] for r in rows} for b, (_, rows) in families.items()}
    return {b: list(dict.fromkeys(p + b for p in (l.split("|")[0] for l in rows) if p not in have.get(b, ()))) for b, (_, rows) in source.items()}


def family_jobs(families, source, today):
    """What to write today: (basic verbs, the verbs wanted; none: further meanings of listed verbs). A verb that is refused by the
    checks comes again when it is the turn of its family, so it never holds up the others."""
    missing = {b: v for b, v in missing_verbs(families, source).items() if v}
    new, old = [b for b in missing if b not in families][:5], [b for b in missing if b in families]
    many = [b for b in old if len(missing[b]) > 3]
    jobs = []
    if new:  # small families together
        bases, wanted = [], []
        for b in new[today % len(new):] + new[:today % len(new)]:
            if not wanted or len(wanted) + len(missing[b]) <= VERBS_AT_ONCE:
                bases.append(b); wanted += missing[b][:VERBS_AT_ONCE]
        jobs.append((bases, wanted))
    if many:
        b = many[today % len(many)]
        jobs.append(([b], missing[b][:VERBS_AT_ONCE]))
    if len(jobs) < 2 and old:  # single verbs of several families
        few = list(dict.fromkeys(old[(today * 5 + i) % len(old)] for i in range(5)))
        jobs.append((few, [v for b in few for v in missing[b][:3]][:VERBS_AT_ONCE]))
    elif len(jobs) < 2:
        names = [b for b in families if b in source]
        jobs.append(([names[(today * 5 + i) % len(names)] for i in range(min(5, len(names)))], []))
    return jobs


def write_families(families, bases, wanted, levels, source, rnd, client=None):
    """New (basic verb, its line, member line) that passed the second request, for one of the family_jobs."""
    tasks = f"- one entry for each of these verbs: {', '.join(wanted)}. Leave out only those that hardly anybody uses." if wanted else \
        f"- up to {NEW_MEANINGS} for listed verbs of different families that have another common meaning, for example umgehen (geht um = to deal with, " \
        "umgeht = to avoid). Rather return none than a meaning that learners up to B1 do not need or that hardly differs from a listed one."
    meanings = {}  # verb: its English meanings so far
    for base, (_, rows) in families.items():
        for c in (r.split("|") for r in rows):
            meanings.setdefault(c[0] + base, []).append(c[4])
    lines = [l for l in rows_of(ROOT / "content/families.txt") if l[0] not in "=~"]
    known = "\n".join(f"{b}: " + "; ".join(f"{v} ({' / '.join(meanings[v])})" for v in dict.fromkeys(r.split("|")[0] + b for r in families.get(b, ("", []))[1])) for b in bases)
    text = ask(FAMILY_PROMPT.format(tasks=tasks, examples="\n".join(lines[::18]), known=known, source="\n".join("\n".join([source[b][0], *source[b][1]]) for b in bases)), family_model(), client)
    seen, found = set(), []
    for v in family_model().model_validate_json(text).verbs:
        verb = v.prefix.strip() + v.base.strip()
        row = family_row(v, source, None if verb in meanings else levels.get(verb))
        if not row or verb in seen or row[0] not in bases or verb not in (wanted or meanings) or row[2].split("|")[4] in meanings.get(verb, []):
            print(f"Skipped: {verb}: {v.sentence}", file=sys.stderr)
            continue
        seen.add(verb)
        found.append((row, family_questions(*row, meanings.get(verb, []))))
    questions = [q for _, qs in found for q in qs]
    right = collections.Counter(q[2] for q in checked(questions, [], rnd, client)) if questions else {}
    good = [r for r, qs in found if right[r[2]] == len(qs)]
    size = collections.Counter(r[0] for r in good)
    return [r for r in good if r[0] in families or size[r[0]] >= LEAST_VERBS]


def add_families():
    families, added, source = families_of(ROOT / "content/families.txt", FAMILIES), families_of(FAMILIES), verbs_source()
    levels = {l.split("|")[0]: l.split("|")[1] for l in rows_of(ROOT / "content/words.txt") + rows_of(COLLECTION)}
    new, failed = [], None
    for bases, wanted in family_jobs(families, source, turn()):
        try:
            new += write_families(families, bases, wanted, levels, source, random.Random(day()))
        except Exception as e:  # what the other one brings is still used
            failed = e
            print(f"::warning::{', '.join(bases)}: {e}")
    if failed and not new:
        raise failed
    for base, head, row in new:
        added.setdefault(base, (head, []))[1].append(row)
    write(FAMILIES, [l for head, rows in added.values() for l in (head, *rows)])
    print("New verbs: " + ", ".join(f"{row.split('|')[0]}{base} ({row.split('|')[4]})" for base, _, row in new))
    left = missing_verbs(families_of(ROOT / "content/families.txt", FAMILIES), source)
    print(f"{sum(map(len, left.values()))} common verbs are still missing")


def main():
    if not os.environ.get("ANTHROPIC_API_KEY"):
        return print("No ANTHROPIC_API_KEY, nothing added.")  # the news words are still saved
    for i, (path, part) in enumerate(((LISTS, add_words), (GRAMMAR, add_grammar), (FAMILIES, add_families))):
        if done(path):
            print(f"{path.name} is from today already")
            continue
        if trends.today() % 3 != i:
            write(path, rows_of(path))
            continue
        try:
            part()
        except Exception as e:  # the next run tries again
            print(f"::warning::{path.name} was not updated: {e}")


if __name__ == "__main__":
    main()
