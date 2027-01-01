import contextlib, io, unittest
from pathlib import Path
from unittest import mock
import languagetool, trends


class Tests(unittest.TestCase):
    def test_goes_on_without_it(self):
        with mock.patch.multiple(languagetool, PROGRAM=Path("/no/such/program"), _process=None, _off=False), contextlib.redirect_stdout(io.StringIO()) as out:
            self.assertEqual([], languagetool.mistakes("Ich fahre mit den Auto.")); self.assertEqual([], languagetool.mistakes("Der Kind spielt."))
        self.assertEqual(1, out.getvalue().count("::warning::"))

    @unittest.skipUnless(languagetool.PROGRAM.exists(), "LanguageTool is not installed")
    def test_mistakes_are_found(self):
        for bad in ["Ich fahre mit den [Auto] zur Arbeit.", "Der Kind spielt im Garten.", "Ich habe gestern ins Kino gegangen.", "Seit zwei Jahre lebe ich in Wien.",
                    "Kannst du mich bitte helfen?", "Ich weiß, das er kommt.", "Sie ist älter wie ich."]:
            self.assertTrue(languagetool.mistakes(bad), bad)
        for good in ["Ich fahre mit dem [Auto] zur Arbeit.", "Ich bin gestanden und habe gewartet.", "Am Würstelstand esse ich\neine heiße Wurst.", "Wenn es keinen Lärm gibt."]:
            self.assertEqual([], languagetool.mistakes(good), good)

    @unittest.skipUnless(languagetool.PROGRAM.exists(), "LanguageTool is not installed")
    def test_hardly_any_text_of_the_app_would_be_refused(self):
        rows = [l.split("|") for n in ("words", "news-words") for l in trends.rows_of(trends.ROOT / f"content/{n}.txt")]
        refused = {r[0]: m for r in rows if (m := languagetool.mistakes(r[8]) + languagetool.mistakes(r[9]))}
        self.assertLess(len(refused), 8, refused)


if __name__ == "__main__":
    unittest.main()
