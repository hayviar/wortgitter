import datetime, json, tempfile, unittest
from pathlib import Path
from types import SimpleNamespace

import regions

DAY = datetime.date(2027, 1, 5)


def feed(name):
    items = "".join(f"<item><title>Neue Brücke {n} in {name}</title><link>https://{name}.orf.at/stories/{n}/</link>"
                    f"<description>Die Stadt baut im Frühling eine neue Brücke über den kleinen Fluss.</description></item>" for n in range(15))
    return f"<rss><channel><title>x</title>{items}<item><title>Werbung</title><link>http://evil.example</link><description>x</description></item></channel></rss>"


def text(topic, title="Eine Brücke für alle", first="Bald gibt es einen neuen Weg über das Wasser."):
    s = [{k: (first if k == "de" and n == 0 else f"{k} {n}") for k in ("de", "en", "ar", "uk", "id")} for n in range(4)]
    return {"topic": topic, "title": title, "sentences": s, "question": "Was baut man?", "options": ["Haus", "Brücke", "Weg"], "answer": 1}


class Client:
    """Answers with the given texts, one list for each request."""
    def __init__(self, *answers):
        self.answers, self.prompts = list(answers), []
        self.beta = SimpleNamespace(messages=self)

    def create(self, **kw):
        self.prompts.append(kw["messages"][0]["content"])
        a = self.answers.pop(0)
        if isinstance(a, Exception):
            raise a
        return SimpleNamespace(stop_reason="end_turn", content=[SimpleNamespace(type="text", text=json.dumps({"texts": a}))])


class Tests(unittest.TestCase):
    def run_day(self, path, client, date=DAY):
        regions.main(path, lambda url: feed(url.split("/")[-1][:-4]), client, date)
        return json.loads(path.read_text("utf-8"))

    def test_every_region_gets_its_turn(self):
        self.assertEqual(list(regions.FEEDS), regions.turn({}))
        tried = {r: "2027-01-01" for r in regions.FEEDS}
        seen = []
        for day in (2, 3, 4):
            now = regions.turn(tried)
            self.assertEqual(3, len(now))
            seen += now
            tried |= {r: f"2027-01-0{day}" for r in now}
        self.assertEqual(set(regions.FEEDS), set(seen))

    def test_a_day(self):
        with tempfile.TemporaryDirectory() as d:
            path = Path(d) / "r.json"
            # Three requests at the start. The second one fails, so its regions are first in line next time.
            r = self.run_day(path, Client([text(0), text(12), text(13), text(24)], RuntimeError("busy"), [text(0)]))
            self.assertEqual({"W", "N", "B", "K"}, set(r["regions"]))
            self.assertEqual({"O", "S", "ST"}, set(regions.FEEDS) - set(r["tried"]))
            self.assertEqual("https://noe.orf.at/stories/0/", r["regions"]["N"]["url"])
            self.assertEqual("Brücke", r["regions"]["W"]["options"][r["regions"]["W"]["answer"]])
            self.assertEqual(["O", "S", "ST"], regions.turn(r["tried"]))
            # Later the old texts go, and the same story is not used again.
            late = {"tried": {x: "2027-01-05" for x in regions.FEEDS}, "regions": r["regions"]}
            path.write_text(json.dumps(late), "utf-8")
            c = Client([text(0)])
            r = self.run_day(path, c, DAY + datetime.timedelta(days=20))
            self.assertEqual(["W"], list(r["regions"]))
            self.assertEqual("https://wien.orf.at/stories/1/", r["regions"]["W"]["url"])

    def test_bad_texts_are_left_out(self):
        stories = {"W": regions.parse_rss(feed("wien")), "K": regions.parse_rss(feed("kaernten"))}
        self.assertEqual(15, len(stories["W"]))
        copy = text(0, first="Man baut im Frühling eine neue Brücke über den kleinen Fluss.")
        self.assertEqual({}, regions.write_texts(stories, DAY, Client([copy, text(99), text(-1), text(1, title="Neue Brücke 1 in wien")])))
        self.assertEqual(["K"], list(regions.write_texts(stories, DAY, Client([copy, text(20)]))))


if __name__ == "__main__":
    unittest.main()
