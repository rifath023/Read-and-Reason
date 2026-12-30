# Read and Reason

News-based English comprehension quizzes from Bangladeshi newspapers.

## How it works
Every 3 hours GitHub Actions: reads feeds -> skips duplicates -> reads each new article
(if robots.txt allows) -> AI writes questions -> code checks them -> a second AI pass
answers them blind -> only agreed questions are published (minimum 5) -> site redeploys.

Full article text is discarded after the quiz is written, unless the publisher has given permission (below).

## Setup (once)
1. Create a free API key at Google AI Studio (aistudio.google.com).
2. Create a **public** GitHub repository and upload everything in this folder to the `main` branch,
   including the hidden `.github` folder.
3. Settings -> Secrets and variables -> Actions -> New repository secret: `AI_API_KEY`.
4. Same page, Variables tab: `BOT_CONTACT` = your email or site address.
5. Settings -> Pages -> Source: **GitHub Actions**.
6. Actions tab -> "Collect and publish" -> Run workflow. Read the log.

## Check the feeds first
`pip install -r requirements.txt && python pipeline.py check` (no API key needed).
It shows, per newspaper, how many items each feed returned and whether article text could be read.
To run this on GitHub, temporarily change `python pipeline.py` in the workflow to `python pipeline.py check`.

| Source | Feed status when built (29 Dec 2026) |
|---|---|
| Dhaka Tribune | Business feed confirmed. General feed URL not tested |
| The Daily Star | URL from third-party feed lists, not tested |
| The Business Standard | News sitemap seen in search results, parsing not tested on the live file |
| The Financial Express | **Guess.** No confirmed feed found |

No live article page was tested for any source, and no live AI call was made.

## Settings
- `config.json`: sources, articles per run and per day, age limit.
- Add a newspaper: add an entry with a name and RSS or news-sitemap URL.
- Change AI provider: set variables `AI_MODEL` and `AI_BASE_URL` (any OpenAI-compatible API).

## Cost
GitHub Actions and Pages are free for public repositories. The default model was listed with a free
tier in December 2026; limits vary by account, so check AI Studio. Each published article uses about
2 AI calls (rejected ones use calls too). On Gemini's free tier Google may use submitted text to improve its products.

## Before going public
- Email each newspaper for permission to process its articles for an educational quiz site.
  robots.txt permission is not copyright permission. Set `"enabled": false` for any that refuses.
- Spot-check quizzes in the first weeks. The checks reduce errors but cannot remove them.
- To withdraw a quiz: delete its file in `site/data/articles/` and its entry in `site/data/index.json`.

## Not in this version
User accounts, cross-device history, leaderboards, streaks. These need a database (for example Supabase).

## Full articles on your site
Only with the newspaper's written permission: in `config.json` set that source's
`full_text_permission` to a note such as "Email from the editor, 5 Jan 2027". The next run adds the text
(10 older articles per run). Empty the field to remove it again. The text stays in git history.

## Android app
`android/` is a native app that reads `site/data` from the live site and saves it for offline reading.
Build with `android/build.sh` after raising `versionCode`.
Keep `android/release.keystore` private and backed up: updates must be signed with it.

## Releasing a new app version
1. In `android/AndroidManifest.xml` raise `versionCode` (and `versionName`), then run `android/build.sh` with the same `release.keystore`.
2. GitHub -> Releases -> Draft a new release, attach the APK named exactly `ReadAndReason.apk`, publish.
3. Last, set `versionCode` in `site/data/version.json` to the same number and add a short `notes` line.
