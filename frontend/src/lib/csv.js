import { stakeForNumber } from './hunt';

/** Parse CSV text into rows of cells. Handles quoted cells, doubled quotes, and CRLF line ends. */
export function parseCsv(text) {
  const rows = [];
  let row = [];
  let cell = '';
  let quoted = false;
  const source = String(text || '').replace(/^\uFEFF/, '');
  for (let i = 0; i < source.length; i += 1) {
    const char = source[i];
    if (quoted) {
      if (char === '"') {
        if (source[i + 1] === '"') {
          cell += '"';
          i += 1;
        } else {
          quoted = false;
        }
      } else {
        cell += char;
      }
    } else if (char === '"') {
      quoted = true;
    } else if (char === ',') {
      row.push(cell);
      cell = '';
    } else if (char === '\n' || char === '\r') {
      if (char === '\r' && source[i + 1] === '\n') i += 1;
      row.push(cell);
      rows.push(row);
      row = [];
      cell = '';
    } else {
      cell += char;
    }
  }
  if (cell !== '' || row.length > 0) {
    row.push(cell);
    rows.push(row);
  }
  return rows.filter((cells) => cells.some((value) => value.trim() !== ''));
}

const HEADER_NAMES = {
  number: ['number', 'no', 'num', 'dog', 'dognumber', 'dogno', 'id'],
  name: ['name', 'dogname', 'hound'],
  stake: ['stake', 'staketype', 'class'],
  sire: ['sire', 'father'],
  dam: ['dam', 'mother'],
  owner: ['owner', 'ownerkennel', 'kennel', 'handler'],
  ownerTown: ['ownertown', 'town', 'city', 'ownercity'],
  ownerState: ['ownerstate', 'state', 'st'],
  registrationNumber: ['registrationnumber', 'registrationno', 'registration', 'regnumber', 'regno', 'reg', 'registrynumber', 'registry'],
  oneDayOption: ['onedayoption', 'oneday', 'odo', 'option'],
};

/** The same limit the server keeps (DogEntity.REGISTRATION_NUMBER_LENGTH). */
const REGISTRATION_NUMBER_LENGTH = 40;

const normalizeHeader = (value) => String(value || '').toLowerCase().replace(/[^a-z]/g, '');

/**
 * Map a header row to field positions; null when the row does not look like a header. A header
 * names the number column. It names the name column too, or, in a list of numbers with no names,
 * it has no number in it: a first row "7, Dog" is dog 7, whose name is Dog.
 */
function detectHeader(cells) {
  const positions = {};
  cells.forEach((cell, index) => {
    const key = normalizeHeader(cell);
    const field = Object.keys(HEADER_NAMES).find((name) => HEADER_NAMES[name].includes(key));
    if (field && positions[field] === undefined) positions[field] = index;
  });
  if (positions.number === undefined) return null;
  const holdsNumber = cells.some((cell) => /^[0-9]+$/.test(String(cell ?? '').trim()));
  return positions.name !== undefined || !holdsNumber ? positions : null;
}

/** Accepts the ways people write a stake in a spreadsheet. Returns null when unrecognised. */
export function normalizeStake(value) {
  const key = normalizeHeader(value);
  if (key === '') return '';
  if (['allage', 'aa', 'a', 'all', 'open'].includes(key)) return 'ALL_AGE';
  if (['derby', 'd'].includes(key)) return 'DERBY';
  return null;
}

/**
 * Whether a cell of the One Day Option column says yes. Empty and "no" mean no; "yes", "y", "x",
 * "1", "true" and the words themselves mean yes. Returns null for anything else.
 */
export function normalizeYesNo(value) {
  const key = String(value || '').trim().toLowerCase().replace(/[^a-z0-9]/g, '');
  if (['', 'no', 'n', 'false', 'f', '0'].includes(key)) return false;
  if (['yes', 'y', 'true', 't', '1', 'x', 'odo', 'oneday', 'onedayoption'].includes(key)) return true;
  return null;
}

/**
 * Turn CSV text into dog rows for the Add dogs page.
 *
 * A header row naming the number column decides the columns; without one the columns are number,
 * name, stake, sire, dam, owner, owner town, owner state, registration number, one day option in
 * that order. A dog needs its number and nothing else, so every column but the first may be empty
 * or missing: a file of numbers, one to a line, is a list of dogs. Rows with a name and no number,
 * with a number that is not digits, with an unrecognised stake, with a registration number that is
 * too long or with a One Day Option cell that is neither yes nor no are skipped and reported.
 */
export function dogsFromCsv(text, hunt) {
  const rows = parseCsv(text);
  if (rows.length === 0) return { dogs: [], skipped: [], hasOwner: false };
  let positions = detectHeader(rows[0]);
  let start = 1;
  if (!positions) {
    positions = { number: 0, name: 1, stake: 2, sire: 3, dam: 4, owner: 5, ownerTown: 6, ownerState: 7, registrationNumber: 8, oneDayOption: 9 };
    start = 0;
  }
  const at = (cells, field) => (positions[field] === undefined ? '' : String(cells[positions[field]] ?? '').trim());

  const dogs = [];
  const skipped = [];
  const seen = new Set();
  let hasOwner = false;
  for (let index = start; index < rows.length; index += 1) {
    const cells = rows[index];
    const line = index + 1;
    const number = at(cells, 'number');
    const name = at(cells, 'name');
    if (!number && !name) continue;
    if (!number) {
      skipped.push({ line, reason: `Line ${line}: ${name} has no dog number.` });
      continue;
    }
    if (!/^[0-9]{1,6}$/.test(number)) {
      skipped.push({ line, reason: `Line ${line}: "${number}" is not a dog number (digits only).` });
      continue;
    }
    if (seen.has(number)) {
      skipped.push({ line, reason: `Line ${line}: dog ${number} appears more than once.` });
      continue;
    }
    let stake = normalizeStake(at(cells, 'stake'));
    if (stake === null) {
      skipped.push({ line, reason: `Line ${line}: stake "${at(cells, 'stake')}" is not All age or Derby.` });
      continue;
    }
    if (stake === '') stake = stakeForNumber(hunt, parseInt(number, 10)) || 'ALL_AGE';
    const registrationNumber = at(cells, 'registrationNumber');
    if (registrationNumber.length > REGISTRATION_NUMBER_LENGTH) {
      skipped.push({ line, reason: `Line ${line}: the registration number "${registrationNumber}" is longer than ${REGISTRATION_NUMBER_LENGTH} characters.` });
      continue;
    }
    const oneDayOption = normalizeYesNo(at(cells, 'oneDayOption'));
    if (oneDayOption === null) {
      skipped.push({ line, reason: `Line ${line}: "${at(cells, 'oneDayOption')}" in the One Day Option column is not yes or no.` });
      continue;
    }
    const owner = at(cells, 'owner');
    if (owner) hasOwner = true;
    seen.add(number);
    dogs.push({ number, name, stake, sire: at(cells, 'sire'), dam: at(cells, 'dam'), owner, ownerTown: at(cells, 'ownerTown'), ownerState: at(cells, 'ownerState'), registrationNumber, oneDayOption });
  }
  return { dogs, skipped, hasOwner };
}
