import json, types, unittest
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
        self.assertTrue(all(len(r) == 19 and trends.problem(r) is None and r[14] == "https://example.at/a%7Cb" for r in rows))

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
        rows = trends.write_with_claude(trends.parse_google(RSS), LEX, client)
        self.assertEqual(["Piste"], [r.split("|")[0] for r in rows])
        self.assertEqual("Wintersport", rows[0].split("|")[13])
        self.assertEqual("гірськолижна траса", rows[0].split("|")[15])
        self.assertEqual(["lintasan ski", "Lintasan ski itu buka."], rows[0].split("|")[17:])
        self.assertIn("0. beispiel: Zwei Lawinen", sent["messages"][0]["content"])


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
