# Kettle — Product Plan

> **The product model, largely built.** This is what Kettle *is* — the data model, the file formats,
> the exercise types and why each behaves as it does — and it stays useful because the model
> outlived the build. The roadmap (§11) and open questions (§12) are settled and marked; the live
> backlog is [`open-work.md`](open-work.md), and §13 is the honest current gap list.
>
> **§4 is one of the format's three hand-maintained mirrors.** Changing the format means changing it
> here, in `authoring-exercises-yaml.md`, and in `site/format.html`, in the same PR — see `AGENTS.md`
> § "Changing the YAML format". `:repo-checks`' `SamplesTest` parses the complete YAML samples on
> this page; §3's type table names fields in prose, so it and the rest of the prose are on you.

A backend-free app for planning and tracking workouts, native on Android (Kotlin and Compose) since the migration that ended React Native at M7. Exercises and workout templates live in a hand-editable YAML library; completed sessions are written by the app to a local store, one file per session. No server, no account — fully local, portable, and power-user friendly.

---

## 1. Product Overview

**Goal:** Let users define exercises of different *types* (HIIT, EMOM, AMRAP, reps, timed holds, rest), assemble them into workouts, run those workouts with type-appropriate live timers and inputs, and keep a durable history of what they actually did.

**Guiding principles:**

- **Local-first, backend-free.** All data is files on device. Sync is the user's choice (iCloud, Dropbox, git).
- **Library is hand-editable; sessions are app-owned.** Users curate `exercises.yaml` in any text editor. Sessions are written and validated by the app only — never hand-edited.
- **Sessions are self-describing.** A completed session renders correctly forever, even if the underlying exercise definition is later changed or deleted.
- **Type determines behavior.** An exercise's type drives which timers run and what data is captured — it's not just a label.

**Positioning under consideration:** the hand-editable library is also what makes the app a good target
for AI-generated workouts — an assistant emits YAML well, and import already validates it and merges by
`id` non-destructively. The enabling work, and the constraint that the app must never call a model
itself, are in [`open-work.md`](open-work.md) rather than restated here.

---

## 2. Core Concepts

Three distinct entities, deliberately kept separate:

| Concept | What it is | Who authors it | File |
|---|---|---|---|
| **Exercise** | A reusable definition — the "what" (Burpees, Bench Press, L-sit hold) | User (hand-editable) | `exercises.yaml` |
| **Workout** | An ordered template of exercises + rest blocks — the plan | User (hand-editable) | `exercises.yaml` |
| **Session** | A recorded *execution* of a workout — the actual data | App (write-only) | `sessions/<id>.yaml` |

Separating **template** (plan) from **session** (execution) lets users repeat workouts and track progression across time. Keeping the library and the session log in different files means the app never rewrites the user's hand-formatted library when it saves a session.

---

## 3. Exercise Types

Type is the heart of the model. Each type carries its own **config** (the plan) and produces its own **log shape** (the actual result).

| Type | Config (planned) | Log (actual) |
|---|---|---|
| `hiit` | work sec, rest sec, rounds | rounds completed |
| `emom` | interval sec, total minutes, target reps/interval | reps done per interval (a missed interval logs no reps) |
| `amrap` | time cap, optional target weight | rounds + optional extra reps, optional weight |
| `for_time` | rounds, optional time cap, optional target weight | finished or not, rounds completed, elapsed time, optional weight, extra reps when unfinished |
| `reps` | sets, target rep range (min, optional max), target weight, rest sec | per-set: actual reps, weight, RPE, rest taken |
| `timed_hold` | sets, target hold range (optional min, optional max), rest sec | per-set: actual hold duration, rest taken |
| `loaded_distance` | distance, sets, rest sec, optional target weight | the entry's distance, then per-set: elapsed time, optional weight, rest taken |
| `cardio` | duration or distance | duration and/or distance |
| `rest` | duration sec | actual rest taken |

