# For time — plan

> **Built (map #644); kept for its rationale and its device checks.** A new exercise type, `for_time`: a fixed amount of work done as fast as
> possible, scored by the clock. It also adds an optional load to `for_time` and `amrap` alike. Every
> decision here was made on the map
> [Wayfinder: for-time sessions (fixed work, measure the clock)](https://github.com/celsaad/kettle/issues/644),
> and each section links the ticket that holds its reasoning. Where this file and a ticket disagree,
> the ticket is the record and this file is the bug, and the build PR's commit carries the reasoning
> too. Building it is one PR, since it changes the format (AGENTS.md, "Changing the YAML format").

**For time** means N rounds of the same work, done as fast as possible, with the time it took as the
score. It is AMRAP inverted: AMRAP fixes the clock and counts the rounds, and for time fixes the
rounds and measures the clock. The YAML type is `for_time`, and the badge and runner label read
"For time". Avoid "time trial" (it reads as cardio) and "RFT" (jargon).

## The shape

([#645](https://github.com/celsaad/kettle/issues/645))

- **A new exercise type, opaque like `amrap`.** The movements in a round live in the exercise's name
  and notes, and the config holds only the round target, the cap and the load. It runs as one runner
  step with "Round N done" taps, and it logs one entry.
- **Not a circuit scoring mode.** `expandCircuit` (`RunnerSteps.kt`) turns a circuit into one step
  per member per round, each logging its own entry. For time on a circuit would need four things:
  - a clock spanning the whole block, which is new work in the timer code;
  - a block-level score that no entry has room for;
  - a rule for `rest_between_*`;
  - a Done tap on every movement mid-race.
- **Allowed as a circuit member, with no special rule.** A member gives one visit per round whatever
  its config, so a `for_time` member runs its whole step once per circuit round and logs an entry
  each time, as an AMRAP member does.
- **Program weeks need nothing new.** `overrides` are partial raw patches to an exercise's config, so
  `rounds`, `time_cap_sec` and `target_weight` can be overridden as any type's fields can. Load
  progression (`Progression.kt`) is reps-only and doesn't apply.

## The format

([#647](https://github.com/celsaad/kettle/issues/647), [#648](https://github.com/celsaad/kettle/issues/648),
[#672](https://github.com/celsaad/kettle/issues/672))

### Exercise config

```yaml
type: for_time
config:
  rounds: 3                # required, integer, >0
  time_cap_sec: 720        # optional, >0 when present
  target_weight: 43        # optional, kilograms, ≥0: the key reps uses
```

- `rounds` uses the name that `hiit` and `circuit` use.
- An uncapped for-time counts up until the last round's tap, open-ended like an unconfigured
  `cardio`.
- **`amrap` gains the same optional `target_weight`.**

### Session entry

```yaml
- exercise: fran
  type: for_time
  finished: true           # required
  rounds_completed: 3      # required, always
  elapsed_sec: 582         # required
  weight: 43               # optional, kilograms, ≥0: the key a reps set logs
  extra_reps: 14           # optional, and only when finished is false
```

- **Two outcomes, finished and unfinished.** A run is **finished** when the last round's tap ends it.
  The cap running out and End mid-workout both leave it **unfinished**, scored by rounds plus
  `extra_reps`, with `elapsed_sec` saying when it stopped.
- **The entry stores what happened, never the plan**, like every other entry. It holds no
  `time_cap_sec` or target `rounds`. That is why `finished` is explicit: a library edit from 3
  rounds to 4 mustn't turn old entries unfinished. It is also why there is no true `CAP + n` label,
  so an unfinished run reads "2 rounds + 14 · 12:00" **with an unfinished marker**, which is what sets
  it apart from a finished time wherever it's shown ("last time" included). `rounds_completed` stays even on a finished
  run, so "3 rounds in 9:42" reads without the library.
- **`elapsed_sec` is the running clock**, with paused time excluded, in whole seconds. That is what
  `elapsedSec` (`RunnerClock.kt`) already returns.
- **`weight` is the load used**, not the target, since the entry stores what happened. Both keys are
  the ones `reps` already uses (`target_weight` in its config, `weight` on each logged set), with the
  same range: kilograms, ≥0.
- **`amrap`'s entry gains the same optional `weight`.**

### Validity and zero work

- `rounds_completed` must be ≥0, and ≥1 when `finished` is true.
- `elapsed_sec` and `extra_reps` must be ≥0, and `weight` takes the reps set's range (≥0).
- `extra_reps` is refused alongside `finished: true`.
- Nothing is checked against the library's `rounds`, since the library may have changed since.
- **Zero work:** an unfinished entry with 0 rounds and no or zero `extra_reps` is dropped, as
  AMRAP's is (`entryWithoutZeroWork`). A finished entry never is.

### Where the format change lands

Everywhere AGENTS.md's "Changing the YAML format" lists, in the build PR, `site/format.html`
included. Its checks stop at the type tables, so in this change the by-eye part is: the ranges above,
"in kilograms" on both weights, and the prose about finished, unfinished and the cap. On the entry
side, `SessionYaml.kt` and `SessionSchema.kt` change too.

## The runner

([#649](https://github.com/celsaad/kettle/issues/649), [#647](https://github.com/celsaad/kettle/issues/647),
[#672](https://github.com/celsaad/kettle/issues/672))

A for-time screen built from `AmrapScreen` (`IntervalScreen.kt`): a count-up clock, and "Round N done"
counting against the target ("2 of 3"), with Undo taking back the last round.

### The finish: the last tap stops the clock, then Done logs it

- **The last round's tap freezes the clock** on the same screen and takes the time at that tap.
- **Done logs the run as finished at the tapped time.** Being slow to confirm never adds time, and
  neither does ending the session from this state.
- **Undo** takes back the round and returns to the race. The clock never really stopped, so it
  includes the seconds since.
- **While the clock is frozen**, the cap no longer applies and nothing ends by itself.
- **Why not end at once:** Undo on the next step is the engine's Prev, and every step change starts
  a fresh clock (`RunnerTiming.kt`). A mis-tapped finish would reopen at 0:00, and keeping the time
  would mean teaching Prev to restore a step's clock. The clickable comparison that settled this is
  on the never-merged `prototype/for-time-finish` branch.
- **The frozen state is snapshot state.** Its stopped time must survive process death and a
  catch-up like any other snapshot field.

### The cap, pause and ways out

- **When the cap runs out, the step ends and logs in one move**, as AMRAP's does, as an unfinished
  run at the cap. The extra-reps stepper appears in the cap's last minute, as on AMRAP.
- **Cues:** a capped for-time reuses AMRAP's cap cues exactly (the last-minute warning, the final
  countdown, and the step-end alert with the screen off). An uncapped one has no end of its own, so
  it gets none. There are no new cue kinds.
- **Pause** stops the clock and the cap's countdown with it.
- **No Skip**, as on AMRAP. The ways out are the last round, the cap, or End, which logs an
  unfinished run. Back still moves to an earlier step.

### The load

- **The reps weight stepper sits on the for-time screen and on `AmrapScreen`.** It is seeded from
  `target_weight`, or from last time's load, as reps seeds from its previous set.
- **It shows only when there is a target or a previous load.** It can be changed until Done (or,
  on AMRAP, until the cap ends the step), and the run logs what it says at that moment.
- **Kilograms always,** through `Units.kt`, with the `previousWeightKg` drift guard. "Try …" load
  progression stays reps-only.

### "Last time"

([#650](https://github.com/celsaad/kettle/issues/650))

- **"Last time" reads the newest finished session's entry as it was:** "last time 9:42 · 9 kg", or
  "last time 2 rounds + 14" with the unfinished marker. It is the same rule as `previousAmrapRounds`, shown during the race.
  AMRAP's becomes "last time 7 · 16 kg".
- **No live ahead/behind comparison.** That needs per-round splits (see "Not doing").

## The ongoing notification

([#655](https://github.com/celsaad/kettle/issues/655))

`OngoingContent.kt`, the Live Update that Wear OS 7 mirrors (`docs/watch-remote-plan.md`):

- **Racing:** a chronometer counting **up**, even when capped, since the elapsed time is the score.
  The detail line reads "1 of 3 rounds", plus "· 12:00 cap" when capped. The actions are "Round N
  done" (`SessionControl.Rounds(next)`) and Back/Undo, exactly AMRAP's pair. The last round's tap
  from the wrist freezes the finish, as the screen's does.
- **Paused:** unchanged, "Paused" with Resume only.
- **Frozen finish:** a chronometer can only tick, so the card drops it and shows the time as text,
  detail "Finished · 9:42" and the same in the status-bar chip. The actions are:
  - **Done**, which is `Advance` and logs the run.
  - **Undo**, which is `Rounds(target − 1)`, aimed at the visit. From the frozen state, the engine
    treats it as the screen's Undo: take back the finish and resume the race. There is no new
    control.
- **Done on the wrist is a step's Done**, like a hold's. It is not the session Finish, which stays
  off the wrist.

## Records and Progress

([#650](https://github.com/celsaad/kettle/issues/650), [#646](https://github.com/celsaad/kettle/issues/646),
[#672](https://github.com/celsaad/kettle/issues/672))

### The for-time order

It uses only what the entry holds, and is keyed by exercise:

1. Any **finished** run beats any **unfinished** one. CrossFit ranks a capped result below every
   finished time.
2. Then more `rounds_completed` wins. After a 3 → 4 rounds edit, a 4-round finish beats every
   3-round finish.
3. Then the **heavier `weight`** wins (a missing load counts as 0), since Rx ranks above scaled.
4. Then, between finished runs, the **lower `elapsed_sec`** wins. Between unfinished runs, more
   `extra_reps` wins, then the lower `elapsed_sec`. The load ranks ahead of extra reps for unfinished
   runs too ([#672](https://github.com/celsaad/kettle/issues/672), confirmed in review).

A tie is no record, and a first-ever entry is none either, as today.

### AMRAP's order changes

Today AMRAP's record is rounds only, with `extra_reps` ignored (`Records.kt`). It becomes:

1. the heavier `weight`
2. more `rounds_completed`
3. more `extra_reps`

**This is a behaviour change to existing logs.** Past "new best" marks can shift where two runs had
equal rounds. The `conformance/records.yaml` golden diff shows which, and is reviewed in the build
PR.

### The mechanism

- **A new `RecordKind`** (working name `ForTimeScore`, since it also ranks unfinished runs) for `for_time`, and AMRAP's `MostRounds`
  moved onto the same footing. Both are compared through a per-kind `beats(a, b)`, with the
  displayed value kept apart from the comparison.
- **No encoding the order into one higher-is-better number:** that value is shown as-is in record
  text and Progress deltas.
- **Three places assume "higher is better"** and move onto `beats`: `sessionRecords` (`Records.kt`),
  `walkLog` (`ExerciseProgress.kt`) and `personalBestFor` (`RunnerRecords.kt`).

### The Progress trend

- **For time joins it with finished times only,** plotted as times, with the delta read as time
  saved ("−0:20", down is good).
- **Unfinished runs are left out of the line,** though they still count for records.
- **Only finished runs at the newest round count and the newest load are plotted together,** so
  changing either restarts the line.

## The library

([#652](https://github.com/celsaad/kettle/issues/652), [#672](https://github.com/celsaad/kettle/issues/672))

### The exercise editor

- **The `for_time` type pill** sits right after AMRAP in `FORM_TYPES`.
- **Its fields reuse what `ExerciseForm.kt` already has:**
  - **Rounds:** `FieldName.Rounds`, required, an integer from 1 to `MAX_ROUNDS` (`Schema.kt`), as on
    HIIT.
  - **Time cap:** `FieldName.TimeCap` (`ConfigKey.TimeCapSec`), marked `optional`. Empty means no cap.
  - **Weight:** the optional `ConfigKey.TargetWeightKg` field, after Time cap.
- **AMRAP's form gains the same optional Weight field.**
- **Validation** is the existing `ConfigField` machinery (`validateConfig`), with no new rules.

### Display

- **Badge:** "FOR TIME", translated in all three bundles since it isn't an acronym, with the Japanese
  and Portuguese wording checked by hand. It stays neutral
  like AMRAP's, so there is no new colour to contrast-check.
- **Summary:** "3 rounds · 12:00 cap", or "3 rounds" when uncapped.
- **Workout-shape text and the library filter pill:** "For time".
- **Swap sheet:** "Also For time", after AMRAP's pattern.

## Editing an entry in History

([#653](https://github.com/celsaad/kettle/issues/653), [#672](https://github.com/celsaad/kettle/issues/672))

### Fields

In order, in `entryFields` (`SessionEntryForm.kt`):

1. **Finished:** a switch (`toggleable`, `Role.Switch`), the entry table's first non-number field.
2. **Rounds.**
3. **Time.**
4. **Load:** the existing optional field, carrying `SetForm.weightKg` so an untouched value doesn't
   drift.
5. **Extra reps:** shown only while Finished is off. Switching Finished on clears it.

AMRAP's row gains the same optional Load field.

### Entering the time

`DurationDialog` (`shell/form/DurationPicker.kt`), the minutes-and-seconds picker the hold's column
and the exercise editor's durations already open, given a seconds-step parameter set to **1** for this
field so a time like 9:42 is reachable. Every other caller keeps the default step of 5.

### Refusals

- **A finished run with 0 rounds** is refused with a new cross-field `EntryProblem`, "a finished run
  needs at least 1 round". The per-field minimums can't express it, because the minimum depends on
  the switch.
- **An unfinished run edited down to nothing** drops on save, through the existing
  `entryWithoutZeroWork` call.

## Shipped content

([#652](https://github.com/celsaad/kettle/issues/652))

- **The seed gets one for-time exercise and a seed workout that uses it.** The seed is a one-of-each
  showcase (one `amrap`, one `emom`, one `cardio`), and a new user should see every type. That needs:
  - an SVG in `content/art/` within `:art`'s subset;
  - its accessible description;
  - `pt` and `ja` strings in the seed's tables;
  - `ShippedSeedTest` and `ShippedLibrariesTest` updated.
- **`kettlebell-basics` gets a for-time exercise** with its `kb-` prefix, so existing installs can
  import one, since the seed can't reach them. There is no new pack.
- **The "new shipped content goes in a pack" rule gains a one-line nuance** in both places it's
  stated, `docs/decisions.md` and root `AGENTS.md` ("Where things live"): a type showcase is the
  seed's job, and new content is still a pack's.
- **Load over distance** ([#664](https://github.com/celsaad/kettle/issues/664)) plans a race pack's
  wall-ball station on this type: one `for_time` exercise with `rounds: 1`, the reps in its name, and
  a `target_weight` the reader sets for their division.

## Strings, accessibility and the glossary

AGENTS.md's "Accessibility and i18n" rules apply as written. What they mean here:

- **The new strings:** the type, badge, filter and swap labels; the runner's "2 of 3", Done and Undo;
  the unfinished marker; the notification's detail lines ("Finished · 9:42" included); the summary;
  the Finished switch and the new refusal. The Japanese and Portuguese wording is checked by hand.
- **The Finished switch is `toggleable` with `Role.Switch`.** The frozen finish's Done and Undo are
  ordinary buttons at the runner's 48dp `MinTarget`.
- **The frozen finish is announced, not only drawn:** the stopped clock carries a
  `stateDescription` saying the time is taken and waiting for Done.
- **Tests driven in `pt`** (`@Config(qualifiers = "pt")`) cover the runner screen, the History
  editor and `ongoingContent`'s for-time lines.
- **`GLOSSARY.md` gains *For time*,** pointing at the code that names it: a fixed amount of work, N
  rounds of the same movements, done as fast as possible, scored by the time it took. Avoid "time
  trial" and "RFT".

## Testing

### Unit and conformance tests

- **The format:** every config and entry field, every refusal, and zero work, as `conformance/`
  cases.
- **Records,** as `conformance/records.yaml` cases: each step of both orders, ties, the AMRAP golden
  shift, and finished-only Progress points restarting on a rounds or load change.
- **The engine:**
  - the last tap freezing;
  - Done logging the tapped time;
  - Undo resuming with the time since;
  - `Rounds(target − 1)` from the frozen state behaving like Undo;
  - the cap ending a run unfinished;
  - pause excluded;
  - End from racing (unfinished) and from frozen (finished);
  - zero work dropped.
- **The History editor:** the cross-field refusal, and Extra reps clearing when Finished is switched
  on.
- **Every regression test must fail with its bug reintroduced.**

### Device checks

Timer reliability is the make-or-break issue, so **`scripts/session-check.sh` gains for-time checks**,
run on `Medium_Phone_API_37.0`. The script drives the runner through the debug receiver and taps
nothing, so it covers:

- a capped run reaching its cap with the screen off (step-end alert, logged at the cap);
- process death during the race and during the frozen finish, resuming with the right time.

Gestures it can't make go on the PR template's manual list, as the template asks:

- the notification's "Round N done", Done and Undo tapped from the lock screen;
- the weight stepper in pounds, saved without drift.

## Not doing

- **Per-round split times** (1:52 / 2:04 / 2:11). This plan logs total elapsed time only. **Splits
  are the natural extension of this one:** they would turn the entry into a list, make the screen a
  lap timer, enable a live ahead/behind line, and give CrossFit's tiebreak time.
- **Per-movement logging**, the one thing a circuit scoring mode would have given. A later extension,
  alongside splits.
- **Varying-rep schemes** (21-15-9, chippers). This plan covers only "N rounds of the same work";
  anything else lives in notes. That is a structural format change far larger than this.
- **A true `CAP + n` label.** It would need the entry to store its plan, which no entry does.
- **A new pack**, and **iOS**, which arrives with M8 and ports whatever `:shared` holds.
