# Research: how other apps model carries and sled work

> Throwaway research note for #665 (child of map #664). Lives only on the
> `research/carry-and-sled-modeling` branch and is never merged. Facts with sources; the only
> opinion is the short "Implications" list at the end. Gathered 2026-12-20.

**Question.** How do gym trackers and race-training tools record a sled push, a sled pull, a farmer's
carry and walking lunges done for distance? For each: is it its own exercise type or a general one
with fields added; which numbers are logged (distance, load, time, sets); is the load per hand or in
total, and does a sled's own weight count; and what, if anything, counts as a personal record?

## Short answer

- **The trackers that model it properly give it its own exercise type, defined by its fields:
  weight + distance per set, with no time and no reps.** Hevy's public API names it
  `short_distance_weight`, one of eight exercise types, and its set object is a flat bag of nullable
  `weight_kg`, `reps`, `distance_meters` and `duration_seconds` that each type fills differently.
  Plates (a smaller tracker) has the same shape as "Weight for Distance", with sled push, sled pull
  and heavy farmer walks as its examples. Neither puts a weight on its cardio type, and neither
  puts a distance on its weight-for-reps type.
- **The trackers that don't model it force a workaround.** Garmin's FIT format has `carry` and `sled`
  exercise categories, but its logged `set` message carries only duration, repetitions and weight:
  no distance. A Garmin user reports Connect only accepts reps and weight for Sled Push and Farmer's
  Walk. CrossFit-style box software (Wodify, Strivee) scores one measure per component, so a carry
  is scored as *either* a weight *or* a distance *or* a time, never two together.
- **Time is the race's number, not the tracker's.** HYROX specifies each station as a fixed distance
  at a fixed load per division, and the race result is the time. Hevy's weight+distance set has no
  time field at all; a race-split view is a separate thing in the dedicated HYROX tools.
- **Sled load includes the sled.** HYROX's rulebooks and race page state every sled weight as
  "incl. sled" (e.g. 102 / 152 / 202 kg push). No tracker found documents a separate sled-tare field.
- **Carry load is per implement, written "2 × N kg".** HYROX's farmers carry is 2 × 16 / 24 / 32 kg
  kettlebells. Trackers disagree on what a logged dumbbell-style weight means: Strong doubles
  dumbbell weight for volume automatically on Android and optionally on iOS; Hevy's equipment
  settings treat a dumbbell value as one dumbbell. Nobody documents this for carries specifically.
- **Records: thin.** Hevy documents "Heaviest Weight" for weight types and "Longest Distance" for
  distance types, but no source states which records a `short_distance_weight` exercise gets. No
  tracker documents a combined load-times-distance record.

## Findings by source

### Hevy (primary: public OpenAPI spec)

Hevy's public API spec ([developers.hevy.com/openapi.json][hevy-api], "Hevy Public API Docs") is
the most precise first-party statement found.

- `CustomExerciseType` enum: `weight_reps`, `reps_only`, `bodyweight_reps`,
  `bodyweight_assisted_reps`, `duration`, `weight_duration`, `distance_duration`,
  `short_distance_weight`. It is the `exercise_type` of `CreateCustomExerciseRequestBody`.
