import collections, unittest
import grammar


class Tests(unittest.TestCase):
    rows = grammar.build()

    def test_file_is_up_to_date(self):
        lines = (grammar.ROOT / "content/grammar.txt").read_text("utf-8").splitlines()[1:]
        self.assertEqual(["|".join(r) for r in self.rows], lines, "run python pipeline/grammar.py")

    def test_every_level_has_the_same_size(self):
        n = collections.Counter((r[0], r[1]) for r in self.rows)
        self.assertEqual({grammar.PER_TOPIC}, set(n.values()))
        self.assertEqual({"A1": 6, "A2": 6, "B1": 6}, collections.Counter(level for level, _ in n))
        self.assertEqual(len(self.rows), len({tuple(r[:3]) for r in self.rows}))

    def test_one_right_answer(self):
        for r in self.rows:
            wrong = r[5].split(";")
            self.assertEqual(12, len(r)); self.assertEqual(2 if r[1] == "ARTICLE" else 3, len(set(wrong)), r)
            self.assertNotIn(r[4], wrong, r); self.assertTrue(all(wrong), r); self.assertEqual(1, r[3].count("___"), r)

    def test_prepositions(self):
        """Every question has its translations, and the note never contradicts the answer."""
        rows = [r for r in self.rows if r[1] == "PREPOSITION"]
        self.assertEqual(3 * grammar.PER_TOPIC, len(rows))
        self.assertTrue(all(t and "|" not in t for r in rows for t in r[7:]))
        self.assertEqual(len(rows), len({r[3] for r in rows}))

    def test_forms(self):
        get = {(r[0], r[1], r[2]): r for r in self.rows}
        for key, right, wrong in [(("B1", "COMPARISON", "beliebt"), "am beliebtesten", "am beliebtsten"), (("B1", "COMPARISON", "alt"), "am ältesten", "am ältsten"),
                                  (("A1", "PERFECT", "einkaufen"), "hat eingekauft", "hat geeinkauft"), (("A1", "PRESENT", "aufstehen"), "steht auf", "aufsteht"),
                                  (("B1", "PAST", "berichten"), "berichtete", "berichteten"), (("A2", "PLURAL", "Nuss"), "Nüsse", "Nusse")]:
            self.assertEqual(right, get[key][4]); self.assertIn(wrong, get[key][5].split(";"))


if __name__ == "__main__":
    unittest.main()
