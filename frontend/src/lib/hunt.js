/** Helpers that derive things from the current hunt. */

export const MAX_DAYS = 4;

/** Days of the hunt as [1, 2, ...]; four when no hunt is loaded. */
export function huntDays(hunt) {
  const count = Math.min(MAX_DAYS, Math.max(1, Number(hunt?.huntDays) || MAX_DAYS));
  return Array.from({ length: count }, (_, index) => index + 1);
}

/** Day options for a select or segmented control. */
export function dayOptions(hunt) {
  return huntDays(hunt).map((day) => ({ value: day, label: `Day ${day}` }));
}

/**
 * The stake the hunt gives a dog number, or null when it says nothing about it. By evens and odds
 * the even numbers are one stake and the odd numbers the other; otherwise the number ranges decide.
 * The number is taken by its value, so 0 and 00, two different dogs, are both even.
 */
export function stakeForNumber(hunt, number) {
  if (!Number.isFinite(number) || number < 0) return null;
  if (hunt?.stakesByEvenOdd) return (number % 2 === 0) === Boolean(hunt.evenNumbersDerby) ? 'DERBY' : 'ALL_AGE';
  if (!hunt?.stakeRange || !hunt?.stakeTypeRange) return null;
  for (let i = 0; i < hunt.stakeRange.length; i += 1) {
    const isLast = i === hunt.stakeRange.length - 1;
    if (number >= hunt.stakeRange[i] && (isLast || number < hunt.stakeRange[i + 1])) return hunt.stakeTypeRange[i];
  }
  return null;
}

/** Where a dog's proposed stake comes from, for a hint under the stake control. */
export function stakeSourceHint(hunt) {
  return hunt?.stakesByEvenOdd ? 'From the hunt’s evens and odds.' : 'From the hunt’s number ranges.';
}

/** True when the hunt places all-age and derby dogs as two separate competitions. */
export function isDualHunt(hunt) {
  return hunt?.stake === 'DUAL';
}

/**
 * Whether a dog's stake is worth showing next to its name: always in a dual hunt, and in a
 * single-stake hunt only when the dog's stake differs from the hunt's (a dog registered outside
 * the number ranges). Showing "All age" on every row of an all-age hunt would say nothing.
 */
export function showsStake(hunt, stake) {
  if (!stake) return false;
  if (!hunt?.stake) return true;
  return hunt.stake === 'DUAL' || stake !== hunt.stake;
}

/** The stake views offered on standings and score lists of a dual hunt. */
export const STAKE_VIEWS = [
  { value: 'ALL', label: 'Both stakes' },
  { value: 'ALL_AGE', label: 'All age' },
  { value: 'DERBY', label: 'Derby' },
];

/** Where the hunt is held, as "City, State" (either part may be missing); empty when neither is set. */
export function huntLocation(hunt) {
  return [hunt?.city, hunt?.state].map((part) => String(part ?? '').trim()).filter(Boolean).join(', ');
}

/**
 * Endurance of a day, in percent of that day's speed and drive: 10 on day 1 and 20 on day 2 in
 * every hunt, and on days 3 and 4 what the hunt sets (30 and 40 unless changed).
 */
export function endurancePercent(hunt, day) {
  if (day === 3) return Number(hunt?.endurancePercentDay3 ?? 30);
  if (day === 4) return Number(hunt?.endurancePercentDay4 ?? 40);
  return day * 10;
}

/**
 * How the hunt scores the times of its crosses. By blocks, each day is cut into blocks of the
 * hunt's minutes from its start time and a dog keeps its highest cross in each block. By intervals,
 * a dog keeps one cross in any stretch of those minutes, wherever it falls, and the crosses kept
 * are the ones that give the dog its highest total for the day.
 */
export function isIntervalScoring(hunt) {
  return Boolean(hunt?.intervalScoring);
}

/** The minutes of the hunt's blocks or intervals. With 0 every cross counts. */
export function scoringMinutes(hunt) {
  return Math.max(0, Math.floor(Number(hunt?.huntInterval) || 0));
}

/** The time scoring in a few words: "Blocks of 5 min", "Intervals of 5 min", or "Every cross counts". */
export function timeScoringLabel(hunt) {
  const minutes = scoringMinutes(hunt);
  if (minutes === 0) return 'Every cross counts';
  return `${isIntervalScoring(hunt) ? 'Intervals' : 'Blocks'} of ${minutes} min`;
}

/** A time of day some minutes from 7:00, for the examples: 7 gives "7:07". */
const exampleTime = (minutes) => `${Math.floor((420 + minutes) / 60)}:${String((420 + minutes) % 60).padStart(2, '0')}`;

