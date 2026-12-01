import { ASK } from '../../lib/reports';

/**
 * The built-in sheets, as definitions over the report datasets. Each can be opened in the builder
 * ("Customise") as the starting point of a custom sheet.
 *
 * Columns: `auto` shows a column only when a dual hunt is printed with both stakes; `whenFilled`
 * leaves it out when no row on the sheet has a value for it (Awards before any award is given);
 * `group` puts it under a heading shared with its neighbours; a key ending in "*" expands to every
 * day of the hunt.
 *
 * Sheet options: `defaults` are the answers the asked controls start with; `showOfficials` prints
 * the President and Master of Hounds in the header; `appendAwards` and `appendJudges` list the
 * special awards and the judges under the table; `landscape` turns the page for a wide sheet.
 */
const define = (id, group, definition) => ({ id, group, builtin: true, description: '', ...definition });

const builtinReports = [
  define('daily-speed-and-drive', 'Daily', {
    name: 'Daily speed and drive',
    description: 'The dogs of one day ranked by speed and drive only, the sheet posted at the end of each day. Empty the number of dogs to list every dog.',
    dataset: 'dogs',
    columns: [
      { key: 'place' },
      { key: 'daySpeedAndDrive', label: 'Score' },
      { key: 'number' },
      { key: 'name' },
      { key: 'stake', auto: true },
      { key: 'sire' },
      { key: 'dam' },
      { key: 'owner' },
    ],
    filters: { day: ASK, stake: ASK, limit: ASK, includeScratched: true, scoredOnly: true, splitByStake: false },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Day {dayNumber} speed and drive, {stake}',
  }),
  define('daily-top-dogs', 'Daily', {
    name: 'Daily top dogs',
    description: "The leading dogs on one day by speed and drive, with the day's total (endurance, hunting and trailing added), for any number of places and stake.",
    dataset: 'dogs',
    columns: [
      { key: 'place' },
      { key: 'dayTotal', label: 'Total' },
      { key: 'daySpeedAndDrive', label: 'S&D' },
      { key: 'number' },
      { key: 'name' },
      { key: 'stake', auto: true },
      { key: 'sire' },
      { key: 'dam' },
      { key: 'owner' },
    ],
    filters: { day: ASK, stake: ASK, limit: ASK, includeScratched: true, scoredOnly: true, splitByStake: false },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Day {dayNumber}, {top}, {stake}',
  }),
  // The id is from when this sheet was called "Top dogs overall"; links and saved copies use it.
  define('top-dogs-overall', 'Whole hunt', {
    name: 'Grand total points',
    description:
      'The final placings by grand total points (GTP): every day of speed and drive plus endurance, and the hunting and trailing scores. Top 40 unless changed, with the special awards and the judges underneath. Scratched dogs are not placed.',
    dataset: 'dogs',
    columns: [
      { key: 'place' },
      { key: 'number', label: 'Dog #' },
      { key: 'total', label: 'GTP', bold: true },
      { key: 'name' },
      { key: 'stake', auto: true },
      { key: 'sire' },
      { key: 'dam' },
      { key: 'owner' },
      { key: 'ownerLocation', whenFilled: true },
    ],
    filters: { day: null, stake: ASK, limit: ASK, includeScratched: true, scoredOnly: true, splitByStake: false },
    defaults: { limit: 40 },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Grand total points, {top}, {stake}',
    showOfficials: true,
    appendAwards: true,
    appendJudges: true,
  }),
  define('daily-score-sheet', 'Whole hunt', {
    name: 'Daily score sheet',
    description:
      'Every dog in number order with its scores broken down: hunting, trailing, speed and drive and endurance for each day with their totals, the grand total, and the scratch. Prints landscape.',
    dataset: 'dogs',
    columns: [
      { key: 'number', label: 'Dog #' },
      { key: 'huntingDay*' },
      { key: 'huntingTotal' },
      { key: 'trailingDay*' },
      { key: 'trailingTotal' },
      { key: 'sdDay*' },
      { key: 'speedAndDrive', label: 'Total', group: 'Speed and drive' },
      { key: 'enduranceDay*' },
      { key: 'endurance', label: 'Total', group: 'Endurance' },
      { key: 'total', label: 'Grand total', bold: true },
      { key: 'scratch' },
    ],
    filters: { day: null, stake: ASK, limit: null, includeScratched: true, scoredOnly: false, splitByStake: false },
    sort: { key: 'number', direction: 'asc' },
    title: 'Daily score sheet, {stake}',
    landscape: true,
  }),
  define('overall-speed-and-drive', 'Whole hunt', {
    name: 'Overall speed and drive',
    description: 'Speed and drive totals across the hunt with the daily breakdown, in the order of the final placings. Special awards are shown beside the dog once they are entered.',
    dataset: 'dogs',
    columns: [
      { key: 'place' },
      { key: 'speedAndDrive', label: 'Total S&D' },
      { key: 'sdDay*' },
      { key: 'number' },
      { key: 'name' },
      { key: 'awards', whenFilled: true },
      { key: 'stake', auto: true },
      { key: 'owner' },
    ],
    filters: { day: null, stake: ASK, limit: ASK, includeScratched: true, scoredOnly: false, splitByStake: false },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Overall speed and drive, {stake}',
  }),
  define('all-dogs-all-days', 'Whole hunt', {
    name: 'All dogs, all days',
    description: 'Speed and drive and endurance for every dog on every day, in dog number order, with the grand total. The Daily score sheet is the fuller version, with hunting and trailing.',
    dataset: 'dogs',
    columns: [{ key: 'number' }, { key: 'sdDay*' }, { key: 'enduranceDay*' }, { key: 'total', bold: true }],
    filters: { day: null, stake: 'ALL', limit: null, includeScratched: true, scoredOnly: false, splitByStake: false },
    sort: { key: 'number', direction: 'asc' },
    title: 'All dogs, all days',
  }),
  define('special-awards', 'Whole hunt', {
    name: 'Special awards',
    description: 'The awards given outside the scoring, such as Best Mouth and Classiest Hound, with the dog and its owner.',
    dataset: 'awards',
    columns: [{ key: 'title' }, { key: 'dogNumber' }, { key: 'dogName' }, { key: 'stake', auto: true }, { key: 'owner' }, { key: 'notes' }],
    filters: { day: null, stake: 'ALL', limit: null, splitByStake: false },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Special awards',
  }),
  define('scratches', 'Whole hunt', {
    name: 'Scratches',
    description: 'Every dog withdrawn from the hunt, with the judge and reason.',
    dataset: 'scratches',
    columns: [{ key: 'day' }, { key: 'dogNumber' }, { key: 'dogName' }, { key: 'time' }, { key: 'judgeNumber' }, { key: 'reason' }],
    filters: { day: null, stake: 'ALL', limit: null, judgeNumber: null, splitByStake: false },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Scratches',
  }),
  define('judge-summary', 'Whole hunt', {
    name: 'Judge summary',
    description: 'Crosses and dogs scored by every judge, per day, with the hunting and trailing scores they gave and the scratches they recorded.',
    dataset: 'judges',
    columns: [
      { key: 'number' },
      { key: 'name' },
      { key: 'crossesDay*' },
      { key: 'totalCrosses' },
      { key: 'totalScores' },
      { key: 'huntingScores' },
      { key: 'trailingScores' },
      { key: 'scratches' },
    ],
    filters: { day: null, stake: 'ALL', limit: null },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Judge summary',
  }),
  define('scores-for-one-dog', 'Details', {
    name: 'Scores for one dog',
    description: 'Every cross recorded for a dog, and whether it counted, optionally for a single day.',
    dataset: 'scores',
    columns: [{ key: 'day' }, { key: 'time' }, { key: 'judgeNumber' }, { key: 'points' }, { key: 'counted' }],
    filters: { day: ASK, dayAllowAll: true, stake: 'ALL', limit: null, dogNumber: ASK, judgeNumber: null, splitByStake: false },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Dog {dogNumber}, {day}',
  }),
  define('scores-by-one-judge', 'Details', {
    name: 'Scores by one judge',
    description: 'Every cross a judge recorded, optionally for a single day.',
    dataset: 'scores',
    columns: [{ key: 'day' }, { key: 'time' }, { key: 'dogNumber' }, { key: 'dogName' }, { key: 'points' }, { key: 'counted' }],
    filters: { day: ASK, dayAllowAll: true, stake: 'ALL', limit: null, dogNumber: null, judgeNumber: ASK, splitByStake: false },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Judge {judgeNumber}, {day}',
  }),
  define('hunting-and-trailing-scores', 'Details', {
    name: 'Hunting and trailing scores',
    description: "Every hunting and trailing score with its time, dog, judge and points, optionally for a single day: the list to check against the judges' cards.",
    dataset: 'categoryScores',
    columns: [{ key: 'day' }, { key: 'time' }, { key: 'category' }, { key: 'dogNumber' }, { key: 'dogName' }, { key: 'stake', auto: true }, { key: 'judgeNumber' }, { key: 'points' }],
    filters: { day: ASK, dayAllowAll: true, stake: 'ALL', limit: null, dogNumber: null, judgeNumber: null, splitByStake: false },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Hunting and trailing scores, {day}',
  }),
];

export default builtinReports;
