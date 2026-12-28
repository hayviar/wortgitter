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
PREP = dict(sentence="Sie fährt [mit] dem Rad.", wrong=["für", "um", "durch"], rule="DAT", detail="mit + Dativ", en="e", ar="a", uk="u", id="i")


class Tests(unittest.TestCase):
    def test_every_list_gets_its_turn(self):
        self.assertEqual(set(grow.AREAS), {a for d in range(700000, 700007) for a in grow.areas_today(d)})

    def test_words_go_to_their_list(self):
        lex = [r for r in trends.rows_of(grow.ROOT / "content/words.txt") if not r.startswith(("Piste|", "Trainer|", "Lawine|"))]
        e = lambda w, **k: {**ENTRY, "word": w, "sentence": f"Die [{w}] ist da.", **k}
        c, sent = client({"entries": [e("Piste"), e("Trainer", article="der", theme="work"), e("Lawine", topic=2), e("Schnee", topic=2), e("Waschbeere", topic=1, level="A1")]})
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
        for wrong in ("G", ""):  # not possible for this article, or missing
            self.assertEqual([], grow.checked(rows[3:], words, random.Random(1), client({"answers": [a(0, "eine", case=wrong)]})[0]))

    def test_a_day_of_grammar(self):
        def solve(prompt):  # the right options are known from the real rows
            return {"answers": [dict(number=int(n), correct=[o for o in opts.split(" / ") if (q, o) in right], case=case.get(q, "")) for n, q, opts in re.findall(r"^(\d+)\. (.*?)   Options: (.*)$", prompt, re.M)]}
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

    def test_a_failed_part_is_tried_again(self):
        with tempfile.TemporaryDirectory() as d, mock.patch.multiple(grow, LISTS=Path(d, "l"), GRAMMAR=Path(d, "g")), mock.patch.dict(grow.os.environ, {"ANTHROPIC_API_KEY": "x"}):
            words, broken, works = mock.Mock(side_effect=lambda: grow.write(grow.LISTS, [])), mock.Mock(side_effect=RuntimeError("overloaded")), mock.Mock()
            with mock.patch.multiple(grow, add_words=words, add_grammar=broken): grow.main()
            with mock.patch.multiple(grow, add_words=words, add_grammar=works): grow.main()
            self.assertEqual((1, 1, 1), (words.call_count, broken.call_count, works.call_count))

    def test_added_files_are_readable(self):
        rows = [r.split("|") for r in trends.rows_of(grow.GRAMMAR)]
        self.assertTrue(all(len(r) == 12 and r[1] in grow.TOPICS[r[0]] for r in rows))
        self.assertTrue(all(l.split("|")[0] in grow.AREAS for l in trends.rows_of(grow.LISTS)))


if __name__ == "__main__":
    unittest.main()