- Every set, in workouts, routines and exercise history, has the same nullable fields:
  `weight_kg` ("The weight in kilograms"), `reps`, `distance_meters` (an integer, "The distance in
  meters"), `duration_seconds`, `custom_metric` ("Currently used for steps and floors") and `rpe`.
  The type decides which of them are filled. So the type is a **field selection over one shared set
  shape**, not a separate record structure.
- Types pair two dimensions: `weight_duration` (weighted holds), `distance_duration` (cardio) and
  `short_distance_weight` (carries and sleds). There is no weight + distance + duration type, so a
  sled push in Hevy logs metres and kilograms, **not how long it took**.
- Weight is stored in kilograms regardless of the user's unit, which `UserInfo.weight_unit` holds
  separately. Kettle stores weights the same way.
- Hevy's own custom-exercises page (blocked to automated fetch; quoted from the search index)
  describes the types as including "distance & duration (e.g., rowing), or weight & distance
  (e.g., suitcase carry)" ([hevyapp.com/features/custom-exercises][hevy-custom]). The help
  center says an exercise's type can't be changed after creation; to switch, you duplicate it,
  which resets the data ([help article][hevy-howto], via search index).
- Records: Hevy's PR article lists Heaviest Weight, Best 1RM, Best Set Volume and Best Session
  Volume for weight exercises, and Longest Distance / Longest Time for distance and cardio
  ([Hevy PRs][hevy-pr], via search index). **Not found:** which of these a `short_distance_weight`
  exercise shows.
- Per hand vs total: Hevy Trainer's equipment settings say a dumbbell weight is "one individual
  dumbbell", and the trainer displays the combined weight for two-dumbbell exercises
  ([Hevy Trainer settings][hevy-trainer], via search index). Nothing is documented for carries.

Hevy's help center and marketing site return 403 to automated fetches, so those three claims rest on
search-index excerpts of the first-party pages, not a direct read. The API spec was read directly.

### Plates (secondary tier; first-party feature page)

Its exercise page lists nine tracking types: "Weight for Reps", "Bodyweight for Reps",
"Weighted Bodyweight", "Assisted Bodyweight", "Duration", "Weight for Duration" (farmer carries,
loaded holds, suitcase carries), "Distance & Duration", "Steps for Duration" and "Weight for
Distance" (sled push, sled pull, heavy farmer walks) ([Plates exercises][plates]). It is the same
taxonomy as Hevy's, nearly name for name. Note that **farmer carries appear under both** weight for
duration and weight for distance, since a carry can be done for time or for metres.

### Strong (first-party help center; categories not documented)

- Strong's help center doesn't list its exercise categories. Its Focus Metric article says the
  metrics on offer "depend on the category of the exercise": Volume, Reps, Time (total or average)
  and Distance (total) ([Strong focus metric][strong-focus]).
- The CSV export, as quoted in user posts and third-party importers, has per-set columns `Weight`,
  `Reps`, `Distance`, `Seconds` ([intervals.icu forum][strong-csv]). So the file *could* hold a
  weighted distance set. **Not verified:** whether any Strong category lets you enter weight and
  distance together. No first-party source says so.
- Dumbbells: "On Android, weight for all dumbbell exercises is automatically doubled"; on iOS,
  "Count Dumbbells Twice" is an opt-in setting that affects volume and volume charts
  ([Strong dumbbells][strong-db]). It is the clearest documented case of a tracker deciding a
  per-implement vs total convention for you, and it differs between platforms in the same app.

### Garmin (primary: the official FIT SDK profile)

From the official FIT JavaScript SDK's `src/profile.js` ([garmin/fit-javascript-sdk][fit-sdk],
v21.223.0):

- `exerciseCategory` includes `carry` (3), `lunge` (17) and `sled` (45). `carryExerciseName`:
  `barHolds`, `farmersWalk`, `farmersWalkOnToes`, `hexDumbbellHold`, `overheadCarry`,
  `dumbbellWaiterCarry`, `farmersCarryWalkLunge`, `farmersCarry`, `farmersCarryOnToes`.
  `sledExerciseName`: `backwardDrag`, `chestPress`, `forwardDrag`, `lowPush`, `push`, `row`. So
  carries and sleds are **named exercises inside a strength category**, not a separate type.
- The logged `set` message's fields are `timestamp`, `duration` (s), `repetitions`, `weight` (kg),
  `setType`, `startTime`, `category`, `categorySubtype`, `weightDisplayUnit`, `messageIndex` and
  `wktStepIndex`. **There is no distance field on a set.**
- The planned `workoutStep` message can express it: `durationType` includes `distance`, and the
  step carries `exerciseCategory`, `exerciseName` and `exerciseWeight`. A *planned* "sled push,
  50 m, 152 kg" is representable. A *logged* one loses the distance.
- Matching that, a Garmin Connect user reports Sled Push "only allows you to enter reps and weight"
  though it's done over distance, and the same for Farmer's Walk ([Garmin forum][garmin-forum];
  user report, not an official statement).
- No built-in HYROX activity was found on garmin.com. The race-day tools are third-party Connect IQ
  apps that record each run and station as a named **lap** ([Connect IQ store search][garmin-ciq]),
  meaning time and GPS distance per lap, with the station's load not recorded at all.

### CrossFit-style box software (first-party help centers)

- Wodify's measures are single-metric: Time, Weight ("A single weight entry"), Total Weight,
  Distance ("Total distance accumulated"), Calories, Each Round for Weight/Distance/Time/Reps,
  AMRAP variants, No Measure. Its FAQ suggests separate components in one workout when you need two
  scores, e.g. one for weight and one for distance ([Wodify measures][wodify]).
- Strivee's scoring types are likewise one unit each: Weight, Meters, Feet, Inches, and so on
  ([Strivee scoring][strivee]).
- In this model the prescription (load, distance) lives in the workout's text, and only the
  score is structured. A carry is "for time" or "for distance" or "for load".
- **Not reached:** SugarWOD and Beyond the Whiteboard publish no findable docs on carries.

### HYROX, the race that defines the stations (primary: rulebooks and race page)

From HYROX's race page ([hyrox.com/the-fitness-race][hyrox-race]) and the season rulebooks
([Singles][hyrox-singles], [Relay][hyrox-relay]; PDF text read via search-index excerpts, the race
page read directly):

