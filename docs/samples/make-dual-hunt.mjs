// Builds a dual hunt that was set up with the wrong number ranges, through the HTTP API of a running
// TrackHounds server, for trying the correction of the ranges on the Edit hunt page. When a file name
// is given the hunt is saved as a hunt file (the same file the Backups page downloads).
//
//   java -jar trackhounds/target/trackhounds-<version>.jar --server --trackhounds.port=8098 --trackhounds.data-dir=<an empty folder>
//   node docs/samples/make-dual-hunt.mjs http://127.0.0.1:8098 docs/samples/dual-hunt.db
//
// Arguments: base URL, file to save (optional). The server must be on an empty data folder. Every name
// in here is made up, and the same hunt comes out on every run.
//
// The mistake in it: all age was given the numbers 1 to 99 and derby 100 and up, but the derby dogs
// start at 50. The eight dogs numbered 52 to 95 were therefore registered as all age, and every cross
// they are in counted them down the all age ladder. Changing the second range to 50 on Edit hunt puts
// that right: 8 dogs move, 46 of the 60 crosses are scored again, and 4 typed-in figures are kept.
import { writeFileSync } from 'node:fs';

const [, , base = 'http://127.0.0.1:8098', saveAs] = process.argv;

async function call(method, path, body) {
  const response = await fetch(base + path, {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await response.text();
  if (!response.ok) throw new Error(`${method} ${path} -> ${response.status} ${text}`);
  return text ? JSON.parse(text) : null;
}

if ((await call('GET', '/dogs/list')).length > 0) {
  console.error('This server already has dogs. Start it on an empty data folder first.');
  process.exit(1);
}

// A small seeded generator, so the hunt is the same on every run.
let state = 20261201;
const rand = () => {
  state = (state + 0x6d2b79f5) | 0;
  let t = Math.imul(state ^ (state >>> 15), 1 | state);
  t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
  return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
};
const whole = (limit) => Math.floor(rand() * limit);
const clock = (minutes) => `${String(Math.floor(minutes / 60)).padStart(2, '0')}${String(minutes % 60).padStart(2, '0')}`;

// ---- The hunt, with the ranges as they were typed by mistake: derby from 100 instead of 50.
const START = 6 * 60 + 30;
await call('POST', '/hunt', {
  title: 'Harvest Moon Dual', dates: 'October 9 to 10, 2026', city: 'Waycross', state: 'GA',
  president: 'Pat Whitfield', masterOfHounds: 'Morgan Tate',
  stake: 'DUAL', huntInterval: 10, pointStep: 5, firstDogPoints: 35, packScoring: false, packMinimumPoints: 15, huntDays: 2,
  stakeTypeRange: ['ALL_AGE', 'DERBY', 'DERBY', 'DERBY'], stakeRange: [1, 100, 100, 100],
});
const judges = ['Lee Harmon', 'Dale Brooks', 'Sam Ortega'];
for (let i = 0; i < judges.length; i += 1) await call('POST', '/judges', { number: i + 1, name: judges[i], memberPin: '' });

// ---- The dogs, each registered with the stake those ranges give its number.
const names = [
  'Trooper', 'Belle', 'Boone', 'Jolene', 'Cash', 'Ember', 'Scout', 'Piper', 'Rowdy', 'Sadie', 'Copper', 'Duke',
  'Maggie', 'Ranger', 'Daisy', 'Hank', 'Ruby', 'Lucy', 'Rex', 'Dixie', 'Tucker', 'Willow', 'Bandit', 'Hazel',
];
const numbers = [3, 8, 12, 17, 21, 26, 33, 41, 52, 57, 63, 68, 74, 81, 88, 95, 102, 108, 115, 121, 127, 133, 140, 146];
const dogs = numbers.map((number, index) => ({
  number: String(number), name: `${index % 2 ? 'Sandhill' : 'Flatwoods'} ${names[index]}`, stake: number < 100 ? 'ALL_AGE' : 'DERBY',
  sire: 'Old Hickory', dam: 'Annie', owner: index % 2 ? 'Sandhill Kennels' : 'Flatwoods Kennels', ownerTown: 'Folkston', ownerState: 'GA',
}));
await call('POST', '/dogs', dogs);

// ---- Thirty crosses a day of three to seven dogs, saved with the points the scoring proposed.
let crosses = 0;
for (let day = 1; day <= 2; day += 1) {
  for (let k = 0; k < 30; k += 1) {
    const minute = START + 2 + whole(170);
    const pool = [...dogs];
    const picked = [];
    const count = 3 + whole(5);
    while (picked.length < count) picked.push(pool.splice(whole(pool.length), 1)[0].number);
    const proposed = await call('POST', '/dogs/cross-info', { dogNumbers: picked, startingPoints: 35, interval: 5, stakeType: 'DUAL' });
    const scores = proposed.map((row) => row.points);
    // Now and then a judge's own figure for the last dog, typed over the proposed one.
    if (k % 9 === 4) scores[scores.length - 1] += 2;
    await call('POST', '/dogs/scores', { day, startTime: clock(START), judge: 1 + whole(judges.length), crossTime: clock(minute), dogNumbers: picked, scores, interval: 10 });
    crosses += 1;
  }
}
await call('POST', '/category-scores', { category: 'HUNTING', day: 1, time: '0710', judgeNumber: 2, dogNumber: '57', points: 15 });
await call('POST', '/category-scores', { category: 'TRAILING', day: 1, time: '0740', judgeNumber: 3, dogNumber: '115', points: 10 });

// ---- What came out, and what correcting the ranges would do.
const change = await call('POST', '/hunt/stake-change', { ...(await call('GET', '/hunt')), stakeRange: [1, 50, 100, 100] });
console.log(`${dogs.length} dogs (${dogs.filter((dog) => dog.stake === 'DERBY').length} registered as derby), ${judges.length} judges, ${crosses} crosses over 2 days`);
console.log(`derby from 50 instead of 100: ${change.dogs.length} dogs move (${change.dogs.map((dog) => dog.number).join(', ')}), ${change.crosses.length} crosses are scored again, ${change.kept.length} typed-in figures are kept`);

if (saveAs) {
  const response = await fetch(`${base}/data/backups/download`);
  if (!response.ok) throw new Error(`the hunt file could not be downloaded: ${response.status}`);
  writeFileSync(saveAs, Buffer.from(await response.arrayBuffer()));
  console.log(`saved ${saveAs}`);
}
