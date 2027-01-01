import unittest
import dictionary, trends


def row(word, kind, article, form, definition="Das kennt jeder.", sentence=None):
    return [word, "A2", kind, article, form, "home", "en", "ar", definition, sentence or f"Das ist [{word}]."]


class Tests(unittest.TestCase):
    def test_right_words_pass(self):
        for r in [row("Haus", "noun", "das", "die Häuser"), row("Schnee", "noun", "der", "kein Plural"), row("Eltern", "noun", "die", "die Eltern (nur Plural)"),
                  row("Dienstplan", "noun", "der", "die Dienstpläne"), row("Polster", "noun", "der", "die Pölster"), row("Joghurt", "noun", "das", "die Joghurts"),
                  row("einladen", "verb", "", "er/sie lädt ein, lud ein, hat eingeladen"), row("warten", "verb", "", "wartet, wartete, hat gewartet (auf + Akkusativ)"),
                  row("stehen", "verb", "", "steht, stand, ist gestanden"), row("schön", "adj", "", "schöner, am schönsten"), row("vegan", "adj", "", "nicht steigerbar"),
                  row("heuer", "other", "", "Adverb")]:
            self.assertIsNone(dictionary.problem(r), r)

    def test_plurals_that_nobody_uses_are_left_out(self):
        fixed = lambda *r: dictionary.without_rare_plural(row(*r))[4]
        self.assertEqual("kein Plural üblich", fixed("Abwehr", "noun", "die", "die Abwehren"))
        self.assertEqual("die Häuser", fixed("Haus", "noun", "das", "die Häuser"))
        self.assertEqual("die Eltern (nur Plural)", fixed("Eltern", "noun", "die", "die Eltern (nur Plural)"))
        rows = [l.split("|") for n in ("words", "news-words") for l in trends.rows_of(trends.ROOT / f"content/{n}.txt")]
        self.assertEqual([], [r[0] for r in rows if dictionary.without_rare_plural(r) != r])

    def test_mistakes_are_found(self):
        for expected, r in [("article", row("Haus", "noun", "der", "die Häuser")), ("plural", row("Haus", "noun", "das", "die Hause")), ("plural", row("Dienstplan", "noun", "der", "die Dienstplans")),
                            ("not in", row("Hauss", "noun", "das", "die Hausse")), ("not in", row("laufern", "verb", "", "lauft, lief, hat gelauft")),
                            ("form", row("gehen", "verb", "", "geht, gehte, ist gegangen")), ("hat gegangen", row("gehen", "verb", "", "geht, ging, hat gegangen")),
                            ("form", row("gut", "adj", "", "guter, am gutsten")), ("none", row("schwanger", "adj", "", "schwangerer, am schwangersten")),
                            ("Tich", row("Haus", "noun", "das", "die Häuser", sentence="Der Tich ist im [Haus].")), ("wohnnt", row("Haus", "noun", "das", "die Häuser", "Hier wohnnt man."))]:
            self.assertIn(expected, dictionary.problem(r) or "", r)

    def test_forms_and_names_in_sentences_are_known(self):
        self.assertEqual([], dictionary.misspelled("Kommst du in Kärnten mit? Ob du mitkommst, die ÖBB und das Sackerl mit Marillen am Hauptbahnhof: Wir versuchen hinunterzufahren."))
        self.assertEqual(["Banhof", "schöhn"], dictionary.misspelled("Der Banhof ist schöhn."))

    def test_few_words_of_the_app_would_be_refused(self):
        """These are names, and two forms that only the dictionary lacks. If there were many more, good new words would be lost."""
        rows = [l.split("|") for n in ("words", "news-words") for l in trends.rows_of(trends.ROOT / f"content/{n}.txt")]
        refused = {r[0]: p for r in rows if (p := dictionary.problem(r))}
        self.assertLess(len(refused), len(rows) / 100, refused)


if __name__ == "__main__":
    unittest.main()
