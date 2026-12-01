// Builds the sample hunt of this folder through the HTTP API of a running TrackHounds server and,
// when a file name is given, saves it as a hunt file (the same file the Backups page downloads).
//
//   java -jar trackhounds/target/trackhounds-<version>.jar --server --trackhounds.port=8097 --trackhounds.data-dir=<an empty folder>
//   node docs/samples/make-sample-hunt.mjs http://127.0.0.1:8097 3 docs/samples/sample-hunt.db
//
// Arguments: base URL, number of days (2 to 6, default 3), file to save (optional).
// The server must be on an empty data folder. Every name in here is made up, and the same hunt comes
// out on every run.
import { writeFileSync } from 'node:fs';

const [, , base = 'http://127.0.0.1:8097', daysArg = '3', saveAs] = process.argv;
const days = Math.min(6, Math.max(2, Number.parseInt(daysArg, 10) || 3));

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

if ((await call('GET', '/dogs')).length > 0) {
  console.error('This server already has dogs. Start it on an empty data folder first.');
  process.exit(1);
}

// A small seeded generator, so the hunt is the same on every run.
let state = 20260314;
const rand = () => {
  state = (state + 0x6d2b79f5) | 0;
  let t = Math.imul(state ^ (state >>> 15), 1 | state);
  t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
  return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
};
const whole = (limit) => Math.floor(rand() * limit);
const clock = (minutes) => `${String(Math.floor(minutes / 60)).padStart(2, '0')}${String(minutes % 60).padStart(2, '0')}`;
const colon = (minutes) => `${clock(minutes).slice(0, 2)}:${clock(minutes).slice(2)}`;

// ---- The hunt: pack scoring, 35 down to 15, a ten minute scoring interval.
const START = 6 * 60 + 30; // every day starts at 06:30
const INTERVAL = 10;
const BUCKETS = 30; // 06:30 to 11:30
await call('POST', '/hunt', {
  title: 'Piedmont Spring Trial', dates: `March 14 to ${13 + days}, 2026`, city: 'Ocala', state: 'FL',
  president: 'Pat Whitfield', masterOfHounds: 'Morgan Tate',
  stake: 'ALL_AGE', huntInterval: INTERVAL, pointStep: 5, firstDogPoints: 35, packScoring: true, packMinimumPoints: 15, huntDays: days,
  stakeTypeRange: ['ALL_AGE', 'ALL_AGE', 'ALL_AGE', 'ALL_AGE'], stakeRange: [0, 0, 0, 0],
});

const judges = ['Lee Harmon', 'Dale Brooks', 'Sam Ortega', 'Chris Vaughn', 'Terry Mills', 'Jamie Rhodes', 'Alex Pruitt', 'Robin Sykes'];
for (let i = 0; i < judges.length; i += 1) await call('POST', '/judges', { number: i + 1, name: judges[i], memberPin: '' });

// ---- The dogs: twelve owners with four dogs each.
const owners = [
  ['Carter Kennels', 'Ocala', 'FL', "Carter's"],
  ['Black Creek Kennels', 'Palatka', 'FL', 'Black Creek'],
  ['J. Whitfield', 'Waycross', 'GA', "Whitfield's"],
  ['Suwannee Ridge Kennels', 'Live Oak', 'FL', 'Suwannee Ridge'],
  ['M. Lockhart', 'Valdosta', 'GA', "Lockhart's"],
  ['D. Hale', 'Lake City', 'FL', "Hale's"],
  ['Flatwoods Kennels', 'Starke', 'FL', 'Flatwoods'],
  ['Sandhill Kennels', 'Folkston', 'GA', 'Sandhill'],
  ['R. & T. Boyd', 'Jasper', 'FL', "Boyd's"],
  ['Cedar Hammock Kennels', 'Chiefland', 'FL', 'Cedar Hammock'],
  ['Pine Hollow Kennels', 'Homerville', 'GA', 'Pine Hollow'],
  ['K. Dawson', 'Madison', 'FL', "Dawson's"],
];
const names = [
  'Trooper', 'Belle', 'Boone', 'Jolene', 'Cash', 'Ember', 'Scout', 'Piper', 'Rowdy', 'Sadie', 'Copper', 'Duke',
  'Maggie', 'Ranger', 'Daisy', 'Hank', 'Ruby', 'Lucy', 'Rex', 'Dixie', 'Tucker', 'Willow', 'Bandit', 'Hazel',
  'Jake', 'Rose', 'Major', 'Clover', 'Drifter', 'Pearl', 'Timber', 'June', 'Rambler', 'Opal', 'Ridge Runner', 'Minnie',
  'Smoke', 'Lacy', 'Banjo', 'Ivy', 'Gunner', 'Sage', 'Whiskey', 'Stella', 'Moose', 'Juniper',
];
// Parents have names of their own, so no dog reads as its own sire or dam.
const sires = ['Big Timber', 'Old Hickory', 'Thunder', 'Sarge', 'Ruckus', 'Diesel', 'Chief', 'Buckshot'];
const dams = ['Annie', 'Birdie', 'Fancy', 'Goldie', 'Lottie', 'Mabel', 'Nellie', 'Queenie', 'Tillie', 'Winnie'];

