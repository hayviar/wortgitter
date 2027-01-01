# Wortgitter

Android crossword game for learning German (A1 to B1), with clues in English, Arabic, Ukrainian or Indonesian and words from Austrian news. The app itself is in German, or in English, Arabic, Ukrainian or Indonesian if chosen.

- `core/`: grid generators (small grids and big black-and-white puzzles), speech comparison, spaced repetition, hints, quick round questions, word format, saved grids, account sync (plain Kotlin)
- `app/`: Android app (Jetpack Compose). The level test (`core/.../LevelTest.kt`) recommends A1, A2 or B1 with at most 15 built-in questions
- `content/families.txt`: verb families (machen: aufmachen, zumachen …) with a row for each meaning, our own sentences; `pipeline/verbs.txt`: common verbs with prefixes, their forms and meanings, a shortened extract of the [German Wiktionary](https://de.wiktionary.org) (CC BY-SA 4.0). It decides which verbs, forms and meanings are used and is not part of the app; `content/more-families.txt`: those added daily;
- `pipeline/dictionary.py`: the daily run checks every new word (does it exist, article, plural, verb and adjective forms) and the spelling of new sentences before
  they are added; what fails is left out and named in the log. Its data, not part of the app: `dictionary.txt.gz` from the [German Wiktionary](https://de.wiktionary.org)
  and `german.dict` from [german-pos-dict](https://github.com/languagetool-org/german-pos-dict) (both CC BY-SA 4.0);
- `pipeline/languagetool.py`: the daily run also leaves out new sentences with grammar mistakes, found by [LanguageTool](https://languagetool.org) (LGPL 2.1, runs on the
  GitHub machine, not part of the app). Test of 1 Jan 2027: no real mistake in about 4,600 sentences; of 20 planted mistakes it found 13, so it is a safety net, no proof;
- Dictionary check of 31 Dec 2026: articles, plurals, verb and adjective forms of all words, and the spelling of all German sentences, were compared with the
  German Wiktionary dump and LanguageTool's `german-pos-dict`. DWDS and Duden allow automated queries only with permission, so they were not used;
- `content/dialect.txt`: typically Austrian words, everyday speech and dialect by Bundesland, our own sentences. Meanings and regions marked 1 were checked against German Wiktionary (CC BY-SA 4.0); those marked 0 show "not checked yet" in the app until someone from the region confirms them. Phones load this file again after each daily run, so words can be added or corrected without a new app version. Words sent in by users arrive in Firestore under `reports` with `about` = `dialect: word (Bundesland)`; add only checked ones.
- `content/region-news.json`: one short text in easy German for each Bundesland, written by `pipeline/regions.py` in the daily run from the public ORF RSS feeds (headline and summary only, own words, with a link to the source). Three Bundesländer a day take turns; about $0.05 a day. A text older than 14 days is taken out. Only the regional news: `gh workflow run trends.yml -f only_regions=true`.
- `content/words.txt`: bundled words; `content/trends.txt`: today's trend words; `content/news-words.txt`: every news word so far;
  `content/exam-b1.txt`: which words belong to the B1 exam section (our own choice, not an official list); `content/jobs.txt`: words for six jobs;
  `content/news-text.json`: the text of the day in easy German, written by AI from headlines;
  `content/grammar.txt`: 720 grammar questions (240 per level), made by `pipeline/grammar.py` from the forms in `words.txt` and the sentences in `prepositions.txt`
- `firebase/`: security rules for accounts, the weekly ranking and reports. Learners can report words, texts, grammar questions and nicknames;
  feedback from the profile page is stored there too (`about` starts with `feedback:`).
  Read both in the Firebase console under Firestore > `reports` and delete them when done
- `pipeline/grow.py`: runs daily after `trends.py`. To keep the costs low, words, grammar and verb families take turns, each every third day. Three of 20 lists (topics, exam areas, jobs) get new words, and one level gets new
  questions in all grammar topics. Verb families: new ones and the missing verbs of a listed one, up to 12 verbs each, until everything in `pipeline/verbs.txt` is there; after that further meanings. A second request to Claude answers the questions without the solutions; only clear ones are kept.
  Results: `news-words.txt`, `content/more-lists.txt`, `content/more-grammar.txt`, `content/more-families.txt`. To take back a wrong question or word, delete its row there
- `pipeline/trends.py`: builds `trends.txt` and adds its new words, and every third day short words for the big puzzles if there are too few, to `news-words.txt`; `.github/workflows/trends.yml` runs it daily

## Build and test

    ./gradlew :app:assembleDebug
    ./gradlew :core:test :app:testDebugUnitTest
    python pipeline/test_trends.py
    python pipeline/test_grammar.py

Screenshots from the app test are written to `app/build/shots/`.

For a version to share, build `./gradlew :app:assembleRelease` with the permanent signing key. Put these lines into
`~/.gradle/gradle.properties` (never into this repository):

    wortgitterKeyFile=/path/to/wortgitter.keystore
    wortgitterKeyPassword=...

Android installs an update only if it is signed with the same key as the installed app.

The account tests need the Firebase emulators and are skipped without them:

    cd firebase
    firebase emulators:exec --project demo-wortgitter --only auth,firestore "cd .. && ./gradlew :core:test"

The deletion page has its own browser test, see `docs-test/`.

## Accounts

Learners can play without an account. With one, grids and progress sync across devices. To turn accounts on:

1. Create a project at https://console.firebase.google.com (free Spark plan).
2. Authentication > Sign-in method: enable Email/Password.
3. Firestore Database: create the default database in production mode, in an EU location. This cannot be changed later.
4. Firestore Database > Rules: paste `firebase/firestore.rules` and publish.
5. Project settings > General: add a web app if there is no web API key yet. Put the project ID and web API key into
   `gradle.properties`, then build again.

## Daily trend words

1. Add the repository secret `ANTHROPIC_API_KEY` (from the Claude Console) under Settings > Secrets and variables >
   Actions. Optionally add `X_BEARER_TOKEN` for X trends.
2. The workflow "Daily trend words" then updates `content/trends.txt` every morning (up to seven start times, because GitHub can skip one; if Claude fails, the next one tries again and the run is marked as failed). It can also be started by hand
   under Actions.

The app loads the file from `trendFeedUrl` in `gradle.properties`, without a login, so the repository must stay public.

Without a key, only known words that occur in the headlines are marked as trending.

## Before publishing

- Launch in Austria only: in the Play Console, choose Austria as the only country. Do not add Indonesia before a lawyer has checked the
  data protection law (UU PDP, GR 33/2026), the child protection rules (PP Tunas) and the registration as a service operator (PSE).
- Have fluent German, Arabic, Ukrainian and Indonesian speakers check `content/words.txt`, and look through `content/news-words.txt` now and then. Lines there can be corrected by hand; delete a wrong word only if no player has met it yet.
- Check the terms of ORF, Google Trends and X for your use. The app shows original sentences and a link, never headlines or posts.
- Google Play requires a privacy policy and a web page for deleting an account, and Austrian law an Impressum. All are drafted in `docs/`: replace the marked
  placeholders, then turn on GitHub Pages (Settings > Pages > branch `main`, folder `/docs`). Then set `legalUrl` in `gradle.properties`
  to the address of the pages, or the app shows no links to them.
- Planned with the Google Play version: a "Support Wortgitter" button on the profile page with three voluntary one-time amounts, paid through
  Google Play (no PayPal or Ko-fi link in the app, no pop-ups, nothing locked). First clear up tax and business registration, and add payments to
  the privacy policy and Impressum.
- Version: the first public release is 1.0; then 1.0.1 for fixes and 1.1 for new features. `versionCode` always goes up by one and is never reset.

## Ideas after the first release

Not started; 1 and 2 were agreed to wait until the app is on Google Play. They could share one section, for example "Easy to confuse".

1. **Similar words** (Währung / Wahrung, zahlen / zählen, Gericht / Gesicht / Gewicht): about 100 hand-picked pairs that people really mix up.
   "Don't confuse with ..." on the word card, a practice with gap sentences, a listening practice for a/ä, o/ö, u/ü, and an explanation when the
   similar word is typed in a grid.
2. **Words with more than one meaning** (das Schloss; der Leiter / die Leiter; der Sessel in Austria and Germany): all meanings on the card, each with
   its own sentence and its own repetition, and changing clues in the grids. Needs a new format, because a word has one meaning now.

3. **Tap a word to open its card**, in example sentences, hints, definitions and news texts. Checked on 31 Dec 2026 with a trial script: a table of
   all word forms (about 14,000) is built in some 15 ms on a computer, once and in the background, and a tap only looks up one entry. Of the tapped words without
   function words (der, und, in), about 87 % have a card in example sentences, 82 % in definitions, 70 % in news texts. To solve:
   - A word that is still open in the current grid must not open its card, or it gives the answer away.
   - Forms of several words (zieht: anziehen, ausziehen, umziehen) and separated verbs (macht ... auf) need the whole sentence, or a short choice.
   - In the news texts a tap on a sentence shows its translation now, so that needs its own button.
   - Words without a card: say so briefly, or mark only the words that have one. Opening a card must not change the review plan.

The font Sofia Sans is under the SIL Open Font License, see `licenses/`.
4. **More word games** (asked for on 31 Dec 2026, which games is still open). Possible with the words and sentences that are already there:
   put the words of a sentence in order, match pairs (word and meaning), unscramble letters, word search, sort nouns by der/die/das.
5. **Holidays and life in Austria** (asked for on 31 Dec 2026): a calendar of the 13 public holidays and the yearly customs (Fasching, Maibaum, Krampus, Advent),
   each with a short easy text, its words, what people do and say, and whether shops are closed. Easter-based dates must be calculated. The home page shows the next one.
6. **Common sayings** (Aussprüche; asked for on 31 Dec 2026): sayings and idioms ("Passt schon", "Das ist mir wurscht") with literal meaning, real meaning,
   a situation and a practice. Could share one section with 5 and with the page about Austrian words. Facts and meanings need a check against reliable sources.
7. **The noun of a verb on its card** (asked for on 31 Dec 2026): beobachten -> die Beobachtung, with article, plural and translation; also the way back on the card of the
   noun. The forms are irregular (fahren -> die Fahrt, helfen -> die Hilfe), so they need a checked list and not a rule. Verbs without a common noun show nothing.
8. **Calendar with points** (asked for on 31 Dec 2026): the week on the home page shows the points of each day; a tap opens a card with the whole month, colours by points,
   the sum of the month and what was done on the chosen day. Grid points can be counted for past days from the saved grids. Rounds are saved since 0.44
   with their right answers (`Profile.rounds`), but not shown yet; older ones only have their day (`roundDays`).
9. **Germany and Switzerland** (asked for on 1 Jan 2027): one app with a choice of country, not separate apps. First Germany, then Switzerland, once the app does well in Austria.
   Per country: news sources, regional words, regions, and the exam section. Switzerland also needs ss instead of ß in all texts and grids.
   Before that: check the legal pages for each country and the terms of the news feeds.
