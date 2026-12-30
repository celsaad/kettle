# Kettle

A workout tracker for Android that runs your lifting and your conditioning in one session, on one
wall-clock timer. Exercises, workouts and multi-week programs live in a hand-editable YAML file you
own; completed sessions are written by the app to a local log. No server, no account, nothing
transmitted.

**[Get it on Google Play](https://play.google.com/store/apps/details?id=com.casco.kettle)** ·
[landing site](https://celsaad.github.io/kettle/) ·
[format reference](https://celsaad.github.io/kettle/format.html) ·
[example libraries](https://celsaad.github.io/kettle/examples.html)

<p>
  <img src="site/assets/img/today.jpg" width="240"
       alt="Kettle's Today screen: a program in week 3, the week's days marked, and the next day's workout queued with Start session." />
  <img src="site/assets/img/session-hiit.jpg" width="240"
       alt="The session screen mid-HIIT, orange while the clock runs the work: round 1 of 4 with a large countdown, and Back, Pause and Skip." />
  <img src="site/assets/img/import.jpg" width="240"
       alt="Importing a starter pack: Review the changes, with what is new, updated and cleared, before Import." />
</p>

## What it does

- **A live session runner** for all seven exercise types (hiit / emom / amrap / reps / timed_hold /
  cardio / rest). Timing is wall-clock-based, so it survives backgrounding, and every completed set
  flushes to disk as it happens.
- **Full in-app CRUD** for exercises, workouts — including circuits and supersets — and multi-week
  programs with per-week overrides. Hand-editing the YAML is a power-user option, not a requirement.
- **Import merges by `id`**, from a file or pasted text, shown as a field-level diff before a single
  byte is written. A library from anywhere can be accepted without losing your own.
- **Bring your own assistant.** Import copies a generated JSON Schema plus every id already in your
  library, so what an LLM writes references your exercises instead of inventing near-duplicates.
  Kettle never calls a model itself: it supplies the format and validates the result, and what you
  should actually be doing in a workout stays between you and whoever you asked.
- **History and progression** — a calendar of training days, what got stronger over eight weeks,
  and each exercise's heaviest set charted, all read back from the local log, and a mis-logged set
  can be corrected rather than only deleted.
  Export the library or the whole log as plain files any time.
- **English, Brazilian Portuguese and Japanese**, the seeded starter library included, with dates, numbers,
  first day of week and kg/lb following the device locale. User data is never translated.
- **Accessible by house rule** — roles and labels on every control, 44dp targets, contrast-checked
  colors, screen-reader announcements in the runner, and reduce-motion support.
- **No ads, no account, no subscription, no analytics or third-party purchase SDK**, so the Play
  Data Safety declaration stays at zero data collected. An optional tip jar (Google Play Billing)
  gates nothing and exists only to offset the Play developer fee.

## Install

**[Google Play](https://play.google.com/store/apps/details?id=com.casco.kettle)** — `com.casco.kettle`.
iOS is in development: a native app in Compose Multiplatform, sharing `:shared` (M8).

## Development

The app is the Gradle build in `native/android` (Kotlin and Compose). It needs JDK 21 and the
Android SDK, and nothing from Node:

```bash
native/android/gradlew -p native/android build   # tests, ktlint, detekt, Android lint
scripts/native-dev.sh                            # build the .dev app, install it on a phone, launch it
```

The iPhone app is `native/ios/Kettle.xcodeproj`, on a Mac with Xcode 27.3: open it and run it on a
simulator. It builds the Kotlin itself.

The repo root is a small Node project as well, for one tool: oxfmt, which formats the site and the
JSON.

```bash
corepack enable      # once; pnpm is pinned by "packageManager" in package.json
pnpm install
pnpm run format
```

## Project structure

```
content/                the shipped seed library, the content packs and the exercise drawings
locales/                the en / pt / ja locale bundles
theme.json              the theme's tokens, with theme-notes.md beside it for what JSON can't hold
conformance/            the format's behaviour as data: YAML inputs and golden outputs
native/android/         the app, its Kotlin for both platforms, and all but the iPhone launch tests
native/ios/             the Xcode project that opens it on an iPhone, and its launch tests
site/                   the public landing site (GitHub Pages), static HTML, no build step
store/                  Play listing copy and generated store graphics
```

## Scripts

```bash
pnpm run format                        # oxfmt (markdown and package.json are excluded; HTML is not)
cd native/android && ./gradlew build   # every test, ktlint, detekt and Android lint
```

Both run in CI (`.github/workflows/ci.yml`) on every push and pull request. The tests cover the
format (the conformance corpus), the domain, the runner, the screens, the shipped content and the
docs and site; layout, animation, real audio and file writes are verified by driving the running app
instead.

## Docs

| Doc | What it's for |
| --- | --- |
| [`AGENTS.md`](AGENTS.md) | How to work in this repo — conventions, house rules, and the traps worth knowing before you start |
| [`CHANGELOG.md`](CHANGELOG.md) | What shipped per release, plus the Play release notes that went out with it |
| [`docs/product-plan.md`](docs/product-plan.md) | The product model: data model, file formats, roadmap |
| [`docs/authoring-exercises-yaml.md`](docs/authoring-exercises-yaml.md) | YAML reference, kept exact against `library-schema.json` |
| [`docs/decisions.md`](docs/decisions.md) | The decision log — why things are the way they are |
| [`docs/open-work.md`](docs/open-work.md) | What's genuinely still open |
| [`docs/history.md`](docs/history.md) | Write-ups of shipped work, where the reasoning outlived the commit |

`AGENTS.md` lists the rest.

## Privacy and license

Kettle collects nothing and makes no network requests of its own — see
[`PRIVACY.md`](PRIVACY.md). The code is MIT licensed ([`LICENSE`](LICENSE)); your library and session
log are yours and were never anyone else's.