let number = 0;
const dogs = names.map((name, index) => {
  number += 1 + whole(9);
  const owner = owners[index % owners.length];
  const other = owners[(index * 5 + 3) % owners.length];
  return {
    number: String(number), name: `${owner[3]} ${name}`, stake: 'ALL_AGE',
    sire: `${other[3]} ${sires[whole(sires.length)]}`, dam: `${owner[3]} ${dams[whole(dams.length)]}`,
    owner: owner[0], ownerTown: owner[1], ownerState: owner[2],
    // How often a dog is in a cross and how near the front: the spread between the dogs.
    strength: 0.6 + rand(),
  };
});
// Two dogs that finish on exactly the same points, to try the tie-break (see the end of this file).
const tied = [
  { number: '301', name: "Hale's Echo", stake: 'ALL_AGE', sire: 'Black Creek Chief', dam: "Hale's Mabel", owner: 'D. Hale', ownerTown: 'Lake City', ownerState: 'FL' },
  { number: '302', name: "Boyd's Tango", stake: 'ALL_AGE', sire: 'Sandhill Sarge', dam: "Boyd's Nellie", owner: 'R. & T. Boyd', ownerTown: 'Jasper', ownerState: 'FL' },
];
const registered = ({ strength, ...dog }) => dog;
await call('POST', '/dogs', [...dogs, ...tied].map(registered));

// ---- Three dogs leave the hunt: on the first day, before the second, and during the last.
const scratches = [
  { dog: dogs[9], day: 1, minute: 8 * 60 + 10, judge: 2, reason: 'Injured' },
  { dog: dogs[22], day: 2, minute: START, judge: 5, reason: 'Withdrawn by owner' },
  { dog: dogs[35], day: days, minute: 9 * 60 + 40, judge: 7, reason: 'Not found' },
];
const running = (dog, day, minute) => {
  const scratch = scratches.find((entry) => entry.dog === dog);
  return !scratch || day < scratch.day || (day === scratch.day && minute < scratch.minute);
};

// ---- The crosses.
let crossCount = 0;
async function cross(day, judge, minute, dogNumbers) {
  const proposed = await call('POST', '/dogs/cross-info', { dogNumbers, startingPoints: 35, interval: 5, stakeType: 'ALL_AGE' });
  await call('POST', '/dogs/scores', {
    day, startTime: clock(START), judge, crossTime: clock(minute), dogNumbers, scores: proposed.map((row) => row.points), interval: INTERVAL,
  });
  crossCount += 1;
}