The log column is `SessionEntry` in `:shared`'s `Session.kt`, and two entries in it used to promise more
than the runner records: `hiit` logs `roundsCompleted`, not per-round elapsed (round length is fixed by
config, so the elapsed time was derivable and never worth storing), and `cardio` stores duration and
distance without a **pace** — nothing computes or displays one.

**Is this list final?** Open — [`open-work.md`](open-work.md) carries the survey (which
candidates are genuinely missing types, which are already expressible with existing config, and what
adding one costs). Don't restate the candidates here; this table is the shipped set.

### 3.1 Mixed-mode sessions (reps + timed within one workout)

A single workout commonly mixes rep-counted and time-based movements — e.g. a calisthenics session with **L-sit holds** (timed) and **pull-ups** (reps). This is handled naturally by the model because **each block in a workout references an exercise that carries its own type.** The session runner switches its behavior per block:

- A `reps` block → rep/weight input UI, then a rest timer.
- A `timed_hold` block → a count-up hold timer that ends itself at the target (or runs until you tap Done, if no target is configured), then a rest timer.

No special "mixed workout" type is needed. A workout is just an ordered list of typed blocks, and the runner adapts to each block's type as it advances. This keeps calisthenics circuits (hold → pull-ups → rest → repeat) and traditional strength days on the exact same engine.

---

## 4. File Formats

### 4.1 `exercises.yaml` — library + templates (hand-editable)

```yaml
version: 1

exercises:
  - id: burpees                 # stable slug, referenced by sessions
    name: Burpees
    type: hiit
    config:
      work_sec: 40
      rest_sec: 20
      rounds: 4

  - id: bench-press
    name: Bench Press
    type: reps
    equipment: [barbell, plates, bench, rack]   # optional; known items read in the reader's language
    config:
      sets: 5
      target_reps_min: 5        # add target_reps_max for a range ("5 to 8")
      target_weight: 60         # always kg on disk; the kg/lb setting is display-only
      rest_sec: 120

  - id: l-sit
    name: L-Sit Hold
    type: timed_hold
    config:
      sets: 4
      hold_sec_min: 20          # both targets optional; omit them for a max-effort hold
      rest_sec: 60

  - id: pullups
    name: Pull-ups
    type: reps
    config:
      sets: 4
      target_reps_min: 8
      rest_sec: 90

  - id: rest
    name: Rest
    type: rest
    config:
      duration_sec: 90

workouts:
  - id: calisthenics-a
    name: Calisthenics A
    blocks:
      - type: exercise          # or `circuit` — blocks are a discriminated union
        exercise: l-sit         # timed hold
      - type: exercise
        exercise: rest
      - type: exercise
        exercise: pullups       # reps
      - type: exercise
        exercise: rest
        config: { duration_sec: 120 }   # per-block override

programs:                       # required key; `[]` when you have none
  - id: calisthenics-block
    name: Calisthenics · 2 Weeks
    weeks:
      - week: 1
        day: Day 1              # optional for a week's only entry; required, and unique, on each of 2+
        workout: calisthenics-a
      - week: 1
        day: Day 2
        rest_day: true          # runs nothing, logs nothing, holds its place in the rotation
        notes: Walk, stretch, nothing heavy.
      - week: 2
        day: Day 1
        workout: calisthenics-a
        overrides:              # partial, snake_case, this week only
          - exercise: pullups
            config: { sets: 5 }
      - week: 2
        day: Day 2
        rest_day: true
```

This sample is illustrative; [`authoring-exercises-yaml.md`](authoring-exercises-yaml.md) is the exact
reference, kept against `library-schema.json`. It postdates this section, which is why circuits, programs and
the rep/hold *range* fields appear there and only in passing here.

**Design notes:**

