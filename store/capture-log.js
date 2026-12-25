/**
 * Writes the data folder the store captures run on: the seed library and a generated session log, in
 * the shape `.dev` keeps under files/exercise-tracker (#688). `scripts/layout-shots.sh --data` loads it
 * onto the emulator for the capture and puts the app's own data back after.
 *
 * The log is the seed's Dumbbell Strength program, two and a half weeks in, with Mixed Conditioning on
 * the weekends: loads climb a step once the top of the range is reached, so Progress has something to
 * show, and the last session is two days back, Week 3 Day 3, so Today opens on a training day with
 * week 3's fourth set. Nothing in it is anyone's training. Seeded by a fixed number, so a recapture
 * gets the same reps; dated back from --today, so the shots never show a stale week.
 *
 * Dates are local, this machine's calendar and clock, which the emulator shares: the app counts a
 * program's rest days in calendar days where it runs, so a log laid out in UTC landed the last session
 * on the wrong day east of UTC, or in an American evening, and Today opened on a rest day instead.
 * Run it in the capture's time zone (TZ=… node … to choose one).
 *
 *   node store/capture-log.js <out folder> [--today YYYY-MM-DD]
 *
 * The out folder is made, or emptied of a previous run's exercises.yaml and sessions/; one holding
 * anything else is refused rather than cleared.
 *
 * Plain Node, no dependencies: the YAML is written by hand in the one shape SessionYaml.kt writes.
 */

const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.join(__dirname, '..');

const USAGE = 'usage: node store/capture-log.js <out folder> [--today YYYY-MM-DD]';
const args = process.argv.slice(2);
const out = args[0];
if (!out || out.startsWith('--')) {
  console.error(USAGE);
  process.exit(2);
}
let today = new Date();
if (args.includes('--today')) {
  const value = args[args.indexOf('--today') + 1] ?? '';
  const [y, m, d] = (value.match(/^(\d{4})-(\d{2})-(\d{2})$/) ?? []).slice(1).map(Number);
  today = new Date(y, m - 1, d);
  // Date rolls 2026-02-30 over into March; read back, a day that isn't one differs.
  if (!y || today.getFullYear() !== y || today.getMonth() !== m - 1 || today.getDate() !== d) {
    console.error(`--today ${value || '(none)'} isn't a day. ${USAGE}`);
    process.exit(2);
  }
}
// Midnight here, and days counted by the calendar rather than in 24-hour steps, which a daylight
// saving change would shift.
const day = (offset) => new Date(today.getFullYear(), today.getMonth(), today.getDate() + offset);

// Mulberry32: a fixed sequence, so the same command writes the same files.
let seed = 688;
function random() {
  seed = (seed + 0x6d2b79f5) | 0;
  let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
  t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
  return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
}
const between = (lo, hi) => lo + Math.floor(random() * (hi - lo + 1));

/**
 * Each loaded lift: its rep range, the first weight in kilograms (stored weights are always kg), and
 * the step. A session's reps sit inside the range, rising a little each time, and once the first set
 * reaches the top the next session goes up a step and starts low in the range again, except in week 3,
 * whose note says to hold the weights for its fourth set.
 */
const LIFTS = {
  'db-goblet-squat': { min: 8, max: 12, kg: 16, step: 2 },
  'db-floor-press': { min: 8, max: 12, kg: 12, step: 2 },
  'db-row': { min: 8, max: 12, kg: 14, step: 2 },
  'db-romanian-deadlift': { min: 8, max: 12, kg: 16, step: 2 },
  'db-overhead-press': { min: 6, max: 10, kg: 10, step: 2 },
};
const state = Object.fromEntries(Object.entries(LIFTS).map(([id, l]) => [id, { kg: l.kg, base: l.min + 2 }]));

function repsEntry(id, sets, week) {
  const lift = LIFTS[id];
  const s = state[id];
  const done = [];
  for (let i = 0; i < sets; i++) {
    // Strongest on the first set, a rep or so off by the last.
    const reps = Math.max(lift.min, Math.min(lift.max, s.base + between(0, 2) - Math.floor(i / 2)));
    done.push({ reps, weight: s.kg, rest: i === sets - 1 ? 0 : between(85, 110) });
  }
  if (done[0].reps >= lift.max && week !== 3) {
    s.kg += lift.step;
    s.base = lift.min;
  } else {
    s.base = Math.min(lift.max, s.base + between(1, 2));
  }
  return [
    `- exercise: ${id}`,
    '  type: reps',
    '  sets:',
    ...done.flatMap((set) => [`  - reps: ${set.reps}`, `    weight: ${set.weight}`, `    rest_taken_sec: ${set.rest}`]),
  ];
}

const rest = (sec) => ['- exercise: rest', '  type: rest', `  rest_taken_sec: ${sec}`];

