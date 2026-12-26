# Wortgitter

Android crossword game for learning German (A1 to B1), with clues in English or Arabic and words from Austrian news.

- `core/`: grid generator, spaced repetition, hints, word format (plain Kotlin)
- `app/`: Android app (Jetpack Compose)
- `content/words.txt`: bundled words; `content/trends.txt`: today's trend words
- `pipeline/trends.py`: builds `trends.txt`; `.github/workflows/trends.yml` runs it daily

## Build and test

    ./gradlew :app:assembleDebug
    ./gradlew :core:test :app:testDebugUnitTest
    python pipeline/test_trends.py

Screenshots from the app test are written to `app/build/shots/`.

## Daily trend words

1. Add the repository secret `ANTHROPIC_API_KEY` (from the Claude Console) under Settings > Secrets and variables >
   Actions. Optionally add `X_BEARER_TOKEN` for X trends.
2. The workflow "Daily trend words" then updates `content/trends.txt` every morning. It can also be started by hand
   under Actions.

The app loads the file from `trendFeedUrl` in `gradle.properties`, without a login, so the repository must stay public.

Without a key, only known words that occur in the headlines are marked as trending.

## Before publishing

- Have fluent German and Arabic speakers check `content/words.txt`.
- Check the terms of ORF, Google Trends and X for your use. The app shows original sentences and a link, never headlines or posts.
