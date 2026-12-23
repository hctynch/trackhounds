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
 * special awards and the judges under the table; `landscape` turns the page sideways. A landscape
 * sheet is set in smaller type, for many narrow columns, unless it says `compact: false`.
 * `blocks` sets the text in blocks, as on the sheets the hunts printed before (asked for on
 * 2026-12-23): "cells" draws a box around every cell, "first" boxes the first column only, the
 * place of a dog.
 *
 * A dog entered as a One Day Option is marked beside its name on every sheet without being asked
 * for (see toCells in lib/reports.js). The sheets that print a dog by its number alone have a
 * One Day Option column instead, left out while no dog on the sheet is one.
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
    blocks: 'first',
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
    blocks: 'first',
  }),
  // The id is from when this sheet was called "Top dogs overall"; links and saved copies use it.
  define('top-dogs-overall', 'Whole hunt', {
    name: 'Grand total points',
    description:
      'The final placings by grand total points (GTP): every day of speed and drive plus endurance, and the hunting and trailing scores. Top 40 unless changed, with the special awards and the judges underneath. Registration numbers are printed when dogs have them. Scratched dogs are not placed. Prints landscape.',
    dataset: 'dogs',
    columns: [
      { key: 'place' },
      { key: 'number', label: 'Dog #' },
      { key: 'total', label: 'GTP', bold: true },
      { key: 'name' },
      // The dog's number with another organization: printed once a dog on the sheet has one.
      { key: 'registrationNumber', label: 'Reg. no.', whenFilled: true },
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
    // Asked for on 2026-12-13: the page turned sideways, so names, sires, dams and owners have
    // room on one line each. The type stays the size of the other sheets.
    landscape: true,
    compact: false,
    // The place in a block, and the award in one under it, as on the hunt's own sheet.
    blocks: 'first',
  }),
  define('daily-score-sheet', 'Whole hunt', {
    name: 'Daily score sheet',
    description:
      'Every dog in number order with its scores broken down: hunting, trailing, speed and drive and endurance for each day with their totals, the grand total, and the scratch. A scratched dog keeps its scores and totals on this sheet, with the scratch beside them. Prints landscape.',
    dataset: 'dogs',
    columns: [
      { key: 'number', label: 'Dog #' },
      // The totals are what the dog earned (the "earned" columns), also for a dog that was
      // scratched afterwards: asked for on 2026-12-23, where the sheet used to print 0. The
      // Scratch column says that the dog is out; the placings are on Grand total points.
      { key: 'huntingDay*' },
      { key: 'earnedHuntingTotal', label: 'Total' },
      { key: 'trailingDay*' },
      { key: 'earnedTrailingTotal', label: 'Total' },
      { key: 'sdDay*' },
      { key: 'earnedSpeedAndDrive', label: 'Total', group: 'Speed and drive' },
      { key: 'enduranceDay*' },
      { key: 'earnedEndurance', label: 'Total', group: 'Endurance' },
      { key: 'earnedTotal', label: 'Grand total', bold: true },
      { key: 'oneDayOption', whenFilled: true },
      { key: 'scratch' },
    ],
    filters: { day: null, stake: ASK, limit: null, includeScratched: true, scoredOnly: false, splitByStake: false },
    sort: { key: 'number', direction: 'asc' },
    title: 'Daily score sheet, {stake}',
    landscape: true,
    blocks: 'cells',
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
    description:
      'Speed and drive and endurance for every dog on every day, in dog number order, with the grand total. A scratched dog keeps its total here, as on the Daily score sheet, which is the fuller version with hunting and trailing.',
    dataset: 'dogs',
    // The grand total is what the dog earned, scratched or not, as on the Daily score sheet.
    columns: [{ key: 'number' }, { key: 'sdDay*' }, { key: 'enduranceDay*' }, { key: 'earnedTotal', label: 'Total points', bold: true }, { key: 'oneDayOption', whenFilled: true }],
    filters: { day: null, stake: 'ALL', limit: null, includeScratched: true, scoredOnly: false, splitByStake: false },
    sort: { key: 'number', direction: 'asc' },
    title: 'All dogs, all days',
    blocks: 'cells',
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
    description: 'Crosses and dogs scored by every judge, per day, with the hunting and trailing scores they gave, the scratches they recorded, and how many dog numbers in their crosses are not registered.',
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
      { key: 'unregisteredDogs', whenFilled: true },
    ],
    filters: { day: null, stake: 'ALL', limit: null },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Judge summary',
  }),
  define('unregistered-dogs', 'Details', {
    name: 'Unregistered dogs in crosses',
    description:
      "Judge by judge, the crosses with a dog number that is not registered: the number, its place in the cross, and the cross as it was entered with that number in brackets. The list to go through with the judges; a cross drops off it when it is corrected.",
    dataset: 'unregistered',
    columns: [
      { key: 'judgeNumber' },
      { key: 'judgeName' },
      { key: 'day' },
      { key: 'time' },
      { key: 'dogNumber', label: 'Dog #', bold: true },
      { key: 'position' },
      { key: 'crossDogs' },
      { key: 'status' },
    ],
    filters: { day: ASK, dayAllowAll: true, limit: null, dogNumber: null, judgeNumber: null },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Unregistered dogs in crosses, {day}',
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
  // The entries on their own, without a score on the page (asked for on 2026-12-13).
  define('dog-list', 'Lists', {
    name: 'Dog list',
    description: 'Every dog entered, in number order: number, name, sire, dam and owner. No scores.',
    dataset: 'dogs',
    columns: [{ key: 'number', label: 'Dog #' }, { key: 'name' }, { key: 'sire' }, { key: 'dam' }, { key: 'owner' }],
    filters: { day: null, stake: ASK, limit: null, includeScratched: true, scoredOnly: false, splitByStake: false },
    sort: { key: 'number', direction: 'asc' },
    title: 'Dog list, {stake}',
  }),
  define('judge-list', 'Lists', {
    name: 'Judge list',
    description: 'The judges of the hunt in number order: number and name, and the member PIN when one is entered. No scores.',
    dataset: 'judges',
    columns: [{ key: 'number', label: 'Judge #' }, { key: 'name' }, { key: 'memberPin', whenFilled: true }],
    filters: { day: null, stake: 'ALL', limit: null },
    sort: { key: 'rank', direction: 'asc' },
    title: 'Judge list',
  }),
];

export default builtinReports;