for (let day = 1; day <= days; day += 1) {
  // A dog has better and worse days.
  const form = new Map(dogs.map((dog) => [dog, dog.strength ** 1.5 * (0.7 + rand() * 0.6)]));
  const busy = new Map(); // minute -> the dogs already in a cross at that minute
  const taken = new Set(); // one cross per judge and minute
  // Picks dogs for a cross: the stronger ones more often, and nearer the front.
  const pick = (minute, count) => {
    const at = busy.get(minute) || new Set();
    busy.set(minute, at);
    const pool = dogs.filter((dog) => running(dog, day, minute) && !at.has(dog));
    const chosen = [];
    while (chosen.length < count && pool.length) {
      let r = rand() * pool.reduce((sum, dog) => sum + form.get(dog), 0);
      let index = 0;
      for (; index < pool.length - 1; index += 1) {
        r -= form.get(pool[index]);
        if (r <= 0) break;
      }
      const dog = pool.splice(index, 1)[0];
      at.add(dog);
      chosen.push(dog.number);
    }
    return chosen;
  };

  const total = 200 + whole(30);
  for (let k = 0; k < total; k += 1) {
    let minute;
    let judge;
    do {
      minute = START + 2 + whole(BUCKETS * INTERVAL - 4);
      judge = 1 + whole(judges.length);
    } while (taken.has(`${judge}@${minute}`));
    taken.add(`${judge}@${minute}`);
    await cross(day, judge, minute, pick(minute, 2 + whole(7)));
  }

  // The tied pair: twelve crosses a day in which they lead, turn about, each in an interval of its
  // own. Six firsts (35) and six seconds (30) each: 390 a day for both.
  for (let i = 0; i < 12; i += 1) {
    const minute = START + (1 + 2 * i) * INTERVAL + 2;
    const pair = i % 2 === 0 ? [tied[0].number, tied[1].number] : [tied[1].number, tied[0].number];
    await cross(day, 1 + (i % judges.length), minute, [...pair, ...pick(minute, 1 + whole(3))]);
  }
  if (day === days) {
    // Their last cross together was at 10:22 with 302 ahead. Four minutes later, in the same scoring
    // interval, 301 crosses once more behind three other dogs: 20 points, less than the 30 it already
    // has there, so it does not count. It is still 301's last crossing of the hunt, and that is what
    // places 301 above 302.
    const minute = START + 23 * INTERVAL + 6;
    await cross(day, 4, minute, [...pick(minute, 3), tied[0].number]);
  }
}

// ---- Hunting and trailing: single scores a judge gives one dog, 5 to 20 points, a few dozen of each
// a day. Drawn after every cross, so the crosses are the same as before these were added. The tied
// pair gets none: their tie stays a tie.
let categoryCount = 0;
for (let day = 1; day <= days; day += 1) {
  for (const category of ['HUNTING', 'TRAILING']) {
    const total = 22 + whole(10);
    for (let k = 0; k < total; k += 1) {
      const minute = START + 2 + whole(BUCKETS * INTERVAL - 4);
      const pool = dogs.filter((dog) => running(dog, day, minute));
      const dog = pool[whole(pool.length)];
      await call('POST', '/category-scores', {
        category, day, time: clock(minute), judgeNumber: 1 + whole(judges.length), dogNumber: dog.number, points: 5 * (1 + whole(4)),
      });
      categoryCount += 1;
    }
  }
}

for (const scratch of scratches) {
  await call('POST', '/dogs/scratches', { dogNumber: scratch.dog.number, day: scratch.day, time: colon(scratch.minute), judgeNumber: scratch.judge, reason: scratch.reason });
}
await call('POST', '/awards', { title: 'Best Mouth', dogNumber: dogs[4].number, notes: 'Voted by the judges' });
await call('POST', '/awards', { title: 'Classiest Hound', dogNumber: dogs[17].number, notes: '' });
await call('POST', '/awards', { title: 'Sportsmanship', dogNumber: dogs[30].number, notes: 'Given to the owner' });

// ---- What came out.
const overall = await call('GET', '/dogs/scores/top/100/overall');
const placed = overall.filter((row) => Number(row.totalPoints) > 0);
const place = (dogNumber) => placed.findIndex((row) => row.dogNumber === dogNumber) + 1;
console.log(`${dogs.length + tied.length} dogs, ${judges.length} judges, ${crossCount} crosses and ${categoryCount} hunting and trailing scores over ${days} days, ${scratches.length} scratches, 3 awards`);
console.log('top five:', placed.slice(0, 5).map((row) => `${row.dogNumber} (${row.totalPoints})`).join(', '));
console.log(`placed: ${placed.length}; lowest: ${placed.at(-1).dogNumber} (${placed.at(-1).totalPoints})`);
console.log(`the tie: 301 in place ${place('301')} on ${placed[place('301') - 1].totalPoints}, 302 in place ${place('302')} on ${placed[place('302') - 1].totalPoints}`);
console.log('scratched:', scratches.map((scratch) => `${scratch.dog.number} (day ${scratch.day}, ${colon(scratch.minute)}, ${scratch.reason})`).join('; '));

if (saveAs) {
  const response = await fetch(`${base}/data/backups/download`);
  if (!response.ok) throw new Error(`the hunt file could not be downloaded: ${response.status}`);
  writeFileSync(saveAs, Buffer.from(await response.arrayBuffer()));
  console.log(`saved ${saveAs}`);
}
