# Changelog

> **What shipped, per release, plus the Play release notes that went out with it.** Why things are
> the way they are is in [`docs/decisions.md`](docs/decisions.md); what's still open is in
> [`docs/open-work.md`](docs/open-work.md). This file is the record of *what changed and when* — it
> is not a backlog and nothing here is planned work.

Versions are the `kettle.versionName` / `kettle.versionCode` pair in
[`native/android/gradle.properties`](native/android/gradle.properties), which the build reads. Each
store platform has its own build number, raised only when that platform ships; the version name is
shared, taken from this file's heading.

**Play release notes are per release, per language, 500 characters each, and are not cumulative** —
every version needs new ones. Copy is written for en-US, pt-BR and ja-JP; include a language tag only
once the Play Console really carries that language, since an unsupported tag is rejected on upload.
The limits and the upload format live in [`store/README.md`](store/README.md); the copy itself lives
here, next to what it describes.

---

## Unreleased

### What changed

- **Closing an editor with unsaved changes asks first**, for exercises, workouts, programs and past
  sessions. The ×, back and dragging the sheet down used to drop what you'd typed without a word. Now you
  can keep editing, with everything as you left it, or discard the changes (#766).
- **Your notes stay out of the phone's system log.** When Kettle couldn't read your library and set it
  aside, its log line quoted the part it stopped at. Now it says only where that was (#774).

---

## 0.22.1 — versionCode 30, 29 December 2026

### What changed

- **The home-screen widget's words are centred**: the workout, its week and its equipment sit in the
  middle of the space above Start, rather than in the top corner. A wide, short widget, with Start at
  the end of the row, still reads from the left (#753).
- **The home-screen widget is always dark**, instead of following your phone's light or dark setting
  (#753).

### Play release notes

Counted at 156 (en-US) and 175 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

Two blocks, as in 0.8.0 onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

The home-screen widget looks tidier: your next workout now sits centered above Start, and the widget is always dark, whatever your phone's theme.
</en-US>
<pt-BR>
Novidades

O widget da tela inicial está mais bonito: seu próximo treino agora fica centralizado acima de Iniciar, e o widget é sempre escuro, seja qual for o tema do celular.
</pt-BR>
```

---

## 0.22.0 — versionCode 29, 29 December 2026

### What changed

- **Name your circuits**: a circuit can have a name, such as Warm-up or Finisher, set in the workout
  editor or written as `name:` in the YAML. Coming up, the workout screen's round line and the
  program editor show it in place of "Circuit", so a workout of several circuits tells them apart
  (#699).
- **Holds climb ladders too**: a timed hold with a target now gets "Ready to progress" once every set
  lasted to where it stops by itself, and names the next exercise in its ladder if it has one, as
  bodyweight reps already did. A hold with no target never does (#732).
- **Calisthenics Ladders gains a plank ladder**: knee plank → plank → long-lever plank → RKC plank,
  3 holds of 20–40s, at the end of the full-body workout. If you already imported the pack and moved
  a ladder up by editing the workout, importing it again replaces that workout: check your steps
  afterwards (#732).
- **A home-screen widget**: what Today has next, on your home screen. Tap it to see the exercises, or tap
  Start to begin. It resizes, follows your phone's light or dark setting, and shows your program's rest
  days. Add it from your launcher's widget picker (#703).
- **Large text on a small screen keeps what you log in view**: on a short screen or in split screen,
  an EMOM's "Reps this minute" now sits above the clock, and a loaded distance's load, on the set and
  as the next set's load during its rest, comes right after the exercise's name, rather than a scroll
  below the clock (#730).
- **Drawings for eight Calisthenics Ladders exercises**: the harder push-ups, squats, bridges and the
  rest that came without one in 0.21.0 now have their own (#729).

### Play release notes

Counted at 332 (en-US) and 389 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

Two blocks, as in 0.8.0 onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

A home-screen widget shows what's next in your training: tap Start to begin. Circuits can have names, like Warm-up or Finisher. Timed holds now climb ladders too, and Calisthenics Ladders gains a plank ladder, plus drawings for eight exercises. With large text on a small screen, the reps and loads you log stay in view.
</en-US>
<pt-BR>
Novidades

Um widget na tela inicial mostra o que vem a seguir no seu treino: toque em Iniciar para começar. Circuitos podem ter nome, como Aquecimento ou Finalização. Isometrias agora também têm progressões, e o pacote Progressões de Calistenia ganha uma de prancha e desenhos para oito exercícios. Com texto grande em tela pequena, as repetições e cargas que você registra ficam à vista.
</pt-BR>
```

---

## 0.21.0 — versionCode 28, 27 December 2026

### What changed

- **For time, a new exercise type**: a set number of rounds done as fast as you can, scored by the
  time it took. Tap each round as you finish it; the last tap stops the clock, and Done logs the time.
  An optional cap ends the run unfinished, with the rounds you reached. Your best times show as
  records and on Progress. The starter library has a "3 Rounds For Time" workout, and Kettlebell
  Basics gains a for-time workout you can import.
- **AMRAPs can carry a load**: an AMRAP or a for-time exercise can have a target weight, which the
  runner shows and lets you change, and History lets you edit. An AMRAP record now counts a heavier
  load first, then more rounds, then more extra reps.
- **Loaded distance, a new exercise type**: a set distance covered under a load, set after set — sled
  push and pull, carries, walking lunges. Each set counts up until you tap Done, with the load you
  set on the set or during the rest before it; the time is what's logged. Records rank more distance,
  then a heavier load, then a faster time, and "Against last time" says how much faster you were at a
  load that held. History lets you correct the distance and each set's time. The starter library has
  a Farmer's Walk, and the format reference now says what a stored load means for a pair of
  dumbbells or a sled.
- **Hybrid Race, a new starter pack**: race-style training with sled push and pull, carries, sandbag
  lunges, wall balls and 1 km runs — station workouts, a run-and-stations circuit, an engine day, a
  full race simulation and a four-week program. It ships no loads, so it fits every division: you
  write in your own.
- **Tabs down the side on wider screens**: on a tablet, an unfolded foldable or a wide window, Today,
  Library and Progress sit in a rail at the side instead of a bar at the bottom. Settings and the
  exercise and program pages open beside it, and tapping a tab closes them.
- **The workout screen fills a tablet**: on a tablet, an unfolded foldable or a wide window, the clock
  and the rep counter grow to fit the screen while the buttons stay their usual size, and from 840dp
  the reps step puts the exercise, its load and Log set beside a large counter.
- **Progress side by side on wider screens**: on a tablet or an unfolded foldable, when there's room
  for both, Progress shows Overview and Sessions next to each other instead of behind tabs.
- **Library's list and pages side by side on wide screens**: on a tablet in landscape or a wide window,
  an exercise or a program opens next to Library's list, which stays where you left it, search and
  all. Tap another row to switch; back closes the page.
- **Pick Kettle's language apart from your phone's**: on Android 13 and later, Kettle now appears in
  Settings → Apps → Kettle → Language, so you can use it in English, Portuguese or Japanese whatever
  language the phone is set to.
- **An AMRAP's progress counts rounds**: Progress and the end of a session showed an AMRAP's best as
  reps ("7 reps · ▲ 1 rep"); they now say rounds (#712).
- **Aim for one more rep**: on an exercise with a rep range, the set that did the fewest reps last
  time now aims for one more, shown beside the target ("aim 5 · target 8–12"). Every other set aims
  at what it did, so you add a rep each session until every set reaches the top, then Try offers more
  weight. A set below the range now starts at what you did last time rather than the bottom of the
  range. On a bodyweight exercise at the top, "Ready to progress" opens Swap so you can move to a
  harder one (#714).
- **Buttons and fields have a visible edge**: the editors' steppers, fields and add buttons, Import,
  Support's tips and the workout keypad drew a faint hairline; they now draw a 3:1 outline (#718).
- **Large text keeps words whole**: on a small phone at the largest text size, headings, a program's
  Start and Preview, and Library's search hint wrap or stack rather than split a word (#718).
- **Exercise ladders**: an exercise can name the harder one to move on to, such as push-up → diamond
  push-up. Pick it under "Next exercise" in the exercise editor, or write `next:` in the YAML. When a
  bodyweight exercise is ready to progress, the workout screen names the next one and swaps it in for
  that session with one tap. An exercise's page shows the one before and after it.
- **Calisthenics Ladders, a new starter pack**: push-up, squat, pull-up and hip ladders you can do at
  home, in one full-body workout three days a week, each starting on its first, easiest step (#715).
- **A forgotten workout ends by itself**: a session left waiting for you while Kettle is in the
  background, on a set or paused, ends after 30 minutes with nothing happening. The sets you logged
  are kept, the set on screen isn't logged, and the session ends at the last thing you did, not when
  it timed out. A silent notification says so. Settings → End forgotten workouts picks 15, 30 or 60
  minutes, or Off. A rest, a hold or an interval running its clock is never cut short (#723).

### Play release notes

Counted at 334 (en-US) and 371 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

Two blocks, as in 0.8.0 onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

Two new exercise types: For time and Loaded distance (sled, carries, lunges), plus the Hybrid Race and Calisthenics Ladders packs. An exercise can name the harder one to move on to, and a set now aims for one more rep. Tablets and foldables get a side rail and side-by-side screens. A forgotten workout now ends by itself.
</en-US>
<pt-BR>
Novidades

Dois novos tipos de exercício: Por tempo e Distância com carga (trenó, carregamentos, avanços), além dos pacotes Prova Híbrida e Progressões de Calistenia. Um exercício pode indicar o próximo, mais difícil, e uma série agora mira uma repetição a mais. Tablets e dobráveis ganham uma barra lateral e telas lado a lado. Um treino esquecido agora termina sozinho.
</pt-BR>
```

---

## 0.20.0 — versionCode 27, 21 December 2026

### What changed

- **See what equipment a workout needs**: a workout's preview lists everything its exercises are
  tagged with under "You'll need", so you know what to get out before you start. Library's exercise
  rows show their equipment after the target, an exercise's page lists it under "Equipment", and the
  Library search finds exercises by their equipment too, with names that match listed first and the
  matched words marked (#394).
- **Tag an exercise's equipment in the app**: the exercise editor has an optional "Equipment" list.
  Type to see matching equipment in your language and items you've already used on other exercises,
  or add your own words as written. Each item has its own remove button (#395). Text left in the field
  isn't lost: Save offers to add it first, and closing the editor asks (#634).
- **A load you pick sticks when you log from the notification**: picking last time's set or "Try"
  and then pressing Log set on the lock-screen notification or a watch now saves that load as the
  exercise's new target, as logging on the phone always did.
- **Clearer names for import and export**: the link under Library's title and the Settings row that
  read "exercises.yaml" now say "Import & export", as does the sheet they open. On the import screen,
  "Choose exercises.yaml" is now "Choose a file".

### Play release notes

Counted at 168 (en-US) and 190 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

Two blocks, as in 0.8.0 onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

See what equipment a workout needs before you start, and tag your exercises' equipment in the editor. Library search finds exercises by their equipment too.
</en-US>
<pt-BR>
Novidades

Veja de que equipamento um treino precisa antes de começar e marque o equipamento dos seus exercícios no editor. A busca da Biblioteca também encontra exercícios pelo equipamento.
</pt-BR>
```

---

## 0.19.0 — versionCode 26, 16 December 2026

### What changed

- **Do an exercise out of order**: when the next machine is taken, open Coming up during a session
  and tap an exercise or a circuit further down to do it now. It moves up to where you are, and what
  you were on, with any sets you hadn't finished, follows it, so nothing gets skipped. The workout in
  your library keeps its order (#629).

### Play release notes

Counted at 171 (en-US) and 188 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

Two blocks, as in 0.8.0 onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

Machine taken? During a session, open Coming up and tap an exercise further down to do it now. What you were on waits right behind it, so nothing gets skipped.
</en-US>
<pt-BR>
Novidades

Aparelho ocupado? Durante a sessão, abra A seguir e toque em um exercício mais abaixo para fazê-lo agora. O que você estava fazendo espera logo atrás, então nada fica para trás.
</pt-BR>
```

---

## 0.18.0 — versionCode 25, 29 November 2026

### What changed

- **Open it goes back to an item you already have open**: on a name that's taken, Open it now takes
  you back to that item's editor or page when it's already open further back, instead of opening a
  second copy over it whose Save would overwrite the first's. If a screen it closes on the way has
  unsaved changes, it asks first (#569).
- **Deleting a workout right after a quick-add works**: confirming Delete workout while an exercise
  you just created in its picker was still being saved closed the confirm and did nothing. The delete
  now waits for that save, then goes ahead (#612).
- **Small outlined buttons have a visible edge**: Import's Copy and Paste buttons, the YAML view's
  Copy and Share, and the "Open it" and "Use the existing" buttons now draw their outline at the 3:1
  contrast of the app's other unfilled controls, instead of a faint hairline (#569).
- **Import no longer undoes a change made while it waited**: an edit saved, or a load adopted in a
  session, while Import's preview was open behind it is now kept when you tap Merge, rather than
  quietly reverted to the library as it was when you reviewed the file (#610).
- **A new item no longer replaces one with the same name**: creating or renaming an exercise, a
  workout or a program to a name you already have, such as a second "Plank", now says so instead of
  quietly overwriting the first and everything that used it. Open it takes you to the one you have,
  and in a workout's quick-add, Use the existing Plank adds that one to the workout. Importing a file
  still updates items by id, as before (#609).
- **Changing the display size keeps what you were typing**: changing Settings › Display › Display
  size with an editor open no longer throws away your unsaved changes, just as a font-size change
  doesn't (#468).
- **Editing a program keeps your place in it**: moving a week, renumbering the weeks after one you
  delete, or renaming a day you've trained now moves your logged sessions with it, so Today still
  offers the session after your last one. Sessions of a week or day you delete stay in your history
  but no longer count toward your place. A week with two or more sessions now needs a day label on
  each, all different: Import says which week and day break that, and a library already on your phone
  that does is fixed at launch by labelling those sessions A, B, C…, your logged sessions following
  wherever a session's slot is unambiguous (#461).
- **Paste or share a whole chat reply**: when an assistant's reply wraps the YAML in a code block,
  Import now reads the block and leaves the chat around it, so you don't have to copy just the code
  (#569).
- **A share no longer costs you what you were typing**: a library shared from another app, or a
  `kettle://` link to a screen, now opens over the editor you had open, and back takes you to it as you
  left it (#569).
- **Deleting a program opened from a link keeps the editor under it**: when a `kettle://` link opened
  a program over an exercise you were editing, deleting the program now takes you back to that
  exercise as you left it, rather than to Programs (#569).
- **Kettle asks before a link throws away your edits**: a `kettle://` link that would close an editor
  with changes you haven't saved now asks whether to discard them or keep editing (#569).
- **An exercise can list its equipment in your library file**: `equipment: [barbell, bench]`. The
  exercise screens don't show it yet, but editing the exercise in the app doesn't lose it, and Import's
  preview lists the items a file adds or takes away, with a warning for those it takes away. The
  format page has the details and the items Kettle knows by name (#393).
- **Do a past workout again**: open a session in Progress › Sessions and tap Start again to begin a
  fresh one of the same workout, or the same program day, as it is in your library now. If the workout
  has been deleted since, the button says so instead (#281).
- **Type a count instead of tapping +**: in the exercise editor, tap a count, such as sets, reps or
  rounds, and type the number. A 50-rep or 100-round exercise no longer takes dozens of taps (#463).
- **Times read the same everywhere**: every time on screen is now minutes and seconds, as the timers
  show it: "work 0:30 · rest 0:30" rather than "30 s work · 30 s rest", in the library, the workout
  preview and editor, the workout screens, History and Progress. A HIIT, EMOM or AMRAP line names its
  type the way the library does, not as it's spelled in the file (#462).
- **Open a library from another app**: share YAML from a chat, or open a `.yaml` file from Files or a
  download, and Kettle opens it in Import's preview, ready to check and import. Nothing changes until
  you tap Import. A file your phone labels only as "binary" still goes through Import's file picker
  (#514).
- **Sounds off means quiet**: turning workout sounds off now also stops the vibration on each new
  step during a workout (#301), and the notification when a step ends no longer plays a sound,
  vibrates or pops up as a banner. It still shows on your lock screen and your watch (#569).
- **Run your workout from the lock screen, or your watch**: the workout notification now has the
  buttons you need between sets, such as Log set, Skip rest, +30s, Done, Back (or Undo, right after
  a set) and Resume, and "Round N done" for an AMRAP. It leads with the exercise and what logging
  will record, so you can see what a tap does. On Android 16 and a Wear OS 7 watch it shows on your
  wrist too, with the timer, and with no watch app to install. None of it goes online (#552).
- **No more freeze opening your file as YAML**: "Open as YAML", which showed the whole library as
  text, is gone. On a large library it froze the app for several seconds before it appeared. Share
  file still hands over the whole file, and one exercise's YAML is still on its own page (#526).
- **Sets start from last time**: a set's reps now open on what you did in that set last time, kept
  within the exercise's rep range, and its load on last time's (never below the target). Add weight,
  by Try or by hand, and the reps start again from the bottom of the range. Tapping last time's set
  takes its reps as well as its load.
- **Smoother with a long history**: logging a set, editing or deleting a session, and changing a
  setting no longer re-read every session you've ever logged. Kettle now reads them all only when
  you come back to the app, so a big history stops slowing down every tap (#324).
- **Type tags translated, and AMRAPs counted right**: an exercise's type tag (Hold, Reps,
  Cardio, Rest) is now in your language. Ending a session early no longer calls an AMRAP "not
  started" once you've logged a round. The finish screen counts rounds, not sets, for a session of
  intervals alone, as Sessions already does (#520).
- **A session that ran on without you is logged as it ran**: if the app is closed in the middle of a
  workout, Resume now picks it up where the timers would have reached by then, with every timed hold,
  round, minute and rest that ended along the way logged, each at its own length. Before, it moved
  on one step at most (#420).
- **A late tap stays on its own step**: tapping Back, Undo, +30s or −15s just as a rest ends by
  itself, "Round N done" or a reps stepper just as an AMRAP's time or an EMOM's minute runs out, or
  the load or effort just as you log a set with no rest after it, no longer lands on the step that
  follows it. Before, a late Back threw away the round you'd just started and sent you back to the
  rest, a late +30s stretched that round instead of the rest, and a late round, stepper, load or
  effort was counted on the next step before you'd done any of it (#551, #555, #556).
- **Steadier workout screens**: pausing an AMRAP no longer moves its buttons, so a quick second tap
  where Pause was resumes instead of logging a round. Nor does logging a round: on a narrow phone,
  the buttons used to jump between one row and two as the round number grew, putting Back or Pause
  where "Round N done" had been. A rest you come back to after Kettle closed now says Paused, as
  every other paused timer does. In a circuit, "Add load" lets you put a weight on a bodyweight move,
  such as a vest on push-ups. On a small phone with large text, the top of a set scrolls, so Back and
  Log set stay full size (#521, #566).
- **Start again follows Today's place in your program**: on the session Today counts your place from,
  Start again runs that program day again, with its week's changes, even when your latest session was
  under a program you've since deleted, or on a day you've since removed. Before, it started only the
  bare workout and logged it outside the program (#611).

### Play release notes

Counted at 52 (en-US) and 40 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

A generic note, by the maintainer's choice: the list above is too long to condense into 500
characters. Two blocks, as in 0.8.0 onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

A bunch of new updates and improvements.
</en-US>
<pt-BR>
Novidades

Várias novidades e melhorias.
</pt-BR>
```

---

## 0.17.1 — versionCode 24, 17 November 2026

### What changed

- **A much smaller app**: Kettle now leaves out the library code it never uses, so the download is
  much smaller. Nothing you can see changes (#367).

### Play release notes

Counted at 30 (en-US) and 33 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

A generic note: nothing in this release is visible in the app. Two blocks, as in 0.8.0 onwards: the
Play listing does not carry ja-JP.

```
<en-US>
What's new

Fixes and updates.
</en-US>
<pt-BR>
Novidades

Correções e melhorias.
</pt-BR>
```

---

## 0.17.0 — versionCode 23, 16 November 2026

### What changed

- **Session sounds no longer pause your music**: a tick or cue used to make some music apps stop
  for a moment and start again. The sounds now play over your music and leave it playing. They
  are still skipped during a call (#392).
- **Coming up's timeline is joined up again**: the line between items stopped short under any
  item taller than one line, such as a circuit. It now runs from each item to the next (#392).
- **See today's workout before you start it**: tap the next-up card on Home, anywhere above
  Start, to see every exercise in order, with its sets, targets and weights, so you know what to
  get out first. For a program week, it shows that week's changes (#280).
- **A damaged file can no longer stop the app opening**: a few malformed lines in your library or
  a session, or a library file too large to read, used to crash or freeze the app on every launch.
  It now sets the bad library aside and starts fresh, as it already did for other broken files.
  Import refuses anything over 512 KB, far larger than any real library.
- **The session screen shows what the clock is doing**: it turns orange while the clock runs your
  work (an interval, an EMOM minute, an AMRAP, a hold that stops itself) and blue while you rest.
  It stays black when you set the pace, as on a set or while paused. In the last three seconds of
  a rest, the countdown goes orange on black, with the ticks (#418).
- **One row of buttons at the bottom of every session screen**: Back on the left, the main action
  in the middle and Skip or Done on the right. While a timer runs, the big middle button is Pause,
  so a hurried tap can't end the step by mistake. Right after you log a set, the rest screen shows
  what you logged with an Undo button (#409).
- **A clearer top of the session screen**: one progress bar runs across the screen under the
  workout's name, and End sits at the top right. Each step starts with a line saying what it is and
  where you are ("Reps · set 2 of 4"), then the exercise's name. A rest says what's next at the top
  rather than in a card at the bottom (#409).
- **Effort is optional now**: rating a set from 6 to 10 is up to you, and each set starts unrated.
  Before, every set was logged at the last effort you picked, or at 8 if you never picked one.
  Tap the picked number again to clear it. When you edit a logged session, the field is called
  Effort there too, no longer RPE (#410).
- **The load leads on a set, and suggests your next one**: the weight is the big number at the top,
  with last time's set under it. Once every set last session reached the top of your rep range,
  a "Try" button offers the next load up: your own usual jump, or the smallest plate step. It
  stays hidden when a program sets the weight that week. Tapping it, or last time's set, changes
  this set's load; your exercise only remembers it once you log the set (#410).
- **See every set at a glance**: tap Sets on a set to see this session's sets, the ones you've
  logged, the one you're on and the ones still to come, and add a set or remove the last one there.
  Only this session changes; your workout keeps its own number of sets (#410).
- **Rest out an EMOM minute**: tap Done once your reps are in, and the screen turns blue and counts
  down to the next minute. The minute still ends on its own, and you can still fix the reps (#417).
- **Count AMRAP rounds with one big button**: "Round 3 done" is the main button now, with Undo for
  a tap too many, and the screen shows how many rounds you have and how many you did last time. In
  the last minute, you can add the reps you got into the unfinished round (#417).
- **A hold shows its range**: the bar outlines your target range, and the line under it says
  where the hold stops on its own, as in "Target 20–45 s · stops at 45" (#417).
- **Take 15 seconds off a rest**: −15s sits beside +30s under the rest's countdown (#417).
- **Swapping an exercise is easier to scan**: the search box is always there, exercises of the
  same type come first under their own heading, and each one shows its sets and targets. "Keep"
  with the exercise's name closes the list without swapping (#417).
- **Ending early shows how far you got**: End opens a sheet listing each exercise's progress, in
  sets, rounds or minutes as fits it. "Keep going" is the big button, so a stray tap doesn't end
  the session (#417).
- **Coming up shows the whole session as one line**: what you've done is ticked off with what you
  logged ("3 sets · 10, 9, 8"), the exercise you're on is marked Now with its target, and the rest
  is still to come. A circuit you're in shows its round, its rests, and which moves are done. The
  top says how many steps you've done of the total (#415).
- **Three tabs instead of four**: Today, Library and Progress. Library holds your exercises and
  your programs, and Progress holds your sessions and your stats, each a switch at the top. Links
  and shortcuts to the old History and Programs tabs still land in the right place (#411).
- **Today shows what's next, not everything**: under today's date and what's up next, "Off the
  plan" offers the two workouts you ran most recently and an empty session. Every workout, with
  search and New workout, is now the first section of Library, a tap away from "All workouts"
  (#412).
- **Today shows your program's week**: the program and the week you're in sit above a strip of
  that week's days, ticked up to where you are. The next session lists its exercises with their
  loads, and a rest day names the session that comes after it. Workouts no longer show an
  estimated time, which counted only the rest between sets (#412).
- **Library has tabs for workouts, programs and exercises**: one + at the top makes whatever the
  tab shows. Your current program reads "Active" with its week, and the workouts it uses say so.
  Exercises name their type before their target, and a Type button filters them (#413).
- **Your file, in one place**: tap exercises.yaml under Library's title to see what's in it and
  everything that moves it. Have an assistant write your training, open a file, paste YAML or add a
  starter pack; read the whole file as YAML, share it or your log; and back it up to a folder (#413).
- **Each exercise has its own page**: tap one in Library to see its target, drawing and notes, how
  it has gone over eight weeks with a chart you can read values off, your recent sessions, and the
  workouts and programs that use it. Edit opens the form, and YAML shows it as the file holds it.
  Progress charts in Stats now have a scale up the side too (#413).
- **Progress opens on an overview**: Stats is now Overview, the first of Progress's two tabs, with
  this week's sessions and time side by side. In the training calendar, a rest day is an outline
  and days still to come are blank. Getting stronger shows each change with ▲ or ▼ beside a small
  line of how it went. The day streak is gone, and exporting the whole log is Export log in
  Library's Your file (#414).
- **Sessions by the week**: Progress's Sessions groups your log by week, each with how many
  sessions and how long. A session that set a record carries a PR badge, and each row shows the
  exercise that set it, or its first. Search finds a session by any exercise in it, not only the
  workout's name (#414).
- **Settings is just settings**: appearance, units, and two switches for session sounds and the
  rest-day reminder. Exporting, importing and the backup folder live in Your file, one row away
  (#416).
- **A receipt when you finish**: the session-complete screen shows the time, sets and
  exercises, then each exercise against the last time you did it, with ▲ or ▼, "Same" or "First
  time" and a PR mark where you beat your best. A program day says which day it was and what comes
  next, and with a backup folder set it says where the log went. Edit log opens the session
  straight away (#416).
- **A program's page shows where you are**: what's next, with Start and its preview, then every
  week as a row of squares (behind you, next, still to come, rest, and a dot where the program
  changes that day). Tap a week to see its days, each with its own Start and preview (#437).
- **The program editor folds by week**: each week is one row you open, with its days inside and
  one day open at a time. A week's menu moves it up or down, duplicates it right after itself, or
  deletes it, and the weeks after it renumber to close the gap. A day's changes are labelled
  "Changes for this day", and Save sits at the top (#438).
- **A workout's preview says more**: for a program day it names the program, week and day, shows
  the day's note in full, and lists what the program changes that day. Under the name it counts
  the exercises and sets, as Today's card does. An exercise outside a circuit shows its rest between
  sets, and its note sits under it. A pencil at the top opens the workout to edit (#439).
- **The workout editor reads as a list**: each exercise is one row with its target and rest
  ("3 × 6–12 · rest 1:15"), and Save sits at the top. A rest's length is a time button that opens a
  minutes-and-seconds picker, and it changes this workout's rest only. A circuit shows its exercises
  in place: add one with "+ Add exercise to circuit", and set the rounds and both rests right there.
  Delete is greyed out while a program uses the workout, and says which one (#440).
- **The exercise editor uses steppers and the time picker**: sets, reps and rounds are steppers,
  and rests and other required times open the minutes-and-seconds picker. Save sits at the top. Reps
  read "8 to 12", and the same number twice saves as a fixed count, so a saved 8–8 becomes 8. In
  pounds, the weight says what your file keeps in kilograms. A new exercise starts at something
  worth training, such as 3 sets of 8 to 12 with a 1:30 rest, so it saves what it shows. An
  exercise's type is fixed once it's created, and says so; Delete is greyed out while a workout
  uses the exercise, saying which one (#441).
- **Editing a logged session is a table per exercise**: tap an underlined number to change it, and
  a hold opens the time picker. Remove a set with its ×, and Undo puts it back exactly; removing an
  exercise's last set removes the exercise, with Undo too. "+ Add a set" copies the set above it,
  with Effort left blank. A rest block shows as a read-only line, since the timer logged it (#442).
- **Import says what an update will clear**: the review counts new items, updated items and
  everything an import will clear, marked with a warning when there are any: fields the file leaves
  out, a workout's exercises and a program's weeks, notes and changes, each listed under its item.
  Each updated item opens on what changes, such as "Sets 3 → 4", and a field the file leaves out
  reads "cleared". A workout
  whose rests or rounds the file changes says which blocks. Items show their name over their id,
  and the button says how many it imports (#443).
- **An exercise's YAML is a file of its own**: it shows the exercise as a complete library, with
  line numbers and colour, so Copy and Share hand over something that imports on its own. It says
  the weights are the file's kilograms, and links to how the format works (#444).
- **Changing your text size no longer loses an unsaved edit**: changing the system font size or
  bold text while an editor was open threw away what you hadn't saved yet. Editors now keep it
  (#456).
- **A session edit that can't be saved says where**: it names the exercise and set to fix, such as
  "Back Squat, set 1: Fill in Reps", rather than the field alone (#456).
- **A program keeps your place when the day you last trained is gone**: if an import removes it,
  or you rename it, Home used to start the program over at week 1. It now carries on after the
  last day you trained that's still there (#456).
- **Your logged sets show their weight**: Sessions, an exercise's Recent sessions and the receipt
  when you finish used to list only the reps. They now show the load too, "48.5 lb · 12, 12, 10",
  or set by set where it changed. A session of EMOM, HIIT or AMRAP rounds says rounds, not sets
  (#482, #483).
- **Shorter labels**: workouts list their exercise types plainly, "reps, hold" or "EMOM", and
  Settings' switches are Sounds and Rest-day nudge. The training calendar's key says "45 min or
  more" in full (#484).
- **Large text no longer breaks words in half**: at the biggest text sizes, Library's tabs, the
  session's buttons and the finish screen's numbers used to split words across lines. The tabs now
  scroll sideways, and the session buttons and the finish screen's numbers stack instead. The
  sets list scrolls to its end, swap rows keep exercise names whole, Sessions' weekdays fit, and
  Back up now moves under the folder when they can't share a line (#469, #480).
- **Readable status bar icons**: on a session's orange steps, the clock and battery icons
  sometimes stayed white, at the start of a timed step or after you came back to the app. They are
  dark there now. Switching between light and dark, on your phone or in Settings, no longer leaves
  the strip above an open sheet in the old colours (#470, #481).
- **The timer says what comes next**: the bar under a running timer now runs full width, and the
  line under it says what the clock leads to. An interval says "Then rest 0:20", the next round or
  the next exercise, cardio says it ends by itself, and an EMOM says its clock is what's left of the
  minute; the reps you aim for are where the reps stepper starts. A paused timer says "Paused" above
  it and dims, so you can tell at a glance that it's stopped (#471).
- **A bigger countdown before you start**: the 3, 2, 1 now fills the screen under "Get ready",
  with the first exercise and its weight below it, so you know what to pick up. The workout's name
  and End sit at the top, as they do once the session runs, and End leaves before anything starts,
  with nothing logged (#472).
- **A rest says what's next in full**: under "Next", a rest now reads
  "Set 2 of 4 · 48.5 lb · 8–12 reps", with the weight the set will start on. In a circuit it gives
  the round, and what you just logged says "round 2" rather than "set 2". The logged line over the
  orange screen sits on a darker panel, as it does on a rest (#473).
- **The session's sheets match**: Sets, Swap, End early, the number pad and the add picker now open
  full width like Coming up, and every one has a handle at the top you can drag down to close it
  (#474).
- **A record says which**: when you finish, a record's badge reads "PR · heaviest yet" (or most
  reps, longest hold, most rounds) in the screen's own colours, no longer a blue "PR", and the "PR"
  beside your last set during a session matches it. What your program has next stands out in the line
  under it (#475).
- **Smaller touches to match the new design**: Settings' sections have plain headings instead of
  spaced capitals, and your file's name is in a code font there, as in Library. Today's settings
  button is a simple circle, a rest day's next session stands out, Library's Type filter and an
  exercise's YAML button have icons (the YAML one in the code font), Back up now is filled, and the
  programs guide link lines up with the list (#486).
- **New colours outside a session**: the app takes the redesign's palette in light and dark. The
  words on orange buttons read more clearly, text stands out a little more, and the training
  calendar's three shades are easier to tell apart. Settings' Appearance and Units choices are
  outlined rather than filled, and Back up now has an outline that stands out (#487, #486).
- **Calmer lists**: the start buttons at the end of a row are plain outlined circles, leaving the big
  Start as the one orange button on Today, and the names in lists are a size smaller, so section
  headings stand above them again (#490, #486).
- **The session bar counts your steps**: the bar at the top of a session now fills by the exercises,
  sets and rounds you've done, the same count Coming up shows, and it now appears in a workout of
  one exercise with several sets or minutes, such as an EMOM. The workout's name above it reads more
  clearly, and the main buttons say just "Log set" and "Skip rest" (#476).
- **Matching counters**: an EMOM's and an AMRAP's rep counters look like the weight one, with square
  buttons at the edges, and an exercise's notes are no longer in italics. While you rest out an EMOM
  minute the notes step aside, a rest no longer repeats its length under the countdown, and times in
  seconds have a space, "60 s rest". At the largest text sizes a session's buttons now stay on
  screen, the clock scrolling instead (#477).
- **Lighter circuit steps**: inside a circuit, a set skips the effort rating, a bodyweight move
  doesn't show a weight to set, and from the second round you see last round's reps, "Round 1: 16". A paused AMRAP's big button is Resume (#478).
- **Clearer session sheets**: Swap lists each exercise's sets and target without load or rest, so names
  stop wrapping. In Coming up the circuit you're in sits on the line, says "Then round 3: all 3
  again", and shows last round's reps on the move you're on; End says which round finishes the
  workout (#479).
- **Your program at the top of Library**: the program you're running now leads Programs, and its
  workouts lead Workouts, in the order you train them. Everything else stays in your file's order.
  Programs no longer has a search box, since the list is short (#488).
- **Settings and detail pages open full screen**: Settings, an exercise and a program now slide
  in as full pages with a Back button at the top left, rather than opening as sheets. Editors,
  previews and Import still open as sheets. Tapping an exercise under Getting stronger opens that
  exercise, with its progress chart and recent sessions, even if you've since deleted it from your
  library (#489).
- **An exercise's progress says what it measures**: the heading above the chart now names it, such
  as "Heaviest set · 8 weeks" or "Longest hold · 8 weeks". The change since the first session reads
  "▲ 2.5 kg" in the same colour as the text, as Getting stronger shows it, rather than in orange.
  The exercise's drawing now sits on a card (#491).
- **Shorter Settings**: each setting's note now says what it does in a line or two. The email and
  issue rows say what they're for, and the version and the privacy note share one line at the
  bottom. Settings also mentions that the workout screen keeps its own colors whatever you pick.
  Getting stronger drops its explanation line, keeping only the note about fixed holds being left
  out, and its heading says "8 weeks" rather than "Last 8 weeks", as an exercise's page does (#492).
- **No more spaced-out capitals**: the last small labels in capitals, such as "NEXT UP", "NEW
  HERE?" and "ADD EXERCISE", now read in sentence case like the rest of the app. A session's date
  in the delete confirm and in the session editor is written the way your language writes dates,
  rather than with the month in capitals (#493).

### Play release notes

Counted at 198 (en-US) and 217 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

A short note on the redesign rather than the list above, which is too long for Play. Two blocks, as
in 0.8.0 onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

Kettle has a whole new look: three tabs (Today, Library, Progress), a clearer workout screen, and your history and stats together in one place.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

O Kettle está com um visual totalmente novo: três abas (Hoje, Biblioteca, Progresso), uma tela de treino mais clara e seu histórico e estatísticas juntos num só lugar.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.16.0 — versionCode 22, 11 November 2026

### What changed

- **Finishing as a rest runs out no longer logs a set you didn't do**: tapping Finish in the
  instant a rest ended used to save the next set at its target as if you'd done it. Now the
  session ends with only what you logged (#319).
- **A smaller app with no JavaScript engine inside**: the last of the old React Native app is gone,
  so Kettle is fully native. Nothing changes in how it looks or works, and your library, history
  and settings carry over. It also no longer asks for storage access on older Android versions,
  which it never used (#357).
- **Android 8.0 or newer is now required**: Android 7 is no longer supported. A phone on Android 7
  can update as far as 0.15.0, and keeps your data as it is (#364).
- **A TAB used as indentation is now refused on import**: a hand-edited library with a TAB before a
  key or a list item's `-`, even after spaces, used to import with the TAB read as one more space,
  which can put the line under a different parent than its author meant. Now Import says the file
  isn't valid YAML, as the file format always said. Indent with spaces (#381).
- **A wrapped line has to be indented on import too**: in a hand-edited library, a quoted value or
  a `[ ]`/`{ }` list carried onto a next line that isn't indented past its key used to import
  anyway. Now Import says the file isn't valid YAML and names the line. Indent the carried-on line,
  closing bracket included, with spaces (#382).
- **Recent volume in pounds**: with pounds selected, the exercise editor's Recent chart showed a
  weighted exercise's volume in kilograms. It now uses your unit (#271).
- **Editor labels read naturally in Portuguese and Japanese**: the units beside a field (seconds,
  minutes, metres), and the way a field's name, its unit, "optional" and its set number are put
  together, now follow your language instead of English punctuation and word order. Import's list
  of changes writes values the way the rest of the app does, "90s" rather than "90 sec" (#272).

### Play release notes

Counted at 73 (en-US) and 75 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

Generic, as in 0.15.0: the engine's removal changes nothing a user sees, and the Android 8 floor
can't be told to the users it affects, since Play doesn't offer them this update. Two blocks, as in
0.8.0 onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

Updates and fixes.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Atualizações e correções.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.15.0 — versionCode 21, 9 November 2026

### What changed

- **Import says why it refused something right where you pressed**: a paste that won't import shows
  its reason under the paste box, a file's under the file button and a starter pack's under that
  pack, instead of below every starter pack where it was easy to miss. TalkBack reads it out too.
  And a merge that couldn't save, then saved on a second try, no longer leaves "couldn't save"
  standing over the confirmation (#289).
- **Every screen is set in Kettle's own typefaces again**: the screens rebuilt natively had been
  drawn in the phone's system font, and now use the same display and body faces as the rest
  of the app (#264).
- **The session timer keeps running with the screen locked**: rests count down, holds end and the
  cues sound with the phone in your pocket, and a notification shows where you are and brings you
  back to the session with a tap. Swiping Kettle away from Recents leaves the session running. If
  Android stops the app mid-workout, the next launch offers to resume the session where it was or to
  finish it, so the workout isn't lost (#308).

### Play release notes

Counted at 73 (en-US) and 75 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

Deliberately plain: "updates and fixes", with the closing line 0.14.0 used. Two blocks, as in 0.8.0
onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

Updates and fixes.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Atualizações e correções.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.14.0 — versionCode 20, 4 November 2026

### What changed

- **Settings is native**, and looks and works as it did: units, appearance, session sounds, the
  rest-day reminder, the backup folder and Export all carry over, and your choices are kept. The
  rest-day reminder is now a plain Android alarm, scheduled once; an install updating from 0.13 drops
  its old reminder so it can't arrive twice (#238).
- **Export from History and Library opens Android's own share sheet**, the one Settings uses, with
  its title in your language (#238).
- **Editing a past session is native**, and works as it did: correct a rep count, a load or an RPE,
  or remove a set, and History and Stats show it at once (#240).
- **Editing your library is native**: the exercise, workout and program editors and Import look and
  work as they did, and your library carries over untouched. Adopting last time's load in a session
  still makes it the next session's target (#245).
- **Every tab is labelled**, not only the one you're on, so Library and Programs no longer have to
  be guessed from their icons. At large text sizes a label shrinks just enough to stay on one line
  rather than breaking mid-word (#265).

### Play release notes

Counted at 279 (en-US) and 285 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

Names the one change a user can see, the tab labels, and folds the native rebuild into "behind the
scenes": everything rebuilt looks and works as it did, and the promise that matters is that the
library and history carry over. Two blocks, as in 0.8.0 onwards: the Play listing does not carry
ja-JP.

```
<en-US>
What's new

Every tab now shows its name, not just the one you're on.

Settings, Import and the library and session editors were rebuilt behind the scenes. They look and work as before, and your library and history carry over untouched.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Todas as abas agora mostram o nome, não só a que está aberta.

Configurações, Importar e os editores da biblioteca e das sessões foram refeitos por dentro. Eles funcionam como antes, e sua biblioteca e seu histórico continuam intactos.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.13.1 — versionCode 19, 29 October 2026

### What changed

- **The status bar is readable in light mode.** Its clock and icons were white on the light
  background; they now follow Kettle's scheme, Settings → Appearance included when it is set against
  the phone's, and stay light over a running session (#249).
- **History's background matches the rest of the app.** It showed the window's neutral gray instead
  of Kettle's background, most visibly in dark mode and behind the status bar (#247).

### Play release notes

Counted at 105 (en-US) and 100 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

Deliberately general: both changes are visual fixes, and naming them would read as more than they
are. Two blocks, as in 0.8.0 onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

Squashed a few bugs and polished some rough edges.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Corrigimos alguns bugs e aparamos algumas arestas.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.13.0 — versionCode 18, 28 October 2026

### What changed

- **Support Kettle is native**, on Google Play's own billing library. A tip paid by a slow method (a
  boleto, some cards) that completes after you've left the screen is now counted the next time you
  open it, where before Play could refund it after three days. If the Play Store can't be reached,
  or offers no tips, the screen says so and offers to try again instead of loading forever.
- **History, Stats, exercise progress and the program guide are native too**, and look and work as
  they did. Two small differences: tapping the History tab while you're on it scrolls back to the
  top again, the first tab to get that back since 0.12.0; and Stats shows nothing below its title
  until your log has been read, rather than flashing zeroes first.

### Play release notes

Counted at 323 (en-US) and 353 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

The tip jar leads because it is the change a user could act on; the native screens stay out, as
they look the same. Two blocks rather than three, as in 0.8.0 onwards: the Play listing does not
carry ja-JP.

```
<en-US>
What's new

Support Kettle now uses Google Play's own billing. A tip paid by a slower method is counted when it completes, and if the Play Store can't be reached the screen says so and offers to try again.

Tapping the History tab while you're on it scrolls back to the top again.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Apoie o Kettle agora usa o faturamento do próprio Google Play. Uma gorjeta paga por um método mais lento, como boleto, é contada quando é concluída, e se a Play Store não puder ser acessada, a tela avisa e oferece tentar de novo.

Tocar na aba Histórico quando você já está nela volta ao topo outra vez.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.12.0 — versionCode 17, 27 October 2026

### What changed

- **Editors, Settings, Import and the other pop-up screens open as a sheet** over the screen you
  were on, which stays visible behind it. Close one with ×, with back, or by dragging its handle
  down. A tap outside the sheet doesn't close it, so an edit can't be lost to a stray touch.
- **The tab bar and every move between screens are now native Android.** The screens themselves
  are unchanged. One thing is gone for now: tapping the tab you're already on no longer scrolls its
  list back to the top. It returns screen by screen as each one moves to native.

### Play release notes

Counted at 215 (en-US) and 222 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

Specific this time, unlike 0.10.0–0.11.2: the sheets are the first change from the native work that
a user can see, so the note names them. The tab bar's lost scroll-to-top stays out of the note and
in the list above.

Two blocks rather than three, as in 0.8.0 onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

Editors, Settings, Import and other pop-up screens now open as a sheet over the screen you were on. Close one with ×, with back, or by dragging its handle down.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Editores, Configurações, Importar e outras telas pop-up agora abrem como uma folha sobre a tela em que você estava. Feche com ×, com voltar ou arrastando a alça para baixo.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.11.2 — versionCode 16, 22 October 2026

### What changed

**Nothing you should notice.** This is 0.11.1 with one fix found in internal testing, before it
reached anyone else: Settings → Appearance → System stayed light on a phone set to dark mode. It
follows the phone again, as it always has.

### Play release notes

Counted at 112 (en-US) and 122 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

The same copy as 0.11.1, which never reached production: anyone updating goes straight from 0.11.0
to this, so these are the notes they read.

Two blocks rather than three, as in 0.8.0 onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

Updates and fixes to improve your favourite exercise app.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Atualizações e correções para melhorar o seu app de exercícios favorito.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.11.1 — versionCode 15, 22 October 2026

### What changed

**Nothing you should notice.** Kettle now starts from a native Android app that hosts the screens
you already know, the first step of moving the app to native code. Your library, your history and
every screen are unchanged; if anything looks or behaves differently, that's a bug worth reporting.

### Play release notes

Counted at 112 (en-US) and 122 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

Reused verbatim from 0.10.0: nothing changed that a user should see, and the note's closing line
asks for exactly the reports this release is watching for.

Two blocks rather than three, as in 0.8.0 onwards: the Play listing does not carry ja-JP.

```
<en-US>
What's new

Updates and fixes to improve your favourite exercise app.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Atualizações e correções para melhorar o seu app de exercícios favorito.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.11.0 — versionCode 14, 19 October 2026

### What changed

**Search forgives typos and accents.** Every search box (Workouts, Programs, Library, History and
the exercise list mid-workout) now finds "Agachamento" when you type "agach", "Bulgarian Split
Squat" when you type "bulgarain", and "DB Floor Press" when you type "press db". The best matches
come first; History stays newest first. In Japanese, hiragana finds katakana and the other way round.

---

## 0.10.0 — versionCode 13, 19 October 2026

### What changed

**Backups to a folder now have your data in them.** On Android, the files Kettle wrote into your
backup folder could turn up empty: the file was there, with nothing inside. Both files now hold the
whole library and the whole log after every backup. A folder you already chose keeps working — tap
Back up now in Settings once to refresh it.

**One pair of backup files on Google Drive, not a new pair every time.** Backing up into a Google
Drive folder added `kettle-library (1).yaml`, `(2)`, `(3)` and so on, instead of updating the files
already there. From the first backup after this update, Kettle keeps writing into that same pair. The
numbered copies from before are left alone for you to delete.

**Swap an exercise for anything in your library.** Mid-workout, Swap used to offer only exercises
of the same type, so a bench press could become a dumbbell press but not a run. It now lists your
whole library, with the closest matches first. Swapping between sets and holds keeps the sets you
had left; swapping into a HIIT, EMOM, AMRAP or cardio exercise runs that exercise as you wrote it.

**A set logged at 0 no longer counts as a set.** Logging 0 reps or a 0-second hold is how you skip
something mid-workout, so it no longer shows up in History, Stats or "last time", and a session
where you skipped everything doesn't count as a workout or move your program on. Older sessions are
shown the same way, and the files themselves are left as they were. Typing 0 into a set while
editing a session removes that set when you save.

**Searching while you swap or add an exercise works on newer Android phones.** Typing a few letters
made the list vanish: it had slipped behind the keyboard. It now stays above the keyboard while you
type.

### Play release notes

Counted at 112 (en-US) and 122 (pt-BR), against a limit of 500. Re-count programmatically
if you edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a
truncated one.

Deliberately vague this time: two fixes, one new Swap behaviour and one layout fix don't add up to a
headline, so the note says there is an update and leaves the detail to the list above.

Two blocks rather than three, as in 0.8.0 and 0.9.0: the Play listing does not carry ja-JP.

```
<en-US>
What's new

Updates and fixes to improve your favourite exercise app.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Atualizações e correções para melhorar o seu app de exercícios favorito.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.9.0 — versionCode 12, 15 September 2026

### What changed

**See what's left of your workout without leaving it.** Tap the workout's name at the top of the
session screen and a sheet shows everything still to come, in order: what you're on now, with its
timer, then the sets, rests and circuits after it, down to the end. In a circuit, the round you're in
is spelled out exercise by exercise and the rounds after it are summed up, so a long circuit doesn't
bury the finisher. The sheet closes itself when the next step starts, and on Android the back button
closes it without leaving your session.

**Swiping away a workout asks first.** Swiping the session screen down on iPhone, or pressing back on
Android, used to close it with the workout left unfinished: your sets were saved, but it showed in
History as zero minutes and was left out of your progress. Now it asks, the same way Finish does —
finish and save, or keep going.

**The swap list no longer comes back by itself.** If a hold ended while you had the list of
substitutes open, the list disappeared over the rest and then reopened on your next set, over a hold
that was already counting. It now closes for good when its set ends. While it's open, a screen reader
stays inside it rather than wandering into the set behind, and the same goes for the list you add
exercises from.

**Your numbers shows what's moving, and when you trained.** The weekly bar chart is now a calendar of
the last four weeks: a square per day, shaded by how long you trained, with each week's session count
beside it, so rest days and gaps read as easily as busy weeks. Getting stronger lists only the
exercises that changed, biggest improvement first, and marks the ones at their best ever; the ones
that held steady fold into a single row you can open. Holds that stop at a set time are left out,
since they can't go up — for anyone who stretches, that was most of the list. The all-time totals are
gone from this screen; History's header still has them.

**Tap an exercise in Your numbers to see how it got there.** Every row in Getting stronger now opens
that exercise on its own: where it is today and how far it has come, a chart of every session in the
last eight weeks with your new bests marked, and the sessions themselves, newest first.

**The starter packs are easier to find.** They have been in Import since 0.8.0, which is a fine place
for them once you know it exists and no place at all before that. So until you have logged your first
session, the home screen offers them directly — one tap to the three ready-made libraries, without
going looking for a screen named after a file operation. Cleared your library out entirely? The "no
workouts yet" card makes the same offer, so there is a way back that isn't building one from scratch.

**Your first count-in tells you to put the phone down.** Kettle's timers and cues are built to be run
without watching the screen, which is not something you would try unless someone said so. So on the
3-2-1 before your first session — and only that one — a single line says you will hear each countdown
and each exercise change. Once you have a session logged it never appears again, and it stays away
entirely if you have turned session sounds off, since it would be promising a sound that no longer
plays.

**Writing a program by hand ends where it should.** The guide's last step used to tell you where the
Import screen lives and leave you to walk there. It now opens it for you, and closing it puts you back
on Programs, where what you just imported is waiting.

**"Writing a program by hand" now speaks Portuguese and Japanese.** The whole guide — every section,
not just its buttons — follows the app's language like the rest of Kettle. The YAML samples in it
stay exactly as they are, because they are the file you are about to write, and a translated
`rest_day` would be refused on import.

**Import leads with the packs until you have trained.** Until your first logged session, the three
starter packs sit at the top of the Import screen, above choosing a file and pasting text — they are
the only thing there you can take without writing anything. Once you have a session behind you the
file path leads again, which is what you came for.

**The first-run card says what your library actually is.** Its last step used to point at the Programs
tab, which the tab bar was already doing. It now says the thing that is easy to miss: your library is
an ordinary file, yours to edit in the app, open in any text editor, or have an AI draft for you.
Programs hasn't moved — it is still a tab, and still explains itself when you get there.

**Handing your library's format to an assistant is one tap now.** Import has a *Send the format to an
assistant* row that opens your phone's own share sheet, so the schema and your existing ids go
straight into whichever app you use — no copying, switching and pasting. *Copy it instead* is still
there for when you want the clipboard. Kettle still never talks to an AI itself and never has: it
hands you the text, your phone decides where it goes, and nothing leaves your device unless you send
it.

**Pasting the YAML back takes one tap too.** The paste box has a *Paste from clipboard* button, so
the file an assistant just wrote for you goes in without a long-press. It still shows you the text
and the summary of what would change before anything touches your library.

**"Starter packs" reads as a heading again.** It was the same size and weight as the pack names under
it, so the section title looked like a fourth pack.

**In Portuguese, nothing is "0 sessão" any more.** A count of zero read in the singular — "0 sessão",
"0 série" — because of how the language's plural rule is defined, where Brazilian Portuguese says
"0 sessões". Every count in the app now reads that way.

### Play release notes

Counted at 309 (en-US) and 305 (pt-BR), against a limit of 500. Re-count programmatically if you
edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a truncated
one.

Two blocks rather than three, for the same reason as 0.8.0: the Play listing does not carry ja-JP, so
a `<ja-JP>` block would be a rejected upload rather than an ignored tag.

```
<en-US>
What's new

A redesigned stats screen with a four-week training calendar, a way to see what's left of your workout without leaving it, and a few quality-of-life improvements across the app.

Plus a round of fixes for things that weren't behaving the way they should.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Uma tela de números redesenhada, com um calendário das últimas quatro semanas, um jeito de ver o que falta do treino sem sair dele e algumas melhorias de uso pelo app.

Além de uma rodada de correções para coisas que não estavam funcionando como deveriam.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.8.0 — versionCode 11, 25 August 2026

### What changed

**Three starter packs you can add whenever you like.** Import — from the Library tab, or Settings →
*Import a library* — now lists three ready-made libraries that come with the app:

- **Steady & Strong** — chair and wall for support, nothing on the floor. Sit-to-stands, wall
  push-ups, heel raises, a seated march, standing balance, a band row, a hip hinge and a walk.
- **Barbell Gym** — squat, bench, deadlift, overhead press, barbell row and pull-ups, across two
  alternating days.
- **Kettlebell Basics** — swings, goblet squats, cleans and presses, single-leg deadlifts, rows,
  halos and a rack carry, all with a single bell.

Each one is a four-week program with its own workouts and exercises, and every movement in them has
a line drawing, the same as the starter library's.

Tapping a pack shows you exactly what it would add before anything is written, just like importing a
file — and nothing you already have is replaced. Every exercise, workout and program in a pack
carries its own name prefix, so your own squat stays your own squat, even if you added all three.

A pack arrives in whatever language the app is in and then stays put: one you added in Portuguese
does not turn into English when you switch the app to English, because from the moment it lands it is
your data, not ours.

This is also how new starter content reaches a phone that already has Kettle on it. The library
Kettle writes on a first launch is written *once*, so it could never grow for anyone who was already
using the app; packs come with an app update instead, and it is up to you whether to take them.

**Kettle speaks Japanese.** Set your phone to Japanese and the whole app follows — every screen, the
runner's spoken announcements, the notifications, and the starter library Kettle sets up on first
launch, exercise names and coaching notes included. Dates, numbers and the first day of your week were
already following your device and still do.

Nothing you have written is touched. Your own exercise, workout and program names, your notes and your
day labels are your data, and they read exactly as you typed them whatever language the app is in.

**The starter exercises come with a drawing.** Open any exercise from the library Kettle sets up on
first launch — the push-ups, the dumbbell lifts, the burpees, the carries — and there is now a line
drawing of the movement above the notes. It's drawn in whatever theme you're using, it stays with the
exercise if you rename it, and screen readers get a description of the movement in your own language.

Exercises you write yourself don't get one, and neither does Rest. Nothing is downloaded, nothing is
stored, and none of it touches the file you export.

**You can turn the session sounds off.** Settings has a new *Session sounds* switch that silences the
countdown tick, the ding when the exercise changes and the chime at a halfway mark. It's on unless you
say otherwise. Kettle plays those cues even when your phone is on silent — a timing cue you can't hear
isn't a timing cue — so this is the only way to quiet them without turning down whatever you're
training to. Vibration is separate and stays on your phone's own settings.

### Fixed

- **A workout with an impossible number of sets no longer makes that workout unstartable.** A library
  that asked for tens of thousands of sets — a stray digit in a hand-edited file, usually — was
  accepted on import and then failed to open every time you tried to start it, and the file stuck
  around, so it kept failing until you found and fixed the line yourself. Sets and rounds are now
  capped at 500, and an EMOM block at 500 intervals — long ones stay long, but a block can't ask for
  more intervals than a session can hold. A file over the line is refused on import, where the message
  tells you which field it was.
- **A program week's overrides are checked against the same rules.** One that asks for something the
  format doesn't allow is ignored for that week — the exercise runs as your library has it, rather
  than breaking the workout — and the program screen now marks it as not applied instead of listing
  it as though it were. A misspelled setting name is called out the same way, rather than sitting in
  the list looking like it does something.
- **The override editor tells you when a number won't do.** Setting a program week to 0 sets, a rep
  range that runs backwards, or a negative rest on a circuit used to save quietly and then do nothing
  on the week it claimed to change; each now says so and keeps the panel open.
- **A half a set no longer costs you your library.** Typing `2.5` into Sets — or a fraction into
  reps or rounds — used to save, and then Kettle couldn't read the file on the next launch and
  started you over with the built-in library. The editors now say a whole number is needed, which is
  what the format has always required. A rep range that runs backwards is caught the same way.
- **A workout too long to run in full now says so before you start it**, and asks whether you want
  to run it anyway. It would previously stop partway through and be written to your log as a finished
  session, with nothing anywhere saying it had been cut short.
- **A library Kettle can't read is never thrown away any more.** It used to be replaced by the
  starter library on the next launch, with no copy kept — so one unreadable line cost you everything.
  Now the file is repaired where it can be, and where it can't, it's set aside as
  `exercises.invalid-<date>.yaml` next to your library so you can open it, fix it and import it back.
- **A circuit can't be edited into a shape Kettle refuses to load.** A negative rest, or removing the
  second-to-last exercise from a circuit, both used to save and then make the whole library
  unreadable on the next launch.
- **A circuit's rounds stop at 500, where the format stops.** The workout editor's stepper had no
  ceiling, so it could write a workout Kettle then couldn't read on the next launch — and starting a
  very long circuit could take the app down before the first screen of it appeared. Long workouts run
  as they always did.
- **An exercise recorded at a weight of 0 can be saved again.** The editors insisted on at least 1, so
  an exercise written as bodyweight-with-no-load was stuck on a field you hadn't touched.
- **EMOM minutes start at the rep count you prescribed.** They started at zero, so hitting the target
  meant tapping up to it every minute — and a minute you left alone recorded nothing at all.
- **The chime for reaching a hold's target or an interval's halfway mark now sounds again if you go
  back and redo that step**, instead of staying silent the second time through.
- **Buttons and text fields grow to fit their label.** "Adicionar bloco" was clipped in the workout
  editor in Portuguese; the same fixed heights would have cut off any long translation, and any label
  at a large accessibility text size.
- **The share sheet's title is in your language.** Exporting a library, a session or the whole log
  opened a chooser headed in English whatever the rest of the app was set to.

### Play release notes

Counted at 204 (en-US) and 200 (pt-BR), against a limit of 500. Re-count programmatically if you
edit them rather than trusting these numbers — over-limit copy is a rejected upload, not a truncated
one.

Deliberately vague: the release is a large one, and the notes describe it as small on purpose rather
than because anything was overlooked. Deliberately two blocks rather than three, too — this is the
release where the app starts speaking Japanese, but the Play listing does not carry ja-JP, so a
`<ja-JP>` block here would be a rejected upload rather than an ignored tag. The copy for it is
written and waiting in [`store/README.md`](store/README.md) for whenever the language is added in
the Console.

```
<en-US>
What's new

A few interface updates and quality-of-life improvements across the app.

Plus a round of fixes for things that weren't behaving the way they should.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Algumas atualizações de interface e melhorias de uso pelo app.

Além de uma rodada de correções para coisas que não estavam funcionando como deveriam.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.7.0 — versionCode 10, 18 August 2026

### What changed

**Four tabs instead of five, and the app opens where you start a workout.**

- **Today and Build are one tab, called Workouts.** It opens with the same "next up" card as before —
  what your program has queued, or a rest day — and your whole workout list is right underneath it,
  searchable as it always was. Starting from the card still carries the program week, so that week's
  overrides apply; starting from the list still runs the workout as written.
- **The numbers have a screen of their own now, called Your numbers**, reached from `Stats` in
  History's header. Your streak, this week and all time live there, with a chart of sessions per week
  over the last eight — instead of six tiles filling the top of History and pushing the log itself
  below the fold. History is back to being a log, with a one-line summary above it.
- **The "Recent" list came off the home screen.** It was History's first five rows without the detail,
  the editing or the export, and History is one tap away.
- The settings gear is where it always was, top-right of the first tab.
- **Every list is rows now, not a stack of cards.** Workouts, exercises, programs, your history and
  the Settings rows are all hairline-separated lines with no box around them — so more fits on a
  screen, and names line up with everything else on the page instead of being indented inside a frame.
- **A program's own screen is rows too**, so a four-week plan reads as a list of days rather than as
  twelve stacked panels each with its own full-width orange button. Every day still starts from the
  same place — it's the round start button the workout list uses.
- **The "next up" panel lost its box too.** It's still the first thing on the Workouts tab and still
  the only orange button, but it now starts at the same edge as everything below it.
- **"Start an empty session" moved under the Start button**, where it reads as the alternative to it.
  It was at the top of the screen next to the title, which ran out of room at larger text sizes.
- **Sorting is gone from Workouts, Library and Programs; your lists read in the order your file is
  written.** That was already the default, so unless you'd changed it nothing moves. It buys every one
  of those screens a row back, and the file is the one place the order is genuinely yours.
- **The count moved into the search box** — "Search 26 workouts" — instead of sitting on a line of its
  own under the title.
- **Library's type shortcuts now cover every type**, with EMOM, AMRAP and Cardio joining HIIT, Reps
  and Hold. The row scrolls sideways, so it stays one row however long your text is set.
- **Orange now means one thing on the Workouts screen: start the workout that's queued.** The start
  button on each row of the list, and "Start an empty session" at the top, were competing with it for
  attention; they're still exactly where they were and still do exactly the same thing, just quietly.
  The card itself is a little shorter, so more of your list fits above the fold.
- **Your numbers can tell you whether you're getting stronger, not just how much you've done.** Under
  the chart there's now a line per exercise you've trained more than once in the last eight weeks:
  what you're lifting (or holding) now, the shape of how you got there, and what it changed by. That's
  a fact you previously had to open nine sessions and do arithmetic to work out. Strength work and
  holds only — HIIT and EMOM numbers are set by the workout rather than by you, so a bigger one there
  means you edited the workout, and cardio needs route-by-route comparison Kettle doesn't do yet.
  Those are left out rather than half-answered.

### Fixed

- **The session runner's progress bars now work at any length.** A circuit with a lot of exercises —
  a mobility routine with 27 of them, say — used to draw more dashes than there was room for, so every
  one of them collapsed to a sliver and you couldn't tell which was the current one. Both bars are now
  continuous, so they read the same at three exercises or fifty.
- **A single-block workout no longer looks finished before you start.** With only one block, the
  progress bar was permanently full; it now stays out of the way, since there's no progress to show.
- **One way to advance, instead of two.** The timed and interval screens had both a forward arrow and
  a labelled button doing exactly the same thing, inches apart. The arrow is gone; the button stays.
- The get-ready countdown leads with the **workout's name** rather than a huge number — the name is
  what you're actually checking in those three seconds.
- Long exercise notes are capped at two lines in the runner, so a paragraph can't push the timer down
  the screen. The full note is still on the exercise.
- **A program with named weekdays now runs in the order you wrote it.** Days sharing a week number
  were being put in alphabetical order, so a program labelled `Monday` through `Sunday` was run
  starting from Friday — while the program's own screen listed it correctly, Monday first. Day labels
  are now display text only: name them anything, and Kettle follows the order they appear in your
  file. Numbered days past `Day 9` were affected the same way (`Day 10` came before `Day 2`).

### Play release notes

Counted at 463 (en-US) and 487 (pt-BR), against a limit of 500. Re-count programmatically if you edit
them rather than trusting these numbers — over-limit copy is a rejected upload, not a truncated one,
and pt-BR is the tight one here with 13 characters spare.

```
<en-US>
What's new

Today and Build are now one tab, Workouts. It opens with the same next-up card, with your whole workout list underneath.

The numbers moved to their own screen, Your numbers, reached from Stats in History — now with a line per exercise showing whether you're getting stronger.

Every list is rows instead of cards, so more fits on screen.

Fixed: a program with named weekdays runs in the order you wrote it.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Hoje e Montar agora são uma aba só, Treinos. Ela abre com o mesmo cartão do próximo treino, com toda a sua lista logo abaixo.

Os números ganharam uma tela própria, Seus números, a partir de Números no Histórico — agora com uma linha por exercício mostrando se você está ficando mais forte.

Todas as listas são linhas em vez de cartões, então cabe mais na tela.

Corrigido: um programa com dias nomeados roda na ordem que você escreveu.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.6.0 — versionCode 9, 7 August 2026

### What changed

**Programs can have rest days.**

- A week in a program can now be a scheduled day off: it runs nothing, logs nothing, and never
  appears in your history — but it holds its place in the plan. On the day, Today says "Rest day"
  instead of queuing your next session.
- The rest day steps aside by itself a day later, so a week written out in full runs the way it
  reads. If you want to train anyway, the card has a button that jumps straight to the next real
  session, and "Start an empty session" is where it always was.
- Writing one by hand: `rest_day: true` on a week, with no `workout`. It can carry a `day` label and
  a note ("walk, stretch, nothing heavy") like any other week. The published format reference and
  the in-app guide both cover it.
- In the app, every week in the program editor has a "Rest day" switch. Turning it on drops that
  week's workout and any overrides, since a rest day has neither.
- **The starter programs and all four downloadable examples now write their weeks out in full**,
  rest days included — Foundations and Dumbbell Strength train on days 1, 3 and 5 and rest on the
  other four.
- **Only a fresh install gets the rewritten starter programs**, though. Kettle writes the starter
  library once, the first time it runs, and never touches it again — so if you already have Kettle,
  your copy of Foundations and Dumbbell Strength keeps the weeks it has and behaves exactly as
  before. Add rest days to them in the program editor, or re-import an example file to pick up its
  new ones. Your logged history is untouched either way.
- One thing this deliberately doesn't change: the day-streak counter still counts consecutive days
  you trained, so a rest day still resets it.

**Fixed.**

- Coming back to Kettle after a timer ran out while your phone was away could skip the step that was
  waiting for you and log it as done — a set you never performed, recorded at 0 reps. On the last
  step of a workout it counted that step twice instead, so a three-round HIIT could finish saying
  four. Both are gone; returning to a finished timer now lands you on the next step, once.
- A cardio step with a set duration logged however long your phone had been away rather than how long
  you actually went for — a 60-second row could land in your history as ten minutes. It now logs the
  duration it was set for, or the honest elapsed time if you ended it early. Cardio with no set
  duration is unchanged: it counts up until you stop it, and that whole time is the measurement.
  Rest is unchanged too, and deliberately — the time you spent resting really was that long.

### Play release notes

Counted at 477 (en-US) and 486 (pt-BR), against a limit of 500. Re-count programmatically if you edit
them rather than trusting these numbers — over-limit copy is a rejected upload, not a truncated one,
and pt-BR is the tight one here with 14 characters spare.

```
<en-US>
What's new

A week in a program can now be a rest day: it runs nothing and logs nothing, but it keeps its place in the plan. Today says "Rest day" instead of queuing your next session, and steps aside on its own the day after. Every week in the program editor has a switch for it.

Fixed: coming back to a timer that ran out while your phone was away no longer logs a set you never did, and cardio logs how long you actually went for.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Uma semana de um programa agora pode ser um dia de descanso: não executa nada e não registra nada, mas mantém seu lugar no plano. A tela Hoje mostra "Dia de descanso" em vez da próxima sessão e sai do caminho sozinha no dia seguinte. Cada semana no editor de programas tem um botão para isso.

Corrigido: voltar a um timer que acabou com o celular guardado não registra mais uma série que você não fez, e o cardio registra o tempo real.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.5.0 — versionCode 8, 5 August 2026

### What changed

**Backups into a folder you choose.**

- Pick a folder once — anywhere on your device, including whatever folder your sync app already
  watches — and Kettle writes `kettle-library.yaml` and `kettle-history.yaml` into it at the end of
  every session. There's a "Back up now" button in Settings for when you don't want to wait.
- It overwrites those two files and touches nothing else in the folder. Nothing is uploaded and no
  account is involved: this is Kettle writing to your own storage, so the app still collects and
  shares no data.
- If a backup can't be written — the folder was moved, or the permission was withdrawn — the session
  itself is unaffected and the completion screen says so afterwards. It will never interrupt a
  workout.
- Being straight about what this restores: the library file can be imported back into a fresh
  install. The session log can't, because nothing in Kettle reads one back in yet — it's exported to
  keep and to read. Settings says so rather than implying otherwise.
- Android only for now. iOS hands out folder access that expires when the app closes, so a folder
  chosen there would stop being written to without saying anything.

**A way to reach the developer.**

- Two rows in Settings: an email address, and the GitHub issue tracker. The email opens with a
  subject already carrying the app version, since that's the first thing any report needs and the
  last thing anyone remembers. Subject only — no body, no device details, no logs.
- If there's no mail app to open, the address goes on the clipboard instead and Kettle says so.
- Kettle sends nothing itself: it hands off to the mail app or browser you already have, and you see
  the whole message before it goes. The app still collects and shares no data.

**Fixed.**

- A long workout's chips no longer bury "Start session" on Today. The card shows eight and
  summarises the rest as a "+N more" chip; the full list is one tap away in the runner.

### Play release notes

Counted at 463 (en-US) and 472 (pt-BR), against a limit of 500. Re-count programmatically if you edit
them rather than trusting these numbers — over-limit copy is a rejected upload, not a truncated one.

```
<en-US>
What's new

Pick a folder and Kettle backs up your library and your log into it after every session — including a folder your sync app already watches. Nothing is uploaded and no account is involved. There's a "Back up now" button for when you don't want to wait.

Something wrong? Settings now has a way to reach me directly, by email or on GitHub.

A long workout no longer pushes "Start session" off the Today screen.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

Escolha uma pasta e o Kettle salva sua biblioteca e seu histórico nela ao fim de cada sessão — inclusive uma pasta que seu app de sincronização já acompanha. Nada é enviado e não precisa de conta. Há um botão "Fazer backup agora" para quando não quiser esperar.

Algo errado? Agora dá para falar comigo direto nos Ajustes, por e-mail ou no GitHub.

Um treino longo não empurra mais "Iniciar sessão" para fora da tela Hoje.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.4.0 — versionCode 7, 4 August 2026

### What changed

**The runner remembers what you lifted.**

- The set row shows what you did on that same set number last time, and one tap adopts it as the new
  target — written back to the library, so next week starts there.
- A personal record is marked on the row as it happens, not only at the end.
- The completion summary names the record, with an estimated 1RM for loaded sets (Epley).
- An optional rest-day reminder, off until turned on, local notification only.

**The runner bends mid-session.**

- Add a set when you have another one in you, drop one when you don't.
- Swap an exercise when the rack is taken, for the rest of that exercise only.
- Start an empty session with nothing planned and add exercises as you go.
- The exercise picker grew a search field, since adding offers the whole library rather than the
  handful a swap filters to.

**A hold ends itself.**

- A `timed_hold` now ends on its own at the top of its range, with a 3-2-1 of ticks into the end, so a
  dead hang or an L-sit no longer logs the seconds you spent reaching for the phone.
- `hold_sec_min` became optional: a hold can have no target at all.

**A circuit says where you are in it.**

- The runner's header carries a second line inside a circuit: which round you're on, and which
  exercise of the round-robin. It stays put through the rests between exercises and between rounds,
  so the answer doesn't disappear at the moment you have time to look for it.

**The log can be corrected.**

- Edit a logged set from History: reps, load and RPE; hold seconds; HIIT and AMRAP rounds; cardio
  duration and distance. An `emom` minute list is shown read-only.
- Remove a set, or an exercise when its last set goes.
- A session still being written to by the runner refuses to be edited — see the decision log.

**Listing and site.**

- The pitch leads with the mixed-session runner rather than with the file format.
- Screenshots re-captured against a populated library, the runner leading.
- The log is no longer described as append-only anywhere, because it no longer is.
- Supersets are documented on both the site and the YAML reference, including the two things authors
  get wrong: `rounds` carries the set count, and zeroing an exercise's own `rest_sec` doesn't pair
  anything.

**Fixed.**

- Deleting a program returns to Programs, instead of the empty "Program not found" screen it used to
  leave behind.
- `rest_sec: 0` no longer produces a flash of rest screen, a chime and a notification between every
  back-to-back set — which is what made supersets feel broken.
- Circuit visits are numbered by round.
- A long workout name no longer pushes "Finish" off the session header.
- Reordering blocks: a block lands where you dropped it rather than a position further on, the drag
  handle wins over the scroll it sits in, and a drag Android interrupts still commits.
- A long import preview no longer buries the Merge button below hundreds of rows.
- Settings' data section leads with Import rather than with the exports.

### Play release notes

Counted at 468 (en-US) and 483 (pt-BR), against a limit of 500. Re-count programmatically if you edit
them rather than trusting these numbers — the first draft of the en-US block came in at 507, which is
a rejected upload rather than a truncated one, and the count written beside it was wrong too.

```
<en-US>
What's new

The set row now shows what you lifted last time on that same set — one tap makes it your target. Beat your best and Kettle says so as it happens, then names the record and estimates your 1RM at the end.

The session bends: add a set, drop one, swap an exercise when the rack is taken, or start with nothing planned.

Mis-logged a set? Fix it. Tap Edit on any past session instead of throwing the whole thing away.

Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades

A linha da série mostra o que você levantou da última vez na mesma série — um toque vira seu alvo. Superou seu recorde e o Kettle avisa na hora; ao terminar, nomeia o recorde e estima seu 1RM.

A sessão se adapta: acrescente uma série, tire uma, troque um exercício se o aparelho estiver ocupado, ou comece sem plano nenhum.

Registrou errado? Agora dá para corrigir. Toque em Editar em qualquer sessão passada em vez de apagar tudo.

Relate travamentos ou perda de dados.
</pt-BR>
```

---

## 0.3.0 — versionCode 6, 2 August 2026

### What changed

- Search on every list, with an honest empty state when nothing matched.
- The three library lists can be ordered.
- Export the whole log, not one session at a time.
- Stopped re-rendering every card on every keystroke — the four list screens became `FlatList`s with
  memoised rows.
- The step-exit arrow points forward rather than up.

### Play release notes

**Reconstructed from `git log`, not the published text.** The notes that actually went to Play for
this version were written in the Play Console and never mirrored back here, so treat this as a record
of what changed rather than as a copy of what testers read. Not re-counted, since it was never
uploaded in this form.

```
<en-US>
Search in Workouts, Library, Programs and History — and a clear answer when nothing matches, instead of a blank screen.

Your workout, program and exercise lists can be put in the order you want.

Export your whole history in one go rather than one session at a time.

Long lists are faster to type into.
</en-US>
```

---

## 0.2.1 — versionCode 5

### What changed

- The step exit became the primary action on holds and count-up intervals.
- Runner button labels centre instead of left-aligning when they wrap.

### Play release notes

**Reconstructed from `git log`, not the published text** — same caveat as 0.3.0 above.

```
<en-US>
The button that ends a hold or a count-up interval is now the obvious one to press.

Fixed button labels sitting off-centre when they wrapped onto two lines.
</en-US>
```

---

## 0.2.0 — versionCode 4

### Play release notes

The published text, as uploaded. 490 (en-US) and 464 (pt-BR).

```
<en-US>
What's new in 0.2.0

New here? Today opens with three short steps telling you where to start, and clears away once you finish your first session.

Importing a library now says what it changed — how many items were added or updated, and which ones — instead of just closing.

Today no longer goes blank if you delete every workout: it says so, and offers to build one.

Please test starting a session, importing a library and exporting your history. Report anything that hangs or loses data.
</en-US>
<pt-BR>
Novidades da 0.2.0

Primeira vez? A tela Hoje abre com três passos curtos dizendo por onde começar, e some depois do seu primeiro treino.

Importar uma biblioteca agora mostra o que mudou — quantos itens entraram ou foram atualizados, e quais — em vez de só fechar.

A tela Hoje não fica mais em branco se você apagar todos os treinos: ela avisa e oferece criar um.

Teste iniciar um treino, importar e exportar seu histórico. Relate travamentos ou perda de dados.
</pt-BR>
```

While the app is in closed testing the last line is deliberately spent on direction rather than on
positioning — a tester who is told what to exercise reports something, and "real feedback" is what
the track is assessed on.

---

## 0.1.0 — versionCode 3

First public build. Kept as the shape to copy for a first release.

```
<en-US>
First public build of Kettle.

Plan workouts in a plain YAML file you own, then run them with live timers for all seven exercise types: reps, HIIT, EMOM, AMRAP, timed holds, cardio and rest. Multi-week programs with per-week progressions. Everything is stored on your device and never leaves it: no account, no server, no analytics, no ads.

English and Portuguese. Please report anything that breaks.
</en-US>
```
