/**
 * Regenerates every Play Console graphic asset into `store/out/`.
 *
 * Nothing here is committed: every output is derived from something already in the repo, so storing
 * the results as well would be a second copy to keep in step. What is committed is this script and
 * `feature-graphic.html`, which is the part that was genuinely at risk of being lost — the assets
 * were first produced by hand in a scratch directory, and without this file the next release would
 * have meant re-deriving the crops, the safe-zone maths and the font wiring from scratch.
 *
 * Sources, all versioned:
 *   app icon        assets/images/icon.png
 *   feature graphic store/feature-graphic.html + site/fonts/*.woff2
 *   screenshots     site/assets/img/*.jpg   (the same captures the landing page uses)
 *   tablet shots    store/tablet/{7,10}-inch/*.jpg   (layout-shots.sh on capture-log.js's data)
 *
 * `sharp` and `playwright` are deliberately NOT project dependencies — the same rule Playwright
 * already follows for browser checks. They are needed once per release and would otherwise sit in
 * every `npm ci` on CI. Install them outside the repo and point NODE_PATH at them:
 *
 *   mkdir ../kettle-store-tools && cd ../kettle-store-tools && npm i sharp playwright
 *   npx playwright install chromium-headless-shell
 *   cd -
 *   NODE_PATH=../kettle-store-tools/node_modules node store/build-assets.js
 */

let sharp;
let chromium;
try {
  sharp = require('sharp');
  ({ chromium } = require('playwright'));
} catch {
  console.error(
    'Missing sharp/playwright. They are not project dependencies on purpose — see the header of\n' +
      'this file for the four commands that install them outside the repo and run this script.',
  );
  process.exit(1);
}

const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.join(__dirname, '..');
const OUT = path.join(__dirname, 'out');

/**
 * Play: "Maximum dimension cannot exceed twice the minimum dimension." The captures are 1080x2204,
 * 2.041:1, so each needs 44px more width or 44px less height.
 *
 * The 2026-11-17 set leaves nothing to trim: the AVD ran at a size that makes 2204 exactly the app
 * between the system bars, and the session screens' buttons reach the bottom row. Trimming 44px cut
 * their outlines. So the shot is widened instead, 11px a side, each side repeating its own edge column:
 * the sides are a flat field (the page, or the runner's phase colour), so the band is invisible, and a
 * hairline that runs to the edge, like the tab bar's, runs on through it. A letterbox in a fixed
 * colour would show as bars on half of them.
 */
const PAD = 11;

/**
 * Order matters: this is the order they appear in the listing, and Play caps a phone listing at
 * **eight**, so it is a chosen subset. `site/assets/img` also holds session-hold, import, exercise
 * and settings, which the landing page can afford and the listing cannot.
 *
 * Today leads, since it is the first thing the app shows; the reps set (carrying "last time") and the
 * receipt (the only shot naming a record) back the listing's claims about remembering what you
 * lifted, so drop a list screen before either of those.
 */
const SHOTS = ['today', 'session-reps', 'session-hiit', 'session-complete', 'library', 'programs', 'progress', 'sessions'];

if (SHOTS.length > 8) throw new Error(`Play allows 8 phone screenshots; SHOTS lists ${SHOTS.length}`);

/**
 * Play's tablet slots, from scripts/layout-shots.sh's store sizes on the emulator (#688): the 7-inch
 * from the tablet upright, a medium window (600–840dp), and the 10-inch from it on its side, a wide
 * one, so each shows the layout that size of tablet gets. Same order as the phone listing.
 *
 * Play wants a tablet shot at 16:9 or 9:16 exactly, each side 1,080–3,840px (its tablet range is
 * 1,080–7,680, its general cap 3,840, so both hold), four to eight of them. The emulator's display is
 * set to exactly that for the capture (window-sizes.sh's store_pixels), so nothing is padded here: a
 * 16:10 capture padded out showed the pad, the status bar pushed down and the navigation bar's shade
 * grown into a band. These only check.
 */
const TABLET = {
  '7-inch': ['today', 'session-reps', 'session-interval', 'exercise', 'program', 'progress'],
  '10-inch': ['today', 'session-reps', 'session-interval', 'exercise', 'program', 'progress'],
};

for (const [slot, shots] of Object.entries(TABLET)) {
  if (shots.length < 4 || shots.length > 8)
    throw new Error(`Play wants 4 to 8 ${slot} tablet screenshots; ${slot} lists ${shots.length}`);
}