- **A circuit block may carry a `name`**, an optional non-empty string, shown verbatim wherever the app labels the circuit, in place of the word "Circuit", and never translated. Without one the label is "Circuit", so a workout of several circuits can tell them apart by name rather than only by their members (#699).
- **`id` is a human-readable slug**, not a UUID — a hand-edited file stays legible, and sessions reference something meaningful.
- **Order in the file is the running order.** Blocks run top to bottom, and so do the days sharing one `week` number — `day` is a display label and is never parsed, so `Monday`/`Tuesday` and `Day 1`/`Day 2` behave identically as long as they're written in the order they're trained.
- **A slot is its `(week, day)`** (#461), the pair a logged session records and Today resolves its place by, so the pair must name one entry: a week number with one entry may omit `day`, and one with two or more labels every entry, each differently once trimmed, rest days included. Import refuses a file that breaks it, naming the week and the day. A library on the phone that breaks it is repaired at launch rather than reseeded: each unlabelled or repeated entry of such a week gets the next letter its week doesn't use (`A`, `B`, `C`…), letters because a label is user data and never translated; the sessions logged against a relabelled entry follow it, where its old pair named it alone. There is deliberately no slot id and no positional index (the decision log has why): when the program editor moves a slot (the weeks after a deleted one renumbered, a week moved, the weeks after a duplicated one shifting up, a day renamed), its Save rewrites the logged sessions of that program to the new pair, and a slot it removes leaves its sessions unplaced, with `program` kept and no week or day, so History keeps them and Today places nothing by them. An import never rewrites the log, since it can't tell a renamed slot from a replaced one.
- **Per-block config overrides** reuse one definition with tweaks (e.g. longer rest on the last block) without duplicating definitions.
- **An override's `config` is a free map of numbers and strings in the file, but the *merged result* must satisfy the target's own config schema.** The patch shape stays loose so it can be partial and hand-written; the check moved to where the week is resolved. A week whose merge the schema refuses — or that names a key the target doesn't have — imports fine, runs the base definition, and is shown as not applied. The authoring reference carries the rule per type.
- **Workouts live in the same file** so everything the user authors is in one place. If it grows, split into `workouts.yaml` later — the model doesn't change.
- **`equipment` is a property of the exercise alone**, an optional list of what it needs at hand: at most 20 items, counted before repeats collapse, each 1 to 60 code points on one line once trimmed of whitespace, with `[]` the same as no key and never written back. A workout's equipment is derived from its exercises, combined in the order the workout reaches them, and never stored; workouts, programs and overrides have no field for it. Known items are preferred, but any words are accepted. One that matches a known item, after trimming, lowercasing and turning spaces and hyphens into `_`, is shown in the reader's language; any other is the user's own words and is shown as written, as a name is. Two items in one exercise that match the same way are kept once, the first spelling kept. An alternative ("dumbbell or kettlebell") goes in `notes`, not in the list. The known items are `content/equipment.json`'s:
  `barbell` `dumbbell` `kettlebell` `plates` `ez_bar` `trap_bar` `bench` `rack` `smith_machine`
  `cable_machine` `leg_press` `lat_pulldown` `landmine` `dip_belt` `weight_vest` `sandbag`
  `ankle_weights` `pull_up_bar` `dip_bars` `rings` `parallettes` `suspension_trainer`
  `resistance_band` `mini_band` `ab_wheel` `climbing_rope` `mat` `reformer` `pilates_ring`
  `stability_ball` `foam_roller` `yoga_block` `yoga_strap` `balance_board` `sliders` `chair` `wall`
  `step` `box` `towel` `table` `jump_rope` `medicine_ball` `slam_ball` `wall_ball` `battle_ropes`
  `sled` `tire` `treadmill` `bike` `rower` `ski_erg` `elliptical` `stair_climber` `ball` `cones`
  `agility_ladder` `hurdles` `racket` `net`
- **`next` links an exercise to the harder one to move on to**, an optional exercise id; chained, the links are a ladder. It must name an exercise of the same type that exists once the import is merged, and the chain can't loop (no self-link, no `a` → `b` → `a`); each is refused at merge, naming the exercises, the way a workout's dangling `exercise:` is. There is no stored `previous`: it is derived, and shown only when exactly one exercise names this one. The runner offers `next` by name when an exercise is ready to progress, as a swap for that session only: a bodyweight `reps` exercise with every set at `target_reps_max`, or a targeted `timed_hold` with every set held to where it ends by itself (`hold_sec_max`, else `hold_sec_min`). Never in a circuit, and never for the other types. Deleting an exercise in the app clears the links that named it, so an exported file still imports.
- **The repeat counts are bounded**, not just positive: `sets` and `rounds` cap at 500, `total_minutes` at 1440, and `emom`'s derived interval count at 500. The session runner materializes one step per set, per round and per interval before it renders, so an unbounded count is a workout that can't be started rather than a long one. The exact numbers live in `:shared`'s schema readers and `library-schema.json`; the authoring reference carries them per type.

### 4.2 `sessions/<id>.yaml` — one file per session (app-written)

```yaml
version: 1
id: 2026-07-22T18-30-00
workout: calisthenics-a       # nullable — supports ad-hoc sessions
started_at: 2026-07-22T18:30:00Z     # a string: YAML 1.2's core schema has no timestamp type
ended_at: 2026-07-22T19:05:12Z
entries:
  - exercise: l-sit
    type: timed_hold          # embedded — session is self-describing
    sets:
      - { hold_sec: 20, rest_taken_sec: 58 }
      - { hold_sec: 18, rest_taken_sec: 61 }
      - { hold_sec: 15, rest_taken_sec: 60 }

  - exercise: pullups
    type: reps
    sets:
      - { reps: 8, rest_taken_sec: 90, rpe: 7 }
      - { reps: 7, rest_taken_sec: 95, rpe: 8 }
      - { reps: 5, rest_taken_sec: 92, rpe: 9 }
```

Each entry **embeds its `type`** (and optionally a snapshot of the config used) so a session can be read and rendered without cross-referencing the library. Old sessions stay valid even if the exercise definition is later edited or deleted.

---

## 5. Storage Architecture

### 5.1 Directory layout (app document dir)

```
/exercise-tracker/
  exercises.yaml            # library + workout templates (hand-editable)
  sessions/
    2026-07-20T09-15-00.yaml
    2026-07-22T18-30-00.yaml
  supporter.json            # tip-jar state (app-owned, never hand-edited)
  preferences.json          # appearance + kg/lb (app-owned, never hand-edited)
```

A directory-level `.version` marker was planned here and deliberately **not** built: every YAML file
already carries its own `version: 1` field, so a separate marker has no consumer until a real
migration exists.

`supporter.json` and `preferences.json` are JSON rather than YAML on purpose: YAML is the format the
user is invited to edit and export, and neither purchase state nor app settings belong in a library
that gets shared. `supporter.json` is also the only place tip history can live — Play consumables
aren't restorable — so it self-heals to an empty state on a bad read rather than reporting an error
nobody can act on.

**One file per session** = the directory is the database. This gives append-only-log benefits (crash safety, easy sync, no full-file rewrites, no partial-write corruption of history) while keeping the hand-editable library as a single tidy file.

### 5.2 Critical rules for file-based storage

1. **Sessions must survive library changes.** With no DB and no foreign keys, denormalize: store `type` (and optionally the config snapshot) inside each session entry. This is the single most important rule.
2. **Never hold a live session only in memory.** A crash or a backgrounded-then-killed app mid-workout would lose everything. Flush incrementally to the session file after each set/round.
3. **Never rewrite all of history on save.** One file per session sidesteps this entirely — each save only writes/updates that session's own file.
4. **Validate on load and on import.** Even app-written files get schema-validated on load; hand-edited library files *will* sometimes be malformed. Fail with a clear error, not a crash.
5. **Version every file.** The `version` field enables future schema migrations.

---

## 6. Library Import — Merge Semantics

Importing an `exercises.yaml` **merges** into the existing library rather than replacing it.

**Merge algorithm (keyed by `id`):**

- For each incoming **exercise**: if the `id` exists, the imported definition **replaces** the existing one; if not, it's **added**.
- Same rule for **workouts** and **programs**, each keyed by its own `id`. (Programs postdate this section; they merge on identical terms — whole-object replace, never a field-level patch.)
- Existing items whose `id` is **not** present in the import are **kept untouched**.

**Before applying, validate the merged result as a whole:**

- No duplicate `id`s within the final library.
- Every workout block references an exercise `id` that exists post-merge.
- Every exercise has a known `type` and the required config fields for that type.

**Recommended UX:** show a pre-merge summary — "X new exercises, Y updated, Z workouts affected" — and let the user confirm before writing. Because a re-imported id overwrites, surface updates clearly so users don't silently lose local tweaks.

> **Note on sessions:** import/merge applies to the **library only**. Sessions are never imported or hand-edited; they are app-owned. On load they are validated leniently (they should always be well-formed since the app wrote them), and only the app changes them: the session editor, and the program editor when it moves a slot, and the launch repair when it relabels one (#461).

---

## 7. Live Session Engine

The session runner is the hard part and the core value. Model it as an explicit **state machine**:

```
idle → running → resting → paused → complete
```

The runner advances block by block through the workout, adapting to each block's type:

- **Timed types** (`hiit`, `emom`, `amrap`, `timed_hold`): auto-running countdown/interval timers, large readable display, audio + haptic cues on every transition, auto-advance to the next block. A `timed_hold` counts up rather than down and auto-advances only when it has a target — with neither target configured it runs until you end it.
- **Rep types** (`reps`): input reps/weight per set, then a rest timer auto-starts; "Next set" advances. Rest can auto-expire **or** be skipped early with a tap.
- **Rest blocks**: a simple countdown; skippable.

**Global controls:** pause / resume / skip / previous, available throughout.

### 7.1 Timer reliability — the make-or-break issue

A timer that counts its own ticks drifts, and gets throttled when the app backgrounds — fatal for a HIIT app running with the screen off. (The plan first met this as React Native's timers; it holds for any ticker.) Address this from day one:

- **Track time via wall-clock deltas**, never by accumulating ticks. The engine in `:shared` reads no clock: it is given the time, and `RunnerClock.kt` says how that time is anchored.
- On background→foreground, **recompute elapsed from timestamps** rather than trusting a ticker.
- Keep the session running and cueing with the screen off: since the flip release (#308) a foreground
  service owns the clock and plays the cues, and its ongoing notification brings you back.

### 7.2 Incremental persistence

Wire a **flush-to-disk** into each meaningful state transition (set logged, round completed). Write to the session's working file as you go; finalize (`ended_at`) on completion. A mid-workout crash then loses at most the current in-progress set.

Implemented as a write-through: an exercise's entry is appended when its first set lands and rewritten in place as each later set is added, so "as you go" means per set rather than per exercise. It first shipped flushing only when an exercise *finished*, which read as satisfying this section and didn't — a crash three sets into a four-set exercise wrote none of them.

---

## 8. Recommended Stack

> **The original plan's stack, kept as history.** The app moved to Kotlin and Compose
> (`docs/native-migration-plan.md`), and React Native and Expo left it at M7 (#357). What survives
> of this table is the YAML and validation half: `js-yaml` and `zod` in the TS domain until #353,
> and their Kotlin ports in `:shared` since.

| Concern | Choice |
|---|---|
| Framework | Expo (managed) — fast iteration, clean access to haptics/audio/notifications/keep-awake |
| YAML | `js-yaml` (parse/serialize) |
| Files | `expo-file-system` (read/write app document storage) |
| Import/export | `expo-sharing` (export library or session) + `File.pickFileAsync()` — no `expo-document-picker`, since SDK 57's `expo-file-system` exposes the picker directly |
| Validation | `zod` (validate YAML→JSON on every load and import) |
| State | Zustand — hydrate store from YAML on launch; store is runtime source of truth; persist changes back to disk |
| Timers/cues | Native since the flip release (#308): the runner's foreground service plays the cues (`RunnerCues.kt`) and posts its own notifications |
| Session runner | Native since the flip release (#308): a headless engine in `:shared` (`RunnerEngine.kt`) driven by a foreground service — wall-clock timestamps rather than a formal state machine library |

---

## 9. Data Flow

```
Launch  → read exercises.yaml + sessions/ → validate (:shared's schema readers) → screens read them through StoredFiles
Author  → edit in-app → serialize → write exercises.yaml
Import  → pick a file or paste → parse → validate → MERGE by id → check merged references → write exercises.yaml
Run     → runner engine → flush each set → sessions/<id>.yaml
Finish  → write ended_at → finalize session file
Export  → serialize library or a session → Android's share sheet → user saves/syncs the file
```

---

## 10. MVP Scope (v1) — ✅ shipped, and then some

Get the **live session engine** right — it's the differentiator.

1. **Exercise library** — load, view, and CRUD exercises with a type + default config; persist to `exercises.yaml`. ✅ full CRUD, including delete with an in-use-by-workout guard (mirrors the workout-delete pattern).
2. **Workout builder** — order exercises + insert rest blocks; save as a template in `exercises.yaml`. ✅, plus a full workouts list (create/edit/**delete**, with an in-use-by-program guard) rather than a single hardcoded workout.
3. **Live session runner** — timed types (hiit / emom / amrap / timed_hold) with audio + haptic cues and auto-advance; rep types with reps/weight input and rest timers; **mixed reps + timed within one workout**; pause/skip/previous. ✅ all types are runnable, plus a pre-session 3-2-1 countdown, tick/exercise-change audio cues, and finish-session-early (commits the in-progress set/round instead of discarding it). `goPrev()` un-flushes the most recent `advance()` (drops that set/round/minute and rewrites the exercise's entry, or retracts the entry outright when that was the only thing in it) — scoped to one level deep: a second `goPrev()` in a row without an intervening `advance()` just moves the step index, same as before.
4. **Session history** — list past sessions from `sessions/` with basic stats. ✅, and per-exercise progression shipped after this was written: Exercise detail has a "Recent sessions" section listing the last few times it was logged, newest first (`exerciseHistory` in `:shared`'s `ExerciseEditing.kt`), and a chart of the exercise's trend (`ExerciseDetailSections.kt`). See §11 phase 4 and the [decision log](decisions.md).
5. **Import (merge) / export** — merge an imported library by `id`; export library or a single session. ✅

**Beyond the original MVP scope**, already built: **multi-week programs** (periodized wrappers around workouts, with per-week per-exercise/per-circuit overrides, multi-session-per-week support via a `day` field, and scheduled rest days via `rest_day: true` on a week that names no workout — it runs nothing and logs nothing, but holds its place in the rotation and clears itself off the home screen a calendar day after the last session) and **circuits/supersets** (round-robin block grouping with configurable rest between exercises and between rounds) — both were explicitly deferred below and shipped anyway. The home screen derives "next up" from the actual week/day a session was started under (stored on the session itself), not a completed-session count — the count-based version looked "random" once you jumped to a non-sequential week or redid one, since Program detail lets you start any week, not just the suggested one. This week's session count and time are on the Progress tab's Overview (`thisWeekStats`); the daily streak went with #414.

**Still deferred:** social, wearable sync, cloud backup. Charts were on this list and came off it — the
per-exercise chart in item 4 is the one that shipped; nothing plots across exercises or over a
whole program.

---

## 11. Roadmap

| Phase | Focus | Status |
|---|---|---|
| **1** | Domain model + YAML load/validate/merge + exercise library + workout builder (no timers yet) | ✅ done |
| **2** | Live session engine for one timed type (HIIT) end-to-end; nail timer reliability + incremental flush | ✅ done (shipped as part of the full interval runner below) |
| **3** | Extend runner to `reps` and `timed_hold`; support mixed reps+timed workouts (calisthenics case) | ✅ done |
| **4** | Add `emom` / `amrap`; session history + basic progression (last-time weights/holds, volume per session) | ✅ done — `emom`/`amrap`/`cardio` are runnable, session history exists, and an exercise's detail shows its recent history (last-time weight/reps/holds, newest first) |
| **5** | Polish: import/export UX, cloud sync guidance, programs/plans, charts | ✅ done — programs have full in-app CRUD including per-week override editing (§10); a per-exercise chart shipped (§13); cloud sync guidance is on Import & export, beside the backup folder (§13); import/export UX covers a file **or** paste path, a field-level merge diff, a copy-the-format brief for an assistant, a copy-the-error repair loop, and export from Import & export (under Library's title, or in Settings) and any session row |

See §13 for the concrete, current gap list.

---

## 12. Open Questions to Settle Before Building

1. **Rest as a first-class type vs. an attribute.** ✅ Settled: kept `rest` first-class.
2. **Timed-hold display direction.** ✅ Settled: **count up, with the target range as a marker** — no countdown option. A countdown needs one number to count from, and a hold's config is a *range* (`hold_sec_min` + optional `hold_sec_max`), so there is no non-arbitrary end to count from; counting up also matches what gets logged, which is how long the hold actually lasted. The bar is scaled to the top of the range with the minimum marked part-way along, so crossing the minimum reads as crossing a mark rather than finishing. **This settled the display, not the ending** — a hold now *ends* itself at the top of its range, and `hold_sec_min` became optional so a max-effort hold can be written at all. The display is unchanged and for the same reason: the number on screen is the number logged.
3. **Rep-block rest behavior.** ✅ Settled: auto-timer that's skippable.
4. **Supersets / circuits (repeat a group N times).** ✅ Settled and shipped — `WorkoutBlock` has a `circuit` kind (round-robin members, configurable rest between exercises and between rounds), no rewrite needed.
5. **Merge conflict transparency.** ✅ Settled: **a field-level diff**, not just a count. Each updated id lists what moves — `Sets: 3 → 4`, `Weight: 60 kg → 65 kg`, `Target reps (max): 8 → not set` — with weights in the reader's own units. Deliberately shallower for workouts (block count plus which exercise references appeared or vanished, circuit members included) and programs (week count plus which shared weeks were edited): a faithful per-block diff of reordered circuits is a diffing algorithm, where the question the preview has to answer is only "is this still the same thing, and does it still contain what I put in it".

---

## 13. Known Gaps (current)

What's genuinely missing today, checked directly against the code:

- ~~**No analytics screen.**~~ ✅ Shipped, first as a sheet off History, then as a section of the
  Progress tab (#411), its Overview since #414 (`shell/stats/StatsScreen.kt`). It collects this week's numbers
  (`thisWeekStats`), shows the last four weeks as a training calendar, and answers the question
  History's header never could — whether each exercise is *moving*, via `exerciseProgress`.

  Two limits worth keeping in view rather than reading as oversights. It covers **strength work and
  the holds that can grow**: `entryBest` excludes `hiit` and `emom` because their numbers are bounded
  by the exercise's own config, and `cardio` because comparing routes needs rules the app doesn't have;
  `exerciseProgress` drops fixed-target holds for the same reason as the first two. And
  the push/pull/legs/core balance breakdown the design review asked for is **still not possible** —
  it needs a muscle-group field the YAML format doesn't have, which is a format change with three
  hand-maintained mirrors rather than a screen change.

  As always here, **"analytics" never means a telemetry SDK**: these are charts over the user's own
  local sessions, and the zero-data-collected claim is unaffected.
- ~~**No in-app cloud-sync guidance.**~~ ✅ Shipped — Import & export (Library → Import & export, or Settings → Your file) carries it since #416, and
  what it says now depends on the platform. On Android it names the folder the user picked, since a
  picked folder survives there. On iOS it names the Files app: `UIFileSharingEnabled` and
  `LSSupportsOpeningDocumentsInPlace` publish the app's Documents folder, so a sync client *can* be
  pointed at it and the copy says how to find it. Everywhere else it stays generic — export and import
  are the mechanism, and the app's own folder is unreachable without adb. (This paragraph used to say
  the app "declares no iOS file sharing", which was true until it wasn't; see `ios-plan.md` §2.4.)
- ~~**Merge conflict view has no field-level diff**~~ ✅ Shipped — see open question 5 above.
- ~~**Timed-hold display direction was never revisited**~~ ✅ Settled — see open question 2 above.
- ~~**Web has no persistence**~~ — moot: the web build ended in M6 of the native migration (#298).
- ~~**Known bug (web only): leaving the session screen crashes with a redbox.**~~ — moot: fixed in
  its day, and the web build ended in M6 of the native migration (#298).
- ~~**No automated tests at all.**~~ ✅ Closed — jest until the TS domain went (#353), and Gradle's
  JVM and Robolectric tests since, running in CI in `./gradlew build`. (That build is the suite
  size; no doc quotes it, because every copy went stale —
  this line itself read "230 tests across 22 files" long after that stopped being true.) Covers
  the domain layer, the wall-clock session runner
  (§7.1, "the make-or-break issue"), and the highest-branch screens. Layout, animation, real audio and
  file writes are still verified by driving the running app rather than by test.
- ~~**A logged session can't be deleted.**~~ ✅ Shipped — delete from the expanded card in History,
  behind the usual destructive confirm. Editing a past session's entries has shipped too: a table
  per exercise in the session editor (`shell/sessioneditor/`).
- ~~**No history search, no settings screen.**~~ ✅ Both shipped — History has name search (which also
  narrows the stat tiles), and there's a Settings modal with three-way appearance (light/dark/system),
  export/import, and library counts.
- ~~**The appearance preference doesn't persist across relaunches.**~~ ✅ Fixed — `themePreference`
  joined `unitSystem` in `preferences.json` (`:shared`'s `Preferences.kt`).
- ~~**`Alert.alert` is a no-op on web**~~ — moot: the web build ended in M6 of the native migration
  (#298).
- ~~**No accessibility or i18n work has been done.**~~ ✅ Closed — both shipped and are now house
  rules for new work rather than workstreams (see AGENTS.md). Every control carries a role and label,
  touch targets are 44dp minimum, colors are contrast-measured, the runner survives large text sizes
  and announces transitions, and the UI ships in English, Brazilian Portuguese and Japanese with
  locale-aware dates, numbers and first-day-of-week. ~~Still open within them: screen-reader
  reordering, the `height`-based search bars, the program guide's prose.~~ ✅ Closed 2026-07-29 — the
  reorder handle announces its position and carries move-up/move-down actions (`Grip` in
  `WorkoutBlocks.kt`; see [`decisions.md`](decisions.md) for why they sit on the handle rather than
  the row), and the search bar sizes by `heightIn(min = …)` (`SearchBar.kt`). Two corrections to
  what this list used to say: the **stat cards were never `height`-based** — they size by padding,
  so there was nothing to fix — and the program guide's prose, left in English by decision when this
  closed (the testing plan's out-of-scope list), is in the bundles now (`programGuide.*`).
  ~~Unit conversion~~ ✅ shipped — Settings → Units
  switches every weight between kg and lb, seeded from the device's measurement system; storage stays
  metric, so an exported library reads the same for everyone.
