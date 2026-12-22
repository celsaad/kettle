# Load over distance — plan

> **Built; kept for its rationale and its device checks (map #664).** A new exercise type, `loaded_distance`, for a distance covered
> under a load: sled push and pull, carries and walking lunges. It comes with a load convention for
> every load key, and a race-training pack, "Hybrid Race", that uses it. Every decision here was made
> on the map
> [Wayfinder: load over distance (sled, carries, race-style stations)](https://github.com/celsaad/kettle/issues/664),
> and each section links the ticket that holds its reasoning. Where this file and a ticket disagree,
> the ticket is the record and this file is the bug. Building it is one PR, since it changes the
> format (AGENTS.md, "Changing the YAML format"). It builds on `for_time` (#681), which has shipped.

**Loaded distance** means a set distance covered under a load: sled push and sled pull, carries,
walking lunges. The time it took is logged, not prescribed. The YAML type is `loaded_distance`. The
badge and library filter read "Loaded", and the full name appears where there's room. Bodyweight
distance work, such as burpee broad jumps, stays `cardio`. Avoid "carry" for the type (it reads
wrongly on a sled), and avoid "distance" on its own (that's what cardio measures).

## The shape

([#667](https://github.com/celsaad/kettle/issues/667), [#665](https://github.com/celsaad/kettle/issues/665))

- **A new exercise type.** Apps that log carries and sleds properly give them their own
  narrow type, weight plus distance per set, and none puts a weight on cardio or a distance on reps
  ([#665](https://github.com/celsaad/kettle/issues/665)'s findings, on the never-merged
  `research/carry-and-sled-modeling` branch).
- **Rejected, a weight on `cardio`:** it collides with the decision log's cardio cut-out from records
  and puts a load on every cardio entry.
- **Rejected, a distance on `reps`:** `target_reps_min` would mean metres, and "last time" and Getting
  stronger would read metres as reps.
- **Sets, not a one-member circuit.** "4 × 50 m, 90 s rest" is the standard prescription, often
  changing load between sets, and a circuit can't carry a load from set to set.
- **Allowed as a circuit member, with the existing rule:** one set per round.
- **Program weeks need nothing new.** `overrides` patch `sets`, `rest_sec`, `distance_meters` and
  `target_weight` as for any type. Load progression ("Try …", `Progression.kt`) stays reps-only (see
  "Not doing").

## The format

### Exercise config

```yaml
- id: sled-push
  name: Sled push
  type: loaded_distance
  equipment: [sled]
  config:
    distance_meters: 50      # required, >0, decimals allowed (a race lane is 12.5 m)
    sets: 4                  # required, integer 1–500, reps' cap
    rest_sec: 90             # required, ≥0
    target_weight: 152       # optional, kilograms, ≥0: the key reps uses
  notes: Sled included.
```

A race station is `sets: 1, rest_sec: 0`.

### Session entry

```yaml
- exercise: sled-push
  type: loaded_distance
  distance_meters: 50        # required: copied from the plan at the start, corrected in History
  sets:
    - weight: 152            # optional, kilograms, ≥0: the key a reps set logs
      duration_sec: 41       # required: the count-up clock, pauses excluded
      rest_taken_sec: 90
```

- **The entry stores what happened, never the plan,** like every other entry. So the distance lives
  in it: a library edit from 50 m to 40 m mustn't rewrite old entries.
- **One distance per entry, not per set.** A distance that varies within one exercise belongs in
  notes. The runner can't measure distance, so a set cut short is corrected in History.
- **The time is logged, never prescribed:** there's no target time and no cap. Race training is about
  the time, and the race-result follow-on gets something to read.
- **The keys are the ones `reps` already uses:** `target_weight` in the config, `weight` on each set.

### Validity and zero work

- **The library's schema** refuses a missing or zero `distance_meters` or `sets`, and a negative
  `target_weight` or `rest_sec`, as the ranges above say.
- **The log's schema** requires `distance_meters` and each set's `duration_sec`, and refuses a negative
  value anywhere. A zero is read, not refused: it's zero work.
- **Zero work:** a set at 0 s is dropped, as cardio's is. An entry with no sets isn't written, and
  neither is one with a distance of 0. That's the zero-work rule every type has
  (`entryWithoutZeroWork`). The runner logs whole seconds, as `elapsedSec` returns them.

### What a load means

([#668](https://github.com/celsaad/kettle/issues/668), [#666](https://github.com/celsaad/kettle/issues/666))

- **The stored load is the author's number for that exercise, in kilograms, with no new field.**
  That's what `reps` already does. It holds because nothing in the app compares loads across
  exercises: records, "last time", Getting stronger and load progression each read one exercise
  against itself.
- **A recommended convention, written once in the format reference for every load key** (`reps`,
  `for_time`, `amrap`, `loaded_distance`):
  - a pair of implements is the weight of one: a farmer's carry with 2 × 24 kg stores `24`, as you
    load it and as the race rulebook writes it;
  - a sled is its total, sled included, when the sled's weight is known, and otherwise the plates
    alone, consistently;
  - the exercise's name or notes say which.
- **One line beside it names the limitation:** another sled or gym mixes two meanings in one
  exercise's history, and the way out is a second exercise.
- **The app shows no per-hand label or hint.** It can't know the convention, and a hint by the load
  field would land on every `reps` exercise too.
- **Rejected:** total, always (the number never matches what you pick up, and bells come in fixed
  sizes); and an `implements` field ("2 × 24 kg"), exact but for one type only.

### Where the format change lands

Everywhere AGENTS.md's "Changing the YAML format" lists, in the build PR, `site/format.html`
included. Its checks stop at the type tables, so in this change the by-eye part is:
- the ranges above, and "in kilograms" on both weights;
- the load convention and its one-line limitation, in `docs/authoring-exercises-yaml.md` and
  `site/format.html`;
- the prose about the logged time and the per-entry distance.

On the entry side, `SessionYaml.kt` and `SessionSchema.kt` change too. In passing, the build fixes
`content/seed/library.yaml`'s header comment, which still says `target_weight_kg`.

## The runner

([#675](https://github.com/celsaad/kettle/issues/675))

Prototype: `PROTOTYPE-loaded-distance-runner.html` on the never-merged
`prototype/loaded-distance-runner` branch, a single HTML file with a pure reducer.

### The set

- **A set counts up from the moment it opens, as a max-effort hold's does.** There's no Go tap and
  no new state in the engine or in process-death recovery. The rest step is where you load the sled,
  and late loading is covered by Pause or the rest's "+30 s". In a race simulation the move from run
  to station counts, as it does on the race clock. **Rejected, a Go tap:** one more press per set, a
  new engine state, and the run-to-sled transition counted nowhere.
- **The screen:** "Set 2 of 4 · 50 m", the exercise name, the count-up clock, the load control, "last
  time" and the live best-marker. It has no cues of its own, as count-up cardio has none. It's a
  max-effort hold screen (`HoldScreen.kt`) with the load control `ForTimeScreen` already uses.
- **Done logs the set at once and starts the rest,** as reps and max-effort holds do. There's no
  freeze-then-confirm like for-time's finish: there one tap is the whole result, while here a
  mis-tapped Done costs one set's time, which History corrects.

### The load

- **The load control behaves like reps':** on the set screen, changeable until Done, which logs what
  it shows. It's also on the rest screen as "Next set's load", so it's set while loading.
- **It's seeded from `target_weight`, then last time, then carried from the previous set,** and
  bottoms out at "no load". Kilograms always, through `Units.kt`, with the `previousWeightKg` drift
  guard.

### Ways out

- **A set interrupted by End or Skip is left out of the log.** The runner can't measure distance, so
  a partial set would log the full distance in a partial time and could become a false best (the
  prototype's "End mid-set" walkthrough). Cardio logs its partial time, but cardio has no records.
- Finished sets are kept. If none is, the entry isn't written. Paused time isn't counted.

### "Last time"

([#669](https://github.com/celsaad/kettle/issues/669))

- **It reads the newest finished session's best set,** "last time 152 kg · 0:41", adding "· 40 m"
  only when that entry's distance differs from today's plan. It's shown on the set screen and in the
  exercise's summary.

## The ongoing notification

([#675](https://github.com/celsaad/kettle/issues/675))

- **It follows a max-effort hold's.** During a set, the card reads "Set 2 of 4 · Sled push · 0:23 ·
  155 kg", with the hold's Done. During rest, it's the ordinary rest card. Pause and End are as they
  already are (`OngoingContent.kt`, `SessionControls.kt`).

## Records and Progress

([#669](https://github.com/celsaad/kettle/issues/669))

### The order

It uses only what the entry holds, and is keyed by exercise:

1. **More `distance_meters` wins.** After a library edit from 50 m to 60 m, a 60 m entry beats every
   50 m entry, as for-time's 3 → 4 rounds does.
2. **Then the heavier `weight`** (a missing load counts as 0, as in for-time).
3. **Then the lower `duration_sec`.**

**An entry's best set** is its heaviest, with the fastest of those breaking ties. The first of
equals sets it, as `repsBest` does. A tie is no record, and a first-ever entry is none either.

### The mechanism

- **A new `RecordKind`**, working name `LoadedDistance`, whose `EntryBest.rank` is
  `[distance, weight, −duration]` (`Records.kt`). The existing lexicographic `beats` needs no change,
  and the displayed value stays apart from the rank, as for-time's does.
- **The runner's live best-marker** (`beatsPersonalBest`, `RunnerRecords.kt`) **and Sessions' PR
  badge** follow from `beats`, with no rule of their own.

### It competes, unlike cardio

The decision log keeps `cardio` out of records because the same distance over different routes isn't
the same comparison. A loaded-distance exercise is one lane by convention: another sled or gym is a
second exercise ([#668](https://github.com/celsaad/kettle/issues/668)). The build PR amends **two**
decision-log entries, and keeps cardio's reason in both:
- **"`entryBest` is the single definition of 'doing more'"**: it lists what competes and on what, so
  it gains loaded distance on distance, then load, then time. It also names `repsAt` as the receipt's
  one local addition, and "The receipt" below adds a second: the time at a load that held.
- **"Four entry types compete, three deliberately don't"**: it gains `for_time` and
  `loaded_distance`.

### The Progress trend

- **It plots the best set's load at the newest distance;** a change of distance restarts the line.
  Time stays off it: plotting time at the newest load would restart the line on every load change,
  and loads change often here.
- **An exercise that never carries a load plots time instead** (down is good, "−0:03"), mirroring
  `repsBest`'s fallback to reps. As soon as any entry carries a load, the line is the load.

### The receipt

- **"Against last time" also compares the time at a load that held:** "152 kg, 3 s faster". It's
  local to the receipt (`ExerciseAgainstLast.kt`), as `repsAt` is, and leaves `entryBest`'s ranking
  alone.

## The library

([#676](https://github.com/celsaad/kettle/issues/676))

### The exercise editor

- **The `loaded_distance` type pill** sits after Hold in `FORM_TYPES`, among the set-based types.
- **Its fields reuse what `ExerciseForm.kt` already has,** in order:
  - **Sets:** the shared `Sets` field, an integer from 1 to `MAX_SETS`.
  - **Distance:** `FieldName.Distance` (`ConfigKey.DistanceMeters`, `FieldUnit.Metres`), required
    here, > 0, decimals allowed.
  - **Weight:** the optional `ConfigKey.TargetWeightKg` field, ≥ 0, in the reader's unit, stored in
    kg through `Units.kt`, with the `previousWeightKg` drift guard.
  - **Rest:** the shared `Rest` field.
- **Validation** is the existing `ConfigField` machinery (`validateConfig`), with no new rules.

### Display

- **Summary:** "4 × 50 m · 152 kg · rest 1:30", following reps' `summary.reps`. The load part
  appears only when there is one. A single set with no rest shortens to **"50 m · 152 kg"**, so a
  race station doesn't read "1 × 50 m · rest 0:00". The library row's target line drops the rest, as
  reps' does.
- **Badge and library filter pill:** "Loaded". **Workout-shape text and the swap sheet:** "Loaded
  distance" ("Also Loaded distance"). The badge stays neutral, so there is no new colour to
  contrast-check.
- **Exercise detail's Progress** follows "Records and Progress" above.

## Editing an entry in History

([#677](https://github.com/celsaad/kettle/issues/677))

### Fields

- **Distance is one entry-level field above the set rows,** in metres, decimals allowed, saved to the
  entry's single `distance_meters`. History's editor today is a table of identical rows, one
  `SetForm` per set, so this is a small new concept in `SessionEntryForm.kt`: an entry-level value
  beside the per-row forms.
- **Each row is Time, then Load,** in `entryFields`' order:
  1. **Time:** `EntryField.Elapsed`, the for-time field, entered with `DurationDialog`
     (`shell/form/DurationPicker.kt`) at its 1-second `secondsStep`.
  2. **Load:** the existing optional `EntryField.Load`, carrying `SetForm.weightKg` so an untouched
     value doesn't drift.
- **`rest_taken_sec` travels with each row** and isn't edited, as reps' does. There's no RPE.

### Zero work

- A row at 0:00 drops on save. A distance of 0, or every row removed, drops the whole entry through
  `buildEntry` / `entryWithoutZeroWork`. Adding and removing sets works as it does for reps and hold
  rows. There's **no new `EntryProblem`**.
- **Rejected:** a Distance column on every row (the entry can't store it), and a read-only distance
  (it breaks correcting a short set).

## Shipped content

([#670](https://github.com/celsaad/kettle/issues/670), [#666](https://github.com/celsaad/kettle/issues/666))

### The seed showcase

The decision log's type-showcase exception applies: a new type adds one exercise to the seed, so a
new user sees every type.
- **`farmers-walk`, "Farmer's Walk":** `equipment: [dumbbell]`, `loaded_distance`, 3 × 20 m, 60 s rest,
  no load, notes "per hand". The seed keeps notes to the progression model, and a convention note
  has precedent there: the split squat's "Reps are per side." says what the stored number counts, as
  "per hand" does.
- It reuses `farmers-carry.svg` (via `content/art.json`) and gets its accessible description, `pt`
  and `ja` strings in the seed's tables, and `ShippedSeedTest`/`ShippedLibrariesTest` updates.
- **The seed's timed Farmer's Carry stays a `timed_hold`.** Timed carries are a legitimate way to
  train.
- **The rule's pack half,** a pack exercise for existing installs, is the Hybrid Race pack's own
  loaded-distance exercises below. No existing pack changes.

### The Hybrid Race pack

- **Name:** "Hybrid Race", pack id `hybrid-race`, id prefix `hr-`. **No "HYROX" or "SkiErg"
  anywhere in app text,** whether names, notes or the import row. The race's name is a trademark.
  `store/README.md` keeps competitor names out of the Play listing for the same risk, and the pack's
  row is shipped text just like the listing. Exercises take generic names ("Ski erg", "Sled push").
- **No loads, so no division.** There's no `target_weight` anywhere. Shipped content leaves loads to
  the user: the seed's header says "loads are the user's to set", and no existing pack seeds one. The
  race's divisions differ only by load (season 26/27's three tiers are in
  [#666](https://github.com/celsaad/kettle/issues/666)'s findings), so leaving the loads out lets one
  pack serve every tier. The user fills in their own.
- **Notes state only the load convention:** the farmer's carry "per hand", the sleds "sled included".
  The pack is the convention's worked example.
- **Two exercises per loaded station: one for the race, one for training.** Records rank distance
  first, and a workout block can't change an exercise's config. A race sled push (1 × 50 m) and a
  training one (4 × 25 m) in one exercise would mix two distances in one history: every race entry
  would outrank every training entry, and the trend would restart at each switch. Separate exercises
  keep each history comparing like with like. The cardio stations and wall balls are shared, since
  their configs are the same in both.

  | Exercise | Id | Type | Config |
  | --- | --- | --- | --- |
  | Run | `hr-run` | `cardio` | 1000 m |
  | Ski erg | `hr-ski-erg` | `cardio` | 1000 m |
  | Row | `hr-row` | `cardio` | 1000 m |
  | Burpee broad jumps | `hr-burpee-broad-jumps` | `cardio` | 80 m |
  | Wall balls × 100 | `hr-wall-balls` | `for_time` | `rounds: 1`, the reps in its name |
  | Sled push (race) | `hr-race-sled-push` | `loaded_distance` | 1 × 50 m, rest 0 |
  | Sled pull (race) | `hr-race-sled-pull` | `loaded_distance` | 1 × 50 m, rest 0 |
  | Farmer's carry (race) | `hr-race-farmers-carry` | `loaded_distance` | 1 × 200 m, rest 0 |
  | Sandbag lunges (race) | `hr-race-sandbag-lunges` | `loaded_distance` | 1 × 100 m, rest 0 |
  | Sled push | `hr-sled-push` | `loaded_distance` | 4 × 25 m, rest 90 s |
  | Sled pull | `hr-sled-pull` | `loaded_distance` | 4 × 25 m, rest 90 s |
  | Farmer's carry | `hr-farmers-carry` | `loaded_distance` | 3 × 50 m, rest 60 s |
  | Sandbag lunges | `hr-sandbag-lunges` | `loaded_distance` | 3 × 25 m, rest 60 s |
  | Rest | `hr-rest` | `rest` | 120 s |

- **Four workouts:**
  - **`hr-race-sim`, "Hybrid Race · Simulation":** 16 `exercise` blocks, `hr-run` before each station,
    in race order: ski erg, race sled push, race sled pull, burpee broad jumps, row, race farmer's
    carry, race sandbag lunges, wall balls.
  - **`hr-stations`, "Hybrid Race · Stations":** the four training stations, in race order.
  - **`hr-run-stations`, "Hybrid Race · Run and Stations":** one circuit, `hr-run-circuit`: `hr-run`,
    `hr-sled-push`, `hr-farmers-carry`, 3 rounds, 120 s between rounds. Each loaded member gives one
    set per round.
  - **`hr-engine`, "Hybrid Race · Engine":** `hr-ski-erg`, `hr-rest`, `hr-row`, `hr-rest`,
    `hr-burpee-broad-jumps`, `hr-rest`, `hr-wall-balls`.

- **A 4-week program, `hr-4-weeks`, "Hybrid Race · 4 Weeks":** days 1 to 7 in order with every rest
  day longhand, and each override repeated in every week it applies to, to the existing packs' rules.
  Days 2, 4, 6 and 7 are `rest_day: true` every week.

  | Week | Day 1 | Day 3 | Day 5 |
  | --- | --- | --- | --- |
  | 1 | `hr-stations` | `hr-run-stations` | `hr-engine` |
  | 2 | `hr-stations`, sleds `sets: 5` | `hr-run-stations`, `hr-run-circuit` `rounds: 4` | `hr-engine` |
  | 3 | `hr-stations`, sleds `sets: 5`, farmer's carry `sets: 4` | `hr-run-stations`, `rounds: 4` | `hr-engine` |
  | 4 | `hr-stations` | `hr-run-stations` | `hr-race-sim` |

  "Sleds" means `hr-sled-push` and `hr-sled-pull`, each its own override. The weeks were written in
  this plan, as the pack ticket asked. They're editable starter data, not a training claim, and the
  notes describe only the format, as every pack's do. Week 1's note says to write each load into its
  exercise as you go, as the kettlebell pack's does.

- **Equipment** comes from the known list: `sled`, `ski_erg`, `rower`, `kettlebell`, `sandbag`,
  `wall_ball`.
- **Art:** reuse `farmers-carry`, `burpees`, and `walk` or `easy-cardio` for the run (whichever
  reads as running; the build picks), through `content/art.json`. Six new
  drawings, within `content/art/README.md`'s SVG subset: sled push, sled pull, sandbag lunge, wall
  ball, row, ski erg.
- **The pack rules, as written:** a `packs.json` entry (last); the import row
  `import.packs.hybrid-race.name`/`.detail` in `en`, `pt` and `ja`; the `StarterPacks.kt` line;
  `pt`/`ja` string tables; and `hr-rest`. `ContentPacksTest`, `ImportScreenTest` and the compiler
  hold the first four.
- **Whether the landing site names the race** ("HYROX-style") is a separate marketing call, outside
  this plan.

## Strings, accessibility and the glossary

AGENTS.md's "Accessibility and i18n" rules apply as written. What they mean here:

- **The new strings:**
  - the type, badge, filter and swap labels;
  - the runner's set line with its distance, and "Next set's load";
  - the notification's set line;
  - the summary in both forms, and "last time" with its optional distance;
  - the receipt's "N s faster";
  - History's Distance field;
  - the import row.

  The Japanese and Portuguese wording is checked by hand.
- **The load control and Done reuse their existing roles and descriptions,** at the runner's 48dp
  `MinTarget`. The load control on the rest screen announces that it sets the next set.
- **Tests driven in `pt`** (`@Config(qualifiers = "pt")`) cover the set screen, the rest screen's
  load, the History editor and `ongoingContent`'s loaded-distance lines.
- **`GLOSSARY.md` gains *Loaded distance*,** pointing at the code that names it, with the definition
  and the words to avoid from this plan's opening.

## Testing

### Unit and conformance tests

- **The format:** every config and entry field, every refusal, and zero work, as `conformance/`
  cases. `LibrarySchemaFileTest` holds `library-schema.json` to them.
- **Records,** as `conformance/records.yaml` cases:
  - each step of the order;
  - the best set within an entry;
  - ties;
  - a missing load;
  - the trend's load line restarting on a distance change;
  - the time-line fallback.
- **The engine:**
  - a set counting up from open;
  - Done logging the time and the load shown;
  - the load carried to the next set and changed during rest;
  - End and Skip mid-set leaving the set out;
  - pause excluded;
  - an entry with no sets not written.
- **The History editor:** the entry-level Distance round-tripping, and a 0 distance dropping the
  entry.
- **The shipped content:** `ShippedSeedTest`, `ShippedLibrariesTest`, `ContentPacksTest`, and
  `SamplesTest` over any new `data-validate="library"` sample.
- **Every regression test must fail with its bug reintroduced.**

### Device checks

Timer reliability is the make-or-break issue, so **`scripts/session-check.sh` gains loaded-distance
checks**, run on `Medium_Phone_API_37.0`. The script drives the runner through the debug receiver and
taps nothing, so it covers:

- a set counting up with the screen off and logging the right time on Done;
- the ongoing notification's set line and load during a set, read from `dumpsys notification` as the
  script already reads the step-end alert;
- process death mid-set and mid-rest, resuming with the right time and the load still set.

Gestures it can't make go on the PR template's manual list, as the template asks:

- the notification's Done tapped from the lock screen;
- the load control in pounds on the rest screen, saved without drift;
- the race simulation run end to end from the Hybrid Race pack.

## Not doing

- **A race result view:** the whole session's time as the result, and run against station splits.
  `startedAt`/`endedAt` already hold the total. This is the natural follow-on, and it would read the
  per-set times this plan logs.
- **Load progression ("Try …") on loaded distance.** It stays reps-only, as for `for_time`. It's a
  natural follow-on once there's a history to progress from.
- **Distance per set,** and a measured distance (GPS or a lane counter). The runner can't measure
  distance.
- **Doubles and relay formats:** Kettle is single-user, and shared work has no place in the log.
- **Shipping a division's loads,** which is training intent.
- **iOS,** which arrives with M8 and ports whatever `:shared` holds.
