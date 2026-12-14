import { STAKE_LABELS } from '../ui';

/** A stake for a printed sheet. */
export function stakeLabel(stake) {
  return STAKE_LABELS[stake] || String(stake || '');
}

/** What a sheet prints beside a dog that was entered as a One Day Option. */
export const ONE_DAY_OPTION_MARK = '(One Day Option)';

/**
 * A dog's name for a printed sheet. A dog entered as a One Day Option and a scratched dog are
 * marked, so the sheet says so: "Belle (One Day Option) (scratched)".
 */
export function dogLabel(dog) {
  const name = dog.dogName || dog.name || '';
  return [name, dog.oneDayOption ? ONE_DAY_OPTION_MARK : '', dog.scratched ? '(scratched)' : ''].filter(Boolean).join(' ');
}
