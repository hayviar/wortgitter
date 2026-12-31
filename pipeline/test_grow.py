import json, random, re, tempfile, types, unittest
from pathlib import Path
from unittest import mock
import grow, trends


def client(*replies):
    """Answers with the given texts in turn and keeps the prompts."""
    left, sent = list(replies), []
    def create(**k):
        sent.append(k["messages"][0]["content"])
        r = left.pop(0)
        return types.SimpleNamespace(stop_reason="end_turn", content=[types.SimpleNamespace(type="text", text=json.dumps(r(sent[-1]) if callable(r) else r))])
    return types.SimpleNamespace(beta=types.SimpleNamespace(messages=types.SimpleNamespace(create=create))), sent


WORDS = [grow.word_of(r) for r in trends.rows_of(grow.ROOT / "content/words.txt")]
WORD = {w["word"]: w for w in WORDS}
ENTRY = dict(word="Piste", level="A2", kind="noun", article="die", form="die Pisten", theme="sport", en="slope", ar="منحدر", definition="Dort fährt man Ski.",
             sentence="Die [Piste] ist offen.", sentence_en="It is open.", sentence_ar="مفتوح.", uk="траса", sentence_uk="Відкрита.", id="lintasan",
             sentence_id="Buka.", synonyms=[], topic=0, topic_label="")
VERB = dict(base="machen", prefix="ab", splits=True, aux="hat", level="A2", en="to agree", ar="يتفق", uk="домовлятися",
            id="menyepakati", sentence="Wir machen einen Termin [ab].", wrong=["zu", "auf", "mit"], similar=["zumachen", "Unsinn"], use="einen Termin abmachen", sentence_en="We agree on a date.",
            sentence_ar="نتفق.", sentence_uk="Ми домовляємося.", sentence_id="Kami sepakat.")
PREP = dict(sentence="Sie fährt [mit] dem Rad.", wrong=["für", "um", "durch"], rule="DAT", detail="mit + Dativ", en="e", ar="a", uk="u", id="i")


