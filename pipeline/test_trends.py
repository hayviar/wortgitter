import json, sys, tempfile, types, unittest
from pathlib import Path
from unittest import mock
import trends

LEX = [l for l in (trends.ROOT / "content/words.txt").read_text("utf-8").splitlines() if l and l[0] != "#"]
RSS = """<rss xmlns:ht="https://trends.google.com/trending/rss"><channel><item><title>beispiel</title>
<ht:news_item><ht:news_item_title>Zwei Lawinen nach Schnee</ht:news_item_title><ht:news_item_url>https://example.at/a|b</ht:news_item_url></ht:news_item>
</item></channel></rss>"""


class Tests(unittest.TestCase):
    def test_every_bundled_word_passes_the_pipeline_rules(self):
        self.assertEqual({}, {l: p for l in LEX if (p := trends.problem(l.split("|")))})

    def test_merge_and_match(self):
        x = trends.parse_x('{"data":[{"trend_name":"#Beispiel","tweet_count":5},{"trend_name":"Nur X"}]}')
        topics = trends.merge(x, trends.parse_google(RSS))
        self.assertEqual(["beispiel", "Nur X"], [t["topic"] for t in topics])
        rows = [r.split("|") for r in trends.match_lexicon(topics, LEX)]
        self.assertEqual({"Lawine"}, {r[0] for r in rows})  # Schnee is A1
        self.assertEqual("Wetter" if rows[0][5] == "weather" else trends.THEMES[rows[0][5]], rows[0][13])  # not the search term, which can be a name
        self.assertEqual(set(), {l.split("|")[5] for l in LEX} - set(trends.THEMES))
        self.assertTrue(all(len(r) == 19 and trends.problem(r) is None and r[14] == "https://example.at/a%7Cb" for r in rows))

    def test_basic_words_are_no_news(self):
        topics = [{"topic": "x", "headlines": ["Lawinen werden doch über Nacht rund ums Dorf erwartet"], "url": ""}]
        self.assertFalse({"werden", "doch", "über", "rund"} & {r.split("|")[0] for r in trends.match_lexicon(topics, LEX)})

    def test_claude_entries_are_checked(self):
        good = dict(word="Piste", level="A2", kind="noun", article="die", form="die Pisten", theme="sport", en="ski slope",
                    ar="منحدر تزلج", definition="Dort fährt man Ski.", sentence="Die [Piste] ist offen.",
                    sentence_en="The slope is open.", sentence_ar="المنحدر مفتوح.", uk="гірськолижна траса", sentence_uk="Траса відкрита.",
                    id="lintasan ski", sentence_id="Lintasan ski itu buka.", synonyms=["Abfahrt"], topic=0, topic_label="Wintersport")
        bad = [good, {**good, "word": "Schnee"}, {**good, "word": "Skigebiete"}, {**good, "word": "Lift", "topic": 9}]
        reply = types.SimpleNamespace(stop_reason="end_turn", content=[types.SimpleNamespace(type="text", text=json.dumps({"entries": bad}))])
        sent = {}
        create = lambda **k: sent.update(k) or reply
        client = types.SimpleNamespace(beta=types.SimpleNamespace(messages=types.SimpleNamespace(create=create)))
        rows = trends.write_with_claude(trends.parse_google(RSS), [l for l in LEX if not l.startswith("Piste|")], client)
        self.assertEqual(["Piste"], [r.split("|")[0] for r in rows])
        self.assertEqual("Wintersport", rows[0].split("|")[13])
        self.assertEqual("гірськолижна траса", rows[0].split("|")[15])
        self.assertEqual(["lintasan ski", "Lintasan ski itu buka."], rows[0].split("|")[17:])
        self.assertIn("0. beispiel: Zwei Lawinen", sent["messages"][0]["content"])


    def test_short_words_are_added_until_there_are_enough(self):
        row = lambda w, level: "|".join([w, level] + [""] * 17)
        few = [row("Tee", "A1"), row("Lawine", "A2"), row("Jury", "B1")]
        self.assertEqual(("A2", trends.SHORT_PER_DAY), trends.short_gap(few))
        a2 = [row("abc", "A2")] * trends.SHORT_WORDS["A2"]
        self.assertEqual("B1", trends.short_gap(a2)[0])
        self.assertEqual(("B1", 2), trends.short_gap(a2 + [row("abcd", "B1")] * (trends.SHORT_WORDS["B1"] - len(a2) - 2)))
        self.assertIsNone(trends.short_gap(a2 + [row("abcd", "B1")] * trends.SHORT_WORDS["B1"]))
        good = dict(word="Heck", level="B1", kind="noun", article="das", form="die Hecks", theme="travel", en="rear", ar="مؤخرة",
                    definition="Der hintere Teil vom Auto.", sentence="Das [Heck] ist kaputt.", sentence_en="The rear is broken.", sentence_ar="المؤخرة مكسورة.",
                    uk="задня частина", sentence_uk="Задня частина зламана.", id="bagian belakang", sentence_id="Bagian belakangnya rusak.", synonyms=[], topic=0, topic_label="")
        long = {**good, "word": "Piste", "article": "die", "sentence": "Die [Piste] ist offen."}
        known = {**good, "word": LEX[0].split("|")[0]}
        reply = types.SimpleNamespace(stop_reason="end_turn", content=[types.SimpleNamespace(type="text", text=json.dumps({"entries": [good, long, known, good]}))])
        sent = {}
        client = types.SimpleNamespace(beta=types.SimpleNamespace(messages=types.SimpleNamespace(create=lambda **k: sent.update(k) or reply)))
        rows = trends.write_short_words("B1", 15, LEX, client)
        self.assertEqual(["Heck"], [r.split("|")[0] for r in rows])
        self.assertIn("Pick 15 useful", sent["messages"][0]["content"])
        self.assertEqual(["", ""], trends.collect_words([], rows, LEX)[0].split("|")[13:15])

    def test_text_of_the_day_is_checked(self):
        s = dict(de="Heute liegt viel Schnee.", en="There is a lot of snow today.", ar="هناك ثلج كثير اليوم.", uk="Сьогодні багато снігу.", id="Hari ini banyak salju.")
        good = dict(topic=0, title="Viel Schnee", sentences=[s] * 5, question="Was liegt heute?", options=["Sand", "Schnee", "Gras"], answer=1)
        def write(t, topics=trends.parse_google(RSS)):
            reply = types.SimpleNamespace(stop_reason="end_turn", content=[types.SimpleNamespace(type="text", text=json.dumps(t))])
            return trends.write_text(topics, types.SimpleNamespace(beta=types.SimpleNamespace(messages=types.SimpleNamespace(create=lambda **k: reply))))
        out = write(good)
        self.assertEqual("Schnee", out["options"][out["answer"]]); self.assertEqual("https://example.at/a|b", out["url"])
        self.assertIsNone(write({**good, "topic": -1, "sentences": []})); self.assertIsNone(write(good, [{"topic": "x", "headlines": [], "url": ""}]))
        for bad in ({"topic": 7}, {"sentences": [s]}, {"answer": 3}, {"options": ["a", "a", "b"]}, {"title": "Zwei Lawinen nach Schnee!"}, {"sentences": [{**s, "ar": " "}] * 5}):
            with self.assertRaises(ValueError): write({**good, **bad})

    def test_failure_is_marked_so_that_a_later_run_tries_again(self):
        with tempfile.TemporaryDirectory() as d:
            out, words = Path(d, "t.txt"), Path(d, "w.txt")
            argv = ["trends.py", "--out", str(out), "--collection", str(words), "--text", str(Path(d, "n.json"))]
            topics = trends.parse_google(RSS)
            def run(news):
                with mock.patch.multiple(trends, today=lambda: 700003, collect=lambda: topics, write_with_claude=news, write_short_words=mock.Mock(return_value=[]), write_text=lambda t: None) as _, \
                        mock.patch.object(sys, "argv", argv), mock.patch.dict(trends.os.environ, {"ANTHROPIC_API_KEY": "x"}):
                    trends.main(); return trends.write_short_words.called
            self.assertFalse(run(mock.Mock(side_effect=RuntimeError("overloaded"))))
            lines = out.read_text("utf-8").splitlines(); self.assertEqual(trends.RETRY, lines[1]); self.assertTrue(lines[2].startswith("Lawine|"))
            self.assertTrue(run(mock.Mock(return_value=[]))); self.assertNotIn(trends.RETRY, out.read_text("utf-8"))

    def test_news_words_are_kept_once(self):
        a, b = LEX[0].split("|"), LEX[1].split("|")
        news = "|".join([*a[:13], "Thema", "https://example.at/x", *a[15:]])
        builtin = "|".join([*b[:13], "Thema", "", *b[15:]])
        first = trends.collect_words([], [news, builtin], LEX[1:])
        self.assertEqual([LEX[0]], first)  # same row, but without topic and link
        self.assertEqual([LEX[0]], trends.collect_words(first, [news], LEX[1:]))
        self.assertEqual([], trends.collect_words(first, [], LEX))  # built in by now

    def test_collection_is_readable(self):
        rows = [r.split("|") for r in trends.rows_of(trends.ROOT / "content/news-words.txt")]
        self.assertTrue(rows and all(trends.problem(r) is None and r[13] == r[14] == "" for r in rows))


if __name__ == "__main__":
    unittest.main()
