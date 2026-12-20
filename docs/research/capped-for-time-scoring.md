# Research: how established formats score a capped for-time

> Throwaway research note for #646 (child of map #644). Lives only on the
> `research/capped-for-time-scoring` branch and is never merged. Facts with sources; the only
> opinion is the short "Implications" list at the end. Gathered 2026-12-20.

**Question.** A for-time workout (fixed work, scored by elapsed time) has a time cap and the athlete
doesn't finish. How is the result conventionally scored, displayed and ranked, and does a capped
result rank below every finished time?

## Short answer

- **CrossFit's own competitions score a capped for-time by reps completed at the cap, with a
  tiebreak time.** The score field is literally "Time or Reps at N Min." A finisher records a time
  and no tiebreak. A capped athlete records total reps plus the time of the last completed
  checkpoint, and ties on reps go to the faster tiebreak time.
- **A capped result ranks below every finished time.** The rulebook says this outright for team
  scoring ("ranked below any team whose score is a valid time and above any team that completes
  fewer reps"). For individuals it is implicit in the score shape (time if finished, otherwise reps).
  Competition Corner, a widely used competition-scoring platform, says it in so many words.
- **The leaderboard notation is "CAP + reps"** (e.g. `CAP + 24`), in CrossFit's own scoring
  announcements and in Competition Corner's docs.
- **"Time plus one second per missed rep" exists, but as an organiser's option, not CrossFit's
  rule.** Competition Corner offers it as an alternative and notes the arithmetic is error-prone.
  The current CrossFit rulebook (2024 V6, the copy that could be fetched) doesn't use it. A related
  idea shows up in its *penalty* rules: penalty seconds are added to a finished time, and if the
  adjusted time goes past the cap, reps are taken away instead.
- **Gym trackers are thin on this.** Wodify's public docs list a plain "Time (For Time)" measure
  with no cap handling. BTWB's support site says nothing about caps. SugarWOD's FAQ (indexed by
  search, but unreachable from here) says to put the cap as the score and the reps in notes. Strivee
  has a real "for time with cap" mode: finishers enter a time, non-finishers enter reps or
  rounds + reps. Strong and Hevy are set/rep loggers with no for-time format, so they don't apply.

## 1. CrossFit Games: rulebook and scorecards

### 1.1 Score shape: time if finished, reps if capped

Every 2026 for-time scorecard checked has the same two result fields: **"Time or Reps at
[cap] Min."** and **"Tiebreak Time"**.

- 2026 Open 26.1 (for time, 12-min cap): "A tiebreak time will be taken after each set of box
  jump-overs and each set of box step-overs. The LAST completed set of box jump-overs or box
  step-overs will be your tiebreak time. In the event of a tie on reps, the athlete with the faster
  tiebreak will win the tie. Athletes who complete the workout under the time cap will not enter a
  tiebreak score." Fields: "Time or Reps at 12 Min.", "Tiebreak Time".
  ([26.1 scorecard](https://games-assets.crossfit.com/s3fs-public/2026-02/CFG26%20Open%2026.1%20Scorecard_V9.pdf))
- 2026 Quarterfinals Workout 1 (for time, 12-min cap): "Your score is the total time taken to
  complete the workout, INCLUDING THE REST PERIOD." Tiebreak: "A tiebreak time will be taken after
  the completion of the first set of burpees. Athletes who complete the workout will not enter a
  tiebreak time. In the event of a tie on reps, the athlete with the faster tiebreak time will win
  the tie." The score sheet prints cumulative rep counts beside each movement (10, 30, 60, 90, 110,
  120), so a capped score is a single cumulative rep total.
  ([QF W1 scorecard](https://games-assets.crossfit.com/s3fs-public/2026-03/CFG26%20QF%20IND%20AG%20Workout%201%20Scorecard_V11.pdf))
- 2026 Individual Semifinals Workout 1 (for time, 15-min cap): "Record the time after each completed
  set of rope climbs. The LAST completed set will be the tiebreak time. Athletes who complete the
  workout under the time cap will not enter a tiebreak time. If athletes tie on total reps, the
  athlete with the faster tiebreak time will win the tie." The sheet has a TIME box after each set of
  rope climbs and cumulative reps up to 84.
  ([SF W1 scorecard](https://games-assets.crossfit.com/s3fs-public/2026-06/CFG26%20IND%20Workout%201%20Scorecard_V7.pdf))
- Search snippets of the 2025 Open 25.2 workout page (which renders client-side and couldn't be
  fetched) read: "For time-capped workouts, your score will be the total number of reps
  completed." ([25.2](https://games.crossfit.com/workouts/open/2025/2))

So the **tiebreak time is not the elapsed time at the cap**, which is the same for everyone capped.
It is the clock time at the athlete's **last completed checkpoint** (end of a round, set or
movement block), which is fixed per workout. Finishers have no tiebreak because their time already
orders them.

### 1.2 Ranking: capped below every finisher

From the 2024 CrossFit Games Rulebook V6, §1.29 "CrossFit Games Leaderboard – Teams":

> Workouts that challenge athletes to complete a stated amount of work as fast as possible
> (task-priority workouts) and also have a time cap may result in teams being ranked based on total
> time or total reps. […] If one or more team athletes fail to complete the workout (are
> time-capped), the team's score will be its total reps completed. The team will be ranked below
> any team whose score is a valid time and above any team that completes fewer reps. If teams
> ranked by total reps are tied in this workout, the higher rank will be awarded to the team with
> the fastest (lowest) aggregate time. For team athletes who are capped in the workout, the time cap
> will be used as the time they contribute to the team's aggregate time.

([2024 Rulebook V6, PDF](https://www.crossfit.com/wp-content/uploads/2023/01/21114340/2024_CrossFitGames_Rulebook_V6.pdf);
the current rulebook is at [games.crossfit.com/rules](https://games.crossfit.com/rules), which
renders client-side and couldn't be read here.)

That is the explicit statement of the ordering:
**every valid time < (better than) every reps-at-cap score; among capped scores, more reps is
better; equal reps fall to the tiebreak time.** No individual-division sentence matching it was
found, but the individual score shape (§1.1) is the same and nothing contradicts it.

Two other rulebook points bear on it:

- **Event placement → points.** §1.24 (Open), §3.07 (Semifinals) and §5.09 (Games) rank athletes
  *per workout* and then sum placements as points. Equal workout results share a rank ("Ties will
  not be broken for single workout results. More than one athlete can share a workout rank").
  Read with the scorecards, a tiebreak time makes two otherwise equal capped scores unequal.
- **Penalties sit on the same axis.** The video-review rules (2024 V6, Appendix): "If an athlete is
  assessed a minor penalty … the athlete's average cycle time for the no-repped movement will be
  calculated and doubled, then added as penalty time (for each no rep). Workouts that are scored by
  total repetitions completed will simply have the reps deducted from the athlete's score. […] If
  any penalty results in an adjusted time greater than the time cap, reps will be removed from the
  athlete's final score." A finished time pushed past the cap turns into a capped (reps) score,
  which only makes sense if the two form one ordered scale with the cap as the seam. The 2026
  Semifinals W1 sheet also uses fixed-second penalties (2 s per hang-clean no-rep, 10 s per
  rope-climb no-rep).

### 1.3 Notation: "CAP + reps"

CrossFit's own scoring announcements write a capped result as `CAP + n`. In the 2022 Games
"Scoring and Penalty Updates", one team score is recorded as **"CAP + 24"** (6 muscle-ups into the
4th round), another leaderboard entry is corrected from "CAP+9" to "CAP+2", and capped ties are
settled by comparing tiebreak times ("Khrennikov tie break time was 9:05, Medeiros 9:33").
([2022 Games scoring updates](https://games.crossfit.com/article/scoring-and-penalty-updates-2022-games);
client-side rendered, so these quotes come from the search index, not a direct fetch.)

## 2. "Time plus a penalty per missed rep"

- **Competition Corner** ("How do I handle time caps?") gives organisers two options. The default
  marks capped athletes CAP and enters completed reps. The alternative adds **1 second per rep not
  completed** to the cap, turning every result into a time. It warns this "is not always directly
  obvious on the leaderboard and requires a bit of math (which lends possible entry errors)", and
  says that if the workout has a built-in tiebreaker you need the per-second option.
  ([CC: time caps](https://help.competitioncorner.net/en/articles/1083317-how-do-i-handle-time-caps).
  The page now 404s when fetched directly, so this is from the search index.)
- Under the per-second scheme, a capped result still ranks below every finisher automatically:
  cap + k s > cap ≥ any finishing time (for k ≥ 1), and fewer missed reps means a lower time. The
  scheme gives the same order as CAP + reps but folds it into one number. It can't encode a
  checkpoint tiebreak unless the organiser adds one.
- **No current CrossFit rulebook or 2026 scorecard uses per-missed-rep seconds** for capped
  athletes. CrossFit's only time-per-rep arithmetic is the penalty rule in §1.2.

## 3. Competition Corner (scoring platform), leaderboard docs

"How does the leaderboard work?": "Time Capped, you will see this if an Athlete does not finish a
workout within the allotted time." The score shows as **"CAP + 15"**, and "This score is ranked
below anyone that finished a workout before the time cap."
([CC: leaderboard](https://help.competitioncorner.net/en/articles/1638521-how-does-the-leaderboard-work))

"How does scoring work?": the CAP option is only for timed workouts and has to be enabled in the
workout editor. Capped athletes rank below every finisher, and among themselves by completed reps.
Ties share a placement (two tied for 2nd push the next athlete to 4th). Organisers can add a
tiebreaker, but "tiebreakers are not supported in cumulative scoring".
([CC: scoring](https://help.competitioncorner.net/en/articles/1083241-how-does-scoring-work))

## 4. Gym workout trackers

| App | How a capped for-time is logged | Source | Confidence |
|---|---|---|---|
| **Wodify** | Docs list "Time (For Time) — Time scoring is used when the goal is to finish the workout as fast as possible … Example: Complete 3 rounds as fast as possible." No cap field and no capped-result entry are documented in the measures article or the workout-builder articles (searched the help-center API for "time cap", "capped", "timecap", "tiebreak": no relevant hits). | [Understand Measures for Scoring Workouts](https://help.wodify.com/hc/en-us/articles/208736778-Understand-Measures-for-Scoring-Workouts) (updated 2026-12-04) | High that it isn't documented; the in-app behaviour is unverified |
| **SugarWOD** | FAQ: "If the athletes reach the time cap, they can put the cap number for their score and add rep count and other notes from the workout in their notes section." That is the cap as the time score, reps as free text, and no structured capped state. | [FAQs for Programming Workouts](https://help.sugarwod.com/hc/en-us/articles/235882147-FAQs-for-Programming-Workouts). The host refused the TLS handshake from here, so the quote is from the search index, and the article is old (several years). | Medium |
| **BTWB (Beyond the Whiteboard)** | The support site (Freshdesk) has no article mentioning a time cap. Its supported "Timed" workout types are Rounds For Time, RFT with varying reps (21-15-9) and For Time. | [Tempus workout types](https://support.btwb.com/en/support/solutions/articles/35000213761-what-workout-types-are-supported-by-tempus-); search of support.btwb.com for "time cap" | High that it isn't documented; the in-app behaviour is unverified |
| **Strivee** (French gym app; added as the one tracker that documents this) | "If your WOD has a time cap, you will have two options." Option 1: a non-finisher enters "Rounds + Reps" and a finisher "will only enter their time". Option 2: a non-finisher enters "Reps", a finisher "will simply enter their time". Ranking isn't documented. | [Choose the right type of scoring](https://intercom.help/strivee-faq/en/articles/7182382-choose-the-right-type-of-scoring) | High |
| **Strong / Hevy** | Set/rep/weight loggers with no for-time or time-capped workout format, so not applicable. | Not investigated beyond that | — |

## Implications (for the cap ticket, #647 / #651)

- A capped for-time result is conventionally **a different kind of result, not a slow time**:
  either "finished in T" or "capped with N reps done (out of the total)". CrossFit's score field is
  "Time or Reps".
- The near-universal ordering is **any finish beats any cap; among caps, more work beats less**.
  A "best" or "last time" comparison that sorts by elapsed time alone would rank a capped run (its
  time equals the cap) above a slower finish when the cap is short. It only works if capped runs
  sort after finished ones.
- The display convention people will recognise is **`CAP + n`** (n = reps, or rounds + reps in
  some apps).
- **The tiebreak time is a competition device** (checkpoint time to separate equal rep counts). It
  needs per-round checkpoints, which is the per-round-splits follow-on #644 already defers.
- "Cap + 1 s per missed rep" collapses the result to one number with the same order, but it needs
  the total rep count, and the competition platform that offers it warns it misleads at a glance.
- The gym trackers checked mostly don't model a capped state at all (SugarWOD's advice is "put the
  cap as your time, reps in notes"), so a structured capped entry is not something users of those
  apps already expect.