class Tests(unittest.TestCase):
    def test_every_list_gets_its_turn(self):
        self.assertEqual(set(grow.AREAS), {a for d in range(700000, 700007) for a in grow.areas_today(d)})

    def test_words_go_to_their_list(self):
        lex = [r for r in trends.rows_of(grow.ROOT / "content/words.txt") if not r.startswith(("Piste|", "Trainer|", "Lawine|"))]
        e = lambda w, **k: {**ENTRY, "word": w, "sentence": f"Die [{w}] ist da.", **k}
        c, sent = client({"entries": [e("Piste"), e("Trainer", article="der", form="die Trainer", theme="work"), e("Lawine", form="die Lawinen", topic=2), e("Schnee", topic=2), e("Klobürste", form="die Klobürsten", topic=1, level="A1")]})
        rows = grow.write_words(["TOPIC_SPORT", "EXAM_WORK", "JOB_CARE"], lex, c)
        self.assertEqual([("TOPIC_SPORT", "Piste"), ("JOB_CARE", "Lawine")], [(a, r.split("|")[0]) for a, r in rows])  # wrong theme, known, too easy
        self.assertIn("0. sport and exercise (theme: sport)", sent[0]); self.assertIn("at least 3 of the 4 words are common B1", sent[0])

    def test_form_questions(self):
        q = lambda t, l, w: grow.form_question(t, l, WORD[w])
        self.assertEqual(["Kinder", "hat gekauft"], [q("PLURAL", "A1", "Kind")[4], q("PERFECT", "A1", "kaufen")[4]])
        self.assertNotIn("ü", q("PLURAL", "A1", "Feuer")[5])  # eu never gets an umlaut
        self.assertIsNone(q("PLURAL", "A1", "kaufen")); self.assertIsNone(q("CASES", "A1", "gehen")); self.assertIsNone(q("COMPARISON", "A2", "Kind"))
        for level, topics in grow.TOPICS.items():
            for t in topics:
                if t != "PREPOSITION":
                    rows = grow.form_questions(level, t, WORDS, {"Kind"}, random.Random(1))
                    self.assertEqual(grow.TRIES, len(rows), (level, t))
                    for r in rows:
                        self.assertEqual(12, len(r)); self.assertNotEqual("Kind", r[2]); self.assertEqual(1, r[3].count("___")); self.assertNotIn(r[4], r[5].split(";"))

    def test_prepositions_are_checked(self):
        bad = [{**PREP, "sentence": "Ohne Lücke."}, {**PREP, "wrong": ["mit", "um", "für"]}, {**PREP, "wrong": ["um", "für"]}, {**PREP, "uk": " "},
               {**PREP, "sentence": "Er | geht [mit] ihr."}, {**PREP, "sentence": "Schon da [mit] ihr."}]
        rows = grow.write_prepositions("A2", {"Schon da ___ ihr."}, client({"items": [PREP, PREP, *bad]})[0])
        self.assertEqual(1, len(rows)); self.assertRegex(rows[0][2], r"^mit-[0-9a-f]{8}$")
        self.assertEqual(["Sie fährt ___ dem Rad.", "mit", "für;um;durch", "PREP_DAT", "mit + Dativ", "e", "a", "u", "i"], rows[0][3:])

    def test_only_clear_questions_are_kept(self):
        rows = [grow.form_question("PLURAL", "A1", WORD[w]) for w in ("Kind", "Haus", "Buch")] + \
            [["A2", "CASES", "Panne", "Wir hatten ___ Panne. (die Panne)", "eine", "einer;ein;einen", "CASE_N", "x", "", "", "", ""]]
        words = WORDS + [dict(word="Panne", level="A2", kind="noun", article="die", form="", sentence="Wir hatten eine [Panne].")]
        a = lambda n, *c, case="": dict(number=n, correct=list(c), case=case)
        c, sent = client({"answers": [a(0, "Kinder"), a(1, "Häuser", "Hause"), a(3, "eine", case="A")]})  # no answer for the third
        kept = grow.checked(rows, words, random.Random(1), c)
        self.assertEqual(["Kind", "Panne"], [r[2] for r in kept]); self.assertEqual("CASE_A", kept[1][6])
        self.assertNotIn("solution", sent[0].lower())
        c, sent = client({"answers": []}); grow.checked([grow.form_question("PAST", "B1", WORD["wählen"])], WORDS, random.Random(1), c); self.assertIn("(Präteritum)", sent[0])
        for wrong in ("G", ""):  # not possible for this article, or missing
            self.assertEqual([], grow.checked(rows[3:], words, random.Random(1), client({"answers": [a(0, "eine", case=wrong)]})[0]))

    def test_a_day_of_grammar(self):
        def solve(prompt):  # the right options are known from the real rows
            return {"answers": [dict(number=int(n), correct=[o for o in opts.split(" / ") if (re.sub(r" \((Präsens|Perfekt|Präteritum)\)$", "", q), o) in right], case=case.get(q, "")) for n, q, opts in re.findall(r"^(\d+)\. (.*?)   Options: (.*)$", prompt, re.M)]}
        right, case, real = set(), {}, grow.checked
        def spy(rows, words, rnd, client=None):
            right.update((r[3], r[4]) for r in rows); case.update({r[3]: r[6][-1] for r in rows if r[1] == "CASES"}); return real(rows, words, rnd, client)
        with tempfile.TemporaryDirectory() as d, mock.patch.object(grow, "GRAMMAR", Path(d, "g.txt")), mock.patch.object(grow, "checked", spy):
            for level in ("A1", "A2", "B1", "A1"):
                before = len(trends.rows_of(grow.GRAMMAR))
                items = {"items": [{**PREP, "sentence": f"Zahl {before} fährt [mit] dem Rad {i}."} for i in range(9)]}
                c, _ = client(items, solve)
                with mock.patch.object(grow, "ask", lambda p, m, client=None: trends.ask(p, m, c)):
                    grow.add_grammar()
                rows = [r.split("|") for r in trends.rows_of(grow.GRAMMAR)]
                new = rows[before:]
                self.assertEqual({level}, {r[0] for r in new}); self.assertEqual({t: 5 for t in grow.TOPICS[level]}, {t: sum(r[1] == t for r in new) for t in grow.TOPICS[level]})
                self.assertEqual(len(rows), len({tuple(r[:3]) for r in rows})); self.assertTrue(grow.done(grow.GRAMMAR))

    def test_verb_families(self):
        fam = grow.families_of(grow.ROOT / "content/families.txt")
        def solve(*wrong):  # answers like the real rows, except for the given verbs
            return lambda prompt: {"answers": [dict(number=int(n), correct=[o for o in opts.split(" / ") if (q, o) in right and not any(w in q for w in wrong)], case="")
                                               for n, q, opts in re.findall(r"^(\d+)\. (.*?)   Options: (.*)$", prompt, re.M)]}
        right, real = set(), grow.checked
        def spy(rows, *a):
            right.update((r[3], r[4]) for r in rows); return real(rows, *a)
        source = grow.verbs_source()
        new = [{**VERB, "base": "heben", "prefix": p, "sentence": f"Er hebt es [{p}].", "wrong": ["um", "vor", "los"]} for p in ("auf", "ab", "an")]
        deal = {**VERB, "base": "gehen", "prefix": "um", "aux": "ist", "en": "to go round", "sentence": "Ein Virus geht [um].", "wrong": ["ab", "zu", "an"]}
        bad = [{**VERB, "prefix": "zu", "en": "to close", "sentence": "Mach [zu]!", "wrong": ["um", "ab", "an"]}, {**VERB, "prefix": "vor"}, {**VERB, "prefix": "an", "sentence": "Mach [an]!", "ar": "x"},
               {**VERB, "prefix": "auf", "splits": False, "sentence": "Er [auf]macht."}, {**VERB, "prefix": "aus", "aux": "ist", "sentence": "Es macht [aus].", "wrong": ["um", "ab", "an"]},
               {**VERB, "base": "stellen", "prefix": "ab", "sentence": "Er stellt es [ab]."}, {**VERB, "base": "legen", "prefix": "quer", "sentence": "Er legt es [quer]."}]
        run = lambda verbs, bases, wanted, *wrong: grow.write_families(fam, bases, wanted, {"abmachen": "B1"}, source, random.Random(1), client({"verbs": verbs}, solve(*wrong))[0])
        names = lambda rows: [r[2].split("|")[0] + r[0] for r in rows]
        lift = ["aufheben", "abheben", "anheben"]
        with mock.patch.object(grow, "checked", spy):
            rows = run([VERB, *bad, *new], ["machen"], ["abmachen", "vormachen", "anmachen"]) + run([VERB, *new], ["heben"], lift)
            self.assertEqual(["abmachen", *lift], names(rows))
            self.assertEqual("ab|B1|t|hat|to agree|يتفق|домовлятися|menyepakati|Wir machen einen Termin [ab].|zu;auf;mit|We agree on a date.|نتفق.|Ми домовляємося.|Kami sepakat.|zumachen|einen Termin abmachen", rows[0][2])
            self.assertEqual("=heben|hebt|hob|gehoben", rows[1][1])
            self.assertEqual([], run(new, ["heben"], lift, "anheben"))  # too few for a new family
            self.assertEqual(["umgehen"], names(run([VERB, deal], ["machen", "gehen"], [])))  # abmachen is not listed yet, so it is no further meaning
            self.assertEqual([], run([VERB, deal], ["machen", "gehen"], [], "What does umgehen mean"))  # not clear which meaning it is
            for broken, sizes in ((None, {"machen": 1, "heben": 3}), ("heben", {"machen": 1})):
                def write(families, bases, *a):
                    if bases[0] == broken: raise RuntimeError("overloaded")
                    return [r for r in rows if r[0] in bases]
                with tempfile.TemporaryDirectory() as d, mock.patch.object(grow, "FAMILIES", Path(d, "f.txt")), mock.patch.object(grow, "write_families", write), mock.patch.object(grow, "family_jobs", lambda *a: [(["machen"], []), (["heben"], [])]):
                    grow.add_families(); self.assertTrue(grow.done(grow.FAMILIES)); self.assertEqual(sizes, {b: len(m) for b, (_, m) in grow.families_of(grow.FAMILIES).items()})
        q = grow.family_questions("stehen", "=stehen|steht|stand|gestanden", "ver|A1|u|hat|to understand|a|u|i|Ich [ver]stehe dich.|be;ent;zer|I understand you.|a|u|i|", ["to get on; to like"])
        self.assertEqual([("ver", "be;ent;zer"), ("versteht", "steht ver"), ("hat verstanden", "ist verstanden;hat vergestanden"), ("to understand", "to get on, to like")], [tuple(r[4:6]) for r in q])

    def test_all_common_verbs_get_their_turn(self):
        source, families = grow.verbs_source(), grow.families_of(grow.ROOT / "content/families.txt", grow.FAMILIES)
        self.assertNotIn("abrufen", grow.missing_verbs(families, source)["rufen"])
        families = {b: (h, list(rows)) for b, (h, rows) in families.items()}; day = 0
        while sum(map(len, grow.missing_verbs(families, source).values())) and day < 400:
            for bases, wanted in grow.family_jobs(families, source, day):
                self.assertLessEqual(len(wanted), grow.VERBS_AT_ONCE)
                for v in wanted[day % 3 == 0:]:  # now and then the checks refuse one
                    b = next(b for b in bases if v.endswith(b)); families.setdefault(b, (source[b][0], []))[1].append(v.removesuffix(b) + "|A1|t|hat|x")
            day += 1
        self.assertLess(day, 100); print("days until complete:", day)
        self.assertEqual([[]], [wanted for _, wanted in grow.family_jobs(families, source, day)])

    def test_our_families_agree_with_the_dictionary(self):
        source, seen = grow.verbs_source(), set()
        for base, (head, rows) in grow.families_of(grow.ROOT / "content/families.txt", grow.FAMILIES).items():
            for r in rows:
                c = (r + "||").split("|")
                v = types.SimpleNamespace(base=base, prefix=c[0], splits=c[2] == "t", aux=c[3], level=c[1], en=c[4], ar=c[5], uk=c[6], id=c[7],
                                          sentence=c[8], wrong=c[9].split(";"), similar=[], use=c[15], sentence_en=c[10], sentence_ar=c[11], sentence_uk=c[12], sentence_id=c[13])
                self.assertEqual((base, head, "|".join([*c[:14], "", c[15]])), grow.family_row(v, source), r)
                self.assertNotIn((c[0] + base, c[4]), seen); seen.add((c[0] + base, c[4]))
        for verb in ("ausmachen", "umgehen", "vorstellen", "umziehen", "aufnehmen"):
            self.assertGreater(sum(v == verb for v, _ in seen), 1, verb)

    def test_the_parts_take_turns_and_a_failed_one_is_tried_again(self):
        with tempfile.TemporaryDirectory() as d, mock.patch.multiple(grow, LISTS=Path(d, "l"), GRAMMAR=Path(d, "g"), FAMILIES=Path(d, "f")), mock.patch.dict(grow.os.environ, {"ANTHROPIC_API_KEY": "x"}):
            for path in (grow.LISTS, grow.GRAMMAR, grow.FAMILIES): path.write_text("# 2026-01-01\n=a|b\nc|d\n", "utf-8")
            for day in range(3):
                parts = {n: mock.Mock() for n in ("add_words", "add_grammar", "add_families")}
                paths = dict(zip(parts, (grow.LISTS, grow.GRAMMAR, grow.FAMILIES))); mine = list(parts)[day]
                parts[mine].side_effect = [RuntimeError("overloaded"), None]
                with mock.patch.object(trends, "today", lambda: 700002 + day), mock.patch.object(grow, "day", lambda: f"2026-02-0{day + 1}"), mock.patch.multiple(grow, **parts):
                    grow.main(); self.assertFalse(grow.done(paths[mine])); grow.main()
                    self.assertEqual({n: 2 if n == mine else 0 for n in parts}, {n: p.call_count for n, p in parts.items()})
                    self.assertTrue(all(grow.done(p) and trends.rows_of(p) == ["=a|b", "c|d"] for n, p in paths.items() if n != mine))  # dated, but unchanged

    def test_added_files_are_readable(self):
        rows = [r.split("|") for r in trends.rows_of(grow.GRAMMAR)]
        self.assertTrue(all(len(r) == 12 and r[1] in grow.TOPICS[r[0]] for r in rows))
        self.assertTrue(all(l.split("|")[0] in grow.AREAS for l in trends.rows_of(grow.LISTS)))
        self.assertTrue(all(len(r.split("|")) in (15, 16) for _, rows in grow.families_of(grow.FAMILIES).values() for r in rows))


if __name__ == "__main__":
    unittest.main()