async function icon() {
  // 512x512 32-bit PNG, sRGB, under 1024 KB. The source is a full square with no transparency and
  // no baked corner radius, which is what Play requires — it applies its own 30% radius and shadow,
  // so pre-rounding here would double up. Verified below rather than assumed.
  const out = path.join(OUT, 'icon-512.png');
  await sharp(path.join(ROOT, 'assets/images/icon.png')).resize(512, 512).png().toFile(out);

  const { data } = await sharp(out).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  let nonOpaque = 0;
  for (let i = 3; i < data.length; i += 4) if (data[i] < 255) nonOpaque++;
  if (nonOpaque > 0) throw new Error(`icon-512.png has ${nonOpaque} non-opaque pixels; Play wants a full square`);

  const kb = fs.statSync(out).size / 1024;
  if (kb > 1024) throw new Error(`icon-512.png is ${kb.toFixed(0)} KB, over Play's 1024 KB limit`);
  console.log(`icon-512.png                 512x512   ${kb.toFixed(0)} KB`);
}

async function featureGraphic() {
  // Rendered in a browser rather than composed in sharp, purely so the wordmark uses the real
  // Space Grotesk from site/fonts rather than whatever fontconfig happens to resolve.
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1024, height: 500 }, deviceScaleFactor: 1 });
  await page.goto('file:///' + path.join(__dirname, 'feature-graphic.html').replace(/\\/g, '/'));
  await page.evaluate(async () => {
    await document.fonts.ready;
  });
  const unloaded = await page.evaluate(async () => {
    await document.fonts.ready;
    return Array.from(document.fonts)
      .filter((f) => f.status !== 'loaded')
      .map((f) => `${f.family} ${f.weight}`);
  });
  const raw = path.join(OUT, '_feature-raw.png');
  await page.screenshot({ path: raw });
  await browser.close();

  // A silently-unloaded brand font is the failure this catches: the page still renders, just in the
  // system fallback, and nothing about the output looks wrong until it is next to the app.
  if (unloaded.length) throw new Error(`brand fonts did not load: ${unloaded.join(', ')}`);

  // Play wants JPEG or 24-bit PNG with no alpha for this one.
  const out = path.join(OUT, 'feature-graphic-1024x500.png');
  await sharp(raw).flatten({ background: '#c05c2b' }).removeAlpha().png().toFile(out);
  fs.unlinkSync(raw);

  const m = await sharp(out).metadata();
  if (m.hasAlpha) throw new Error('feature graphic still has an alpha channel');
  console.log(`feature-graphic-1024x500.png 1024x500  ${(fs.statSync(out).size / 1024).toFixed(0)} KB`);
}

async function screenshots() {
  let n = 1;
  for (const name of SHOTS) {
    const out = path.join(OUT, `screen-${String(n).padStart(2, '0')}-${name}.png`);
    await sharp(path.join(ROOT, 'site/assets/img', `${name}.jpg`))
      .extend({ left: PAD, right: PAD, extendWith: 'copy' })
      .removeAlpha()
      .png()
      .toFile(out);

    const m = await sharp(out).metadata();
    const ratio = Math.max(m.width, m.height) / Math.min(m.width, m.height);
    if (ratio > 2) throw new Error(`${out} is ${ratio.toFixed(3)}:1, over Play's 2:1 ceiling`);
    console.log(`${path.basename(out).padEnd(29)}${m.width}x${m.height} ratio ${ratio.toFixed(2)}`);
    n++;
  }
}

async function tabletScreenshots() {
  for (const [slot, shots] of Object.entries(TABLET)) {
    let n = 1;
    for (const name of shots) {
      const out = path.join(OUT, `tablet-${slot}-${String(n).padStart(2, '0')}-${name}.png`);
      await sharp(path.join(ROOT, 'store/tablet', slot, `${name}.jpg`))
        .removeAlpha()
        .png()
        .toFile(out);

      const m = await sharp(out).metadata();
      if (m.hasAlpha) throw new Error(`${out} has an alpha channel`);
      if (Math.max(m.width, m.height) * 9 !== Math.min(m.width, m.height) * 16) {
        throw new Error(`${out} is ${m.width}x${m.height}, not 16:9: capture at layout-shots.sh's store sizes`);
      }
      if (Math.min(m.width, m.height) < 1080 || Math.max(m.width, m.height) > 3840) {
        throw new Error(`${out} is ${m.width}x${m.height}, outside 1,080–3,840px`);
      }
      console.log(`${path.basename(out).padEnd(40)}${m.width}x${m.height}`);
      n++;
    }
  }
}

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  await icon();
  await featureGraphic();
  await screenshots();
  await tabletScreenshots();
  console.log(`\nWrote ${fs.readdirSync(OUT).length} files to store/out/`);
})();