| Station        | Distance            | Load (by division)                                 |
| -------------- | ------------------- | -------------------------------------------------- |
| Sled push      | 50 m (4 × 12.5 m)   | 102 / 152 / 202 kg **incl. sled**                  |
| Sled pull      | 50 m                | 78 / 103 / 153 kg **incl. sled**                   |
| Farmers carry  | 200 m               | 2 × 16 / 2 × 24 / 2 × 32 kg kettlebells            |
| Sandbag lunges | 100 m               | 10 / 20 / 30 kg (one sandbag)                      |

- A station is specified as **distance + load**, and the athlete's result is the time. The page
  links results to a separate rankings site and doesn't describe split structure.
- Sled weight is the total moved, sled included. The farmers carry is per hand, written as a
  count times a weight. Lunges carry a single implement.
- There are two lane formats for the push (4 × 12.5 m in the rulebook, "2 × 25 m" on the race
  page), which is a venue detail, not a different distance.

## Gaps

- Hevy's help center couldn't be fetched directly. Its records list for `short_distance_weight`
  in particular is unconfirmed.
- Strong's category list isn't documented anywhere first-party.
- ROXFIT (the official HYROX training app) and the Connect IQ HYROX apps publish nothing about how
  a *training* sled set is logged with load, only race-lap timing.
- No source documents a "sled tare" field or a combined load × distance record.

## Implications for Kettle's choice (opinion)

- **The field consensus is "a new type", and a narrow one: weight + distance, no reps.** It
  argues against `distance on reps` (nobody models a carry as reps; Garmin's reps-only logging is
  the thing users complain about) and is neutral-to-against `weight on cardio` (nobody does it, and
  cardio's time/pace semantics leak in).
- **Hevy's design is close to Kettle's log already:** a type that selects which of the shared
  per-set fields apply. Kettle's entries already hold `weightKg` (reps) and a distance (cardio), so
  a new type can reuse both rather than invent fields.
- **Decide whether time is logged.** Hevy drops it, but HYROX training is all about it, and
  Kettle's cardio already runs a count-up and logs a time for a distance-only step. Logging the time
  is cheap, and it gives the race-split follow-on something to read later.
- **"Load" should mean total moved, sled included,** matching how HYROX writes it, and a carry
  should state its convention explicitly (HYROX's "2 × 24 kg" is per hand). Strong's
  platform-dependent dumbbell doubling is the cautionary tale: a shared YAML file can't let the
  meaning of a weight depend on the reader. Either store the total, or store per-implement plus a
  count. Don't leave it implicit.
- **Records have no prior art worth copying.** The cheapest defensible rule for `entryBest` is
  "heaviest load at at least the prescribed distance", with distance-only or time-only bests
  deferred, the same cut cardio already takes.

[hevy-api]: https://developers.hevy.com/openapi.json
[hevy-custom]: https://www.hevyapp.com/features/custom-exercises/
[hevy-howto]: https://help.hevyapp.com/hc/en-us/articles/35700328894103-How-to-Create-Custom-Exercises-in-Hevy
[hevy-pr]: https://help.hevyapp.com/hc/en-us/articles/35649367857175-Personal-Records-PRs-and-Set-Records-Explained-How-They-Work-in-the-Hevy-App
[hevy-trainer]: https://help.hevyapp.com/hc/en-us/articles/43572343844247-How-Hevy-Trainer-Settings-Work
[plates]: https://plates-landing-32k.pages.dev/features/exercises
[strong-focus]: https://help.strongapp.io/article/226-focus-metric
[strong-csv]: https://forum.intervals.icu/t/import-strong-data-weightlifting-app/5531
[strong-db]: https://help.strongapp.io/article/101-how-are-dumbbell-exercises-counted
[fit-sdk]: https://github.com/garmin/fit-javascript-sdk/blob/main/src/profile.js
[garmin-forum]: https://forums.garmin.com/apps-software/mobile-apps-web/f/garmin-connect-web/417875/recording-sled-push-farmer-s-walk-exercises
[garmin-ciq]: https://apps.garmin.com/en-US/apps/d322c2aa-5fd0-4c32-bca6-a4f87d3074d6
[wodify]: https://help.wodify.com/hc/en-us/articles/208736778-Understand-Measures-for-Scoring-Workouts
[strivee]: https://intercom.help/strivee-faq/en/articles/7182382-choose-the-right-type-of-scoring
[hyrox-race]: https://hyrox.com/the-fitness-race/
[hyrox-singles]: https://maintain.hyrox.com/rulebooks/HYROX_RulebookSingles_EN.pdf
[hyrox-relay]: https://maintain.hyrox.com/rulebooks/HYROX_RulebookRelay_EN.pdf
