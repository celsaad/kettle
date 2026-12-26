# Glossary

The domain's own words, as the code and the docs use them. One entry per term; the code names it in
the files each entry points at.

## Catch-up

The runner engine bringing a session up to a moment it didn't observe — a return after a gap, or a
Resume after process death — **by replay**: each step that ends by itself ends at its own moment and
the next starts there, through to the first step only the user ends, a pause, or the end of the
workout. A replayed rest logs its planned length, and the time between the last such end and the
moment of return belongs to the step then on screen. The steps a replay passes play no cues and post
no step-end alert; only the last end it crosses is announced, as a live end is. `:shared`'s
`RunnerTiming.kt` (`replayed`); `upcomingStepEnds` in `RunnerWake.kt` lists the moments a catch-up
would cross. Decided in #404, the last-end alert in #546's review.

## Equipment

The items an exercise needs at hand, such as a dumbbell or a bench. It belongs to the exercise alone:
a workout's equipment is everything its exercises need, combined, and is never stated separately.
_Avoid_: gear, kit, props

## For time

A fixed amount of work, N rounds of the same movements, done as fast as possible and scored by the
time it took. A run that reaches its cap first is unfinished, scored by the rounds it reached. The
YAML type is `for_time`; `:shared`'s `ExerciseConfig.ForTime` and `SessionEntry.ForTime` name it.
_Avoid_: time trial, RFT

## Loaded distance

A set distance covered under a load, set after set: sled push and pull, carries, walking lunges. The
time each set took is logged, never prescribed. Bodyweight distance work, such as burpee broad jumps,
stays cardio. The YAML type is `loaded_distance`; `:shared`'s `ExerciseConfig.LoadedDistance`,
`SessionEntry.LoadedDistance` and `RunnerStep.LoadedDistance` name it, and the badge and library
filter read "Loaded".
_Avoid_: carry (it reads wrongly on a sled), distance on its own (that is what cardio measures)

## Known equipment

An item of equipment from Kettle's own vocabulary, which every reader sees in their own language. Any
other item is the user's own words and reads exactly as written, as an exercise name does.
_Avoid_: closed list, catalogue

## Ladder

A chain of exercises of one type from easier to harder, each naming the next with `next:`, such as
incline push-up → push-up → diamond push-up. Only the link forward is stored; the exercise before one
is whichever names it, and there is none when two do. Moving up a ladder is a swap for the session,
never a change to the workout. `:shared`'s `Ladder.kt`; the merge's `ladderProblem` in `Merge.kt`.
_Avoid_: progression (that is the whole of #714's rule), chain, variation tree

## Library item

An exercise, a workout or a program: the three kinds of thing the library holds and the three editors
edit. A logged session is not one. An editor's edit of one runs through `LibraryItemEditor` in `:app`'s
`shell/files`, each kind bringing only its own rules (`LibraryItemKind`).

## Next up

What Today offers to start: the next slot of the program Today runs, or, with no program, a workout
of the day, which holds for the whole day. A rest slot is a Next up with nothing to start. Anything
else that shows what's next, the home-screen widget included (#703), shows this same one rather than
working out its own. `:shared`'s `NextUp.kt` and `ProgramPlaces.kt`.
_Avoid_: today's workout, up next (the runner's Coming up is what's left *within* a session)

## Slot

One entry of a program's `weeks`, and its identity: its `(week, day)`, the pair a logged session
records as where it was in the program, which Today, Program detail and the runner resolve it by. A
week with one slot may omit `day`; a week with two or more labels every slot, each differently. A
slot has no id: the program editor's Save moves the log along when it moves one, and unplaces the
sessions of one it removes (their week and day cleared, the program kept). `:shared`'s
`ProgramSlots.kt`, the rule in `ProgramSchema.kt`. Decided in #461.
_Avoid_: program week (for one entry of a week with several), day (for the pair)