function holdEntry(id, sets, lo, hi) {
  const lines = [`- exercise: ${id}`, '  type: timed_hold', '  sets:'];
  for (let i = 0; i < sets; i++) {
    lines.push(`  - hold_sec: ${between(lo, hi)}`, `    rest_taken_sec: ${i === sets - 1 ? 0 : between(55, 70)}`);
  }
  return lines;
}

// The workouts as the seed has them, with week 3's fourth sets.
const WORKOUTS = {
  'db-full-body-a': (week) => {
    const sets = week >= 3 ? 4 : 3;
    return [
      ...repsEntry('db-goblet-squat', sets, week),
      ...rest(between(60, 80)),
      ...repsEntry('db-floor-press', sets, week),
      ...rest(between(60, 80)),
      ...repsEntry('db-row', sets, week),
    ];
  },
  'db-full-body-b': (week) => {
    const sets = week >= 3 ? 4 : 3;
    return [
      ...repsEntry('db-romanian-deadlift', sets, week),
      ...rest(between(60, 80)),
      ...repsEntry('db-overhead-press', sets, week),
      ...rest(between(60, 80)),
      ...holdEntry('farmers-carry', week >= 3 ? 4 : 3, 32, 45),
    ];
  },
  'mixed-conditioning': (week) => [
    '- exercise: burpees',
    '  type: hiit',
    '  rounds_completed: 4',
    ...rest(between(60, 75)),
    '- exercise: amrap-12-bodyweight',
    '  type: amrap',
    // A round more each time, so Progress's Getting stronger doesn't show it slipping.
    `  rounds_completed: ${5 + week}`,
    `  extra_reps: ${between(2, 14)}`,
    ...rest(between(100, 120)),
    '- exercise: easy-cardio',
    '  type: cardio',
    `  duration_sec: ${between(560, 640)}`,
  ],
};
const MINUTES = { 'db-full-body-a': [34, 44], 'db-full-body-b': [32, 42], 'mixed-conditioning': [26, 31] };

// The program's three training days, and a weekend conditioning session in the full weeks.
const PLAN = [];
for (const week of [1, 2, 3]) {
  const ab =
    week === 2
      ? ['db-full-body-b', 'db-full-body-a', 'db-full-body-b']
      : ['db-full-body-a', 'db-full-body-b', 'db-full-body-a'];
  [1, 3, 5].forEach((day, i) => PLAN.push({ week, day, workout: ab[i], program: 'dumbbell-strength' }));
  if (week < 3) PLAN.push({ week, day: 6, workout: 'mixed-conditioning', program: null });
}
// Stop at Week 3 Day 3, two days before today, so today is Day 5.
PLAN.splice(PLAN.findIndex((p) => p.week === 3 && p.day === 5));
const last = PLAN[PLAN.length - 1];
const dayOneOffset = -(2 + (last.week - 1) * 7 + (last.day - 1));

// Cleared only of what a previous run wrote: an out folder named by mistake, a checkout or a home
// folder, is refused rather than wiped.
const sessions = path.join(out, 'sessions');
const others = fs.existsSync(out) ? fs.readdirSync(out).filter((f) => f !== 'exercises.yaml' && f !== 'sessions') : [];
if (others.length) {
  console.error(`${out} holds more than a previous run's exercises.yaml and sessions/: name a new or empty folder.`);
  process.exit(2);
}
fs.rmSync(sessions, { recursive: true, force: true });
fs.mkdirSync(sessions, { recursive: true });
fs.copyFileSync(path.join(ROOT, 'content/seed/library.yaml'), path.join(out, 'exercises.yaml'));

for (const p of PLAN) {
  const start = day(dayOneOffset + (p.week - 1) * 7 + (p.day - 1));
  // An evening session, a little later or earlier each time.
  start.setHours(18, between(0, 50), between(0, 59), between(0, 999));
  const [lo, hi] = MINUTES[p.workout];
  const end = new Date(start.getTime() + between(lo * 60, hi * 60) * 1000 + between(0, 999));
  const id = start.toISOString().replace(/[:.]/g, '-');
  const lines = [
    'version: 1',
    `id: ${id}`,
    `workout: ${p.workout}`,
    ...(p.program ? [`program: ${p.program}`, `program_week: ${p.week}`, `program_day: Day ${p.day}`] : []),
    `started_at: ${start.toISOString()}`,
    `ended_at: ${end.toISOString()}`,
    'entries:',
    ...WORKOUTS[p.workout](p.week),
  ];
  fs.writeFileSync(path.join(sessions, `${id}.yaml`), lines.join('\n') + '\n');
}
const ymd = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
console.log(`${PLAN.length} sessions from ${ymd(day(dayOneOffset))}, the last on ${ymd(day(-2))}, in ${out}`);