/** What the time scoring does to a dog's crosses, in the hunt's own minutes, with an example on the clock. */
export function timeScoringRule(hunt) {
  const minutes = scoringMinutes(hunt);
  if (minutes === 0) return 'With 0 minutes every cross counts.';
  if (minutes === 1) return 'A dog keeps its highest cross of each minute.';
  if (isIntervalScoring(hunt)) {
    return `A dog keeps one cross in any ${minutes} minutes, wherever they fall: a cross kept at ${exampleTime(7)} is the only one kept from ${exampleTime(8 - minutes)} to ${exampleTime(6 + minutes)}. The crosses kept are the ones that give the dog its highest total for the day, so a high cross is sometimes dropped for two lower ones either side of it.`;
  }
  return `Each day is cut into blocks of ${minutes} minutes from its start time: with a start at 7:00, ${exampleTime(0)} to ${exampleTime(minutes - 1)}, then ${exampleTime(minutes)} to ${exampleTime(2 * minutes - 1)}, and so on. A dog keeps its highest cross in each block.`;
}

/** The same in one short sentence, for a page that only reminds the scorekeeper of it. */
export function timeScoringReminder(hunt) {
  const minutes = scoringMinutes(hunt);
  if (minutes === 0) return '';
  return isIntervalScoring(hunt)
    ? `A dog keeps one cross in any ${minutes} minutes: the ones that give its highest total.`
    : `A dog's highest cross in each block counts, the blocks counted from the day's start time.`;
}

/** Why a cross does not count, for a tooltip. */
export function notCountedReason(hunt) {
  return isIntervalScoring(hunt)
    ? `less than ${scoringMinutes(hunt)} minutes from a cross of this dog that is kept`
    : 'a higher cross of this dog in the same block';
}

/** What correcting a day's start time does to its crosses. */
export function startTimeEffect(hunt) {
  return isIntervalScoring(hunt)
    ? 'This hunt is scored by intervals, which are not counted from the start time: the same crosses count as before.'
    : 'Every cross of the day is sorted into blocks again from the new time.';
}

/** The lowest points a cross proposes: the pack minimum under pack scoring, otherwise zero. */
export function lowestCrossPoints(hunt) {
  return hunt?.packScoring ? Math.max(0, Number(hunt.packMinimumPoints) || 0) : 0;
}

/** Points for a place in a cross (0 for the first dog): the first-dog points less the step per dog ahead, never below `lowest`. */
export function ladderPoints(firstDogPoints, pointStep, position, lowest = 0) {
  return Math.max(lowest, Number(firstDogPoints) - Number(pointStep) * position);
}

/**
 * The points of the first dogs of a cross as a sentence fragment, to show what a scoring setting
 * does: "35, 30, 25, 20, 15, 15, 15" for pack scoring with a minimum of 15.
 */
export function ladderPreview(firstDogPoints, pointStep, lowest = 0, length = 8) {
  const first = Number(firstDogPoints) || 0;
  const step = Number(pointStep) || 0;
  return Array.from({ length }, (_, position) => ladderPoints(first, step, position, lowest)).join(', ');
}

/**
 * Awards most hunts give, offered as one-click names on the Awards page: two from the field, and
 * the two given out after the bench shows. Any other name can be typed.
 */
export const AWARD_SUGGESTIONS = ['Best Mouth', 'Classiest Hound', 'Best in Show', 'Best Opposite Sex'];

/**
 * The faults a dog is scratched for, as the hunts' fault list has them: the abbreviation a judge
 * writes on the card, and the fault in words. The scratch sheet offers them in this order, the
 * order of the list. A scratch is kept and printed with the fault in words.
 */
export const SCRATCH_FAULTS = [
  { code: 'B', name: 'Babbling' },
  { code: 'CBO', name: 'Crated by Owner' },
  { code: 'FA', name: 'Failed to Answer' },
  { code: 'FTH', name: 'Failed to Hark' },
  { code: 'H', name: 'Howling' },
  { code: 'L', name: 'Loafing' },
  { code: 'RBT', name: 'Running Back Track' },
  { code: 'RCT', name: 'Running Covered Tracks' },
  { code: 'RDT', name: 'Running Dog Tracks' },
  { code: 'RTC', name: 'Return to Cast' },
  { code: 'WD', name: 'Withdrawn' },
];

/** The last choice of the scratch sheet: a hunt's own reason, typed in. */
export const OTHER_SCRATCH_REASON = 'Other';

/** A fault as the scratch sheet offers it, the abbreviation first so it is found as the card has it: "RBT – Running Back Track". */
export function scratchFaultLabel(fault) {
  return `${fault.code} – ${fault.name}`;
}
