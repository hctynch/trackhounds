import PropTypes from 'prop-types';
import { useEffect, useState } from 'react';
import { MAX_DAYS, ladderPreview, timeScoringRule } from '../lib/hunt';
import { Alert, Button, Field, Input, Panel, PanelBody, PanelFooter, PanelHeader, STAKE_LABELS, SegmentedControl, Select } from './ui';

const STAKES = ['ALL_AGE', 'DERBY', 'DUAL'].map((value) => ({ value, label: STAKE_LABELS[value] }));
const RANGE_STAKES = ['ALL_AGE', 'DERBY'];
/** How a dog number gives its stake: by the number ranges, or by whether it is even or odd. */
const NUMBERING = [
  { value: 'RANGES', label: 'Number ranges' },
  { value: 'EVEN_ODD', label: 'Evens and odds' },
];
/** How the times of the crosses are scored: by blocks from the day's start time, or by intervals. */
const TIME_SCORING = [
  { value: 'BLOCKS', label: 'Blocks' },
  { value: 'INTERVALS', label: 'Intervals' },
];
const SCORING = [
  { value: 'STANDARD', label: 'Standard scoring' },
  { value: 'PACK', label: 'Pack scoring' },
];
/** The days whose endurance percentage the hunt sets itself. */
const ENDURANCE_DAYS = [3, 4];
const enduranceField = (day) => `endurancePercentDay${day}`;
/** The days of the hunt, as chosen on the form. */
const dayCount = (values) => Math.min(MAX_DAYS, Math.max(1, Number(values.huntDays) || MAX_DAYS));

export const emptyHunt = {
  title: '',
  dates: '',
  city: '',
  state: '',
  president: '',
  masterOfHounds: '',
  // The minutes of a block, or of an interval when the hunt is scored by intervals.
  huntInterval: 5,
  intervalScoring: false,
  pointStep: 5,
  firstDogPoints: 35,
  packScoring: false,
  packMinimumPoints: 15,
  // Endurance on days 3 and 4, in percent of the day's speed and drive. Days 1 and 2 are 10 and 20 in every hunt.
  endurancePercentDay3: 30,
  endurancePercentDay4: 40,
  huntDays: 4,
  stake: 'ALL_AGE',
  stakeTypeRange: ['ALL_AGE', 'ALL_AGE', 'ALL_AGE', 'ALL_AGE'],
  stakeRange: [0, 0, 0, 0],
  // Evens and odds instead of the ranges: the even numbers are all age and the odd numbers derby,
  // or the other way round.
  stakesByEvenOdd: false,
  evenNumbersDerby: false,
};

function validate(values) {
  const errors = {};
  if (!values.title || values.title.trim().length < 1) errors.title = 'Give the hunt a title.';
  if (Number(values.huntInterval) < 0) errors.interval = 'The minutes cannot be negative.';
  if (Number(values.pointStep) < 0) errors.pointStep = 'The point step cannot be negative.';
  if (Number(values.firstDogPoints) < 0) errors.firstDogPoints = 'The first-dog points cannot be negative.';
  if (values.packScoring) {
    if (values.packMinimumPoints === '' || Number(values.packMinimumPoints) < 0) errors.packMinimumPoints = 'Enter the minimum points, 0 or more.';
    else if (Number(values.packMinimumPoints) > Number(values.firstDogPoints)) errors.packMinimumPoints = 'The minimum cannot be higher than the first-dog points.';
  }
  if (Number(values.huntDays) < 1 || Number(values.huntDays) > MAX_DAYS) errors.huntDays = `A hunt has between 1 and ${MAX_DAYS} days.`;
  // Only the days the hunt has are on the form, so only they are checked.
  ENDURANCE_DAYS.filter((day) => day <= dayCount(values)).forEach((day) => {
    const typed = values[enduranceField(day)];
    const percent = Number(typed);
    if (typed === '' || typed === null || typed === undefined || !Number.isInteger(percent) || percent < 0 || percent > 100) {
      errors[enduranceField(day)] = 'A whole number from 0 to 100.';
    }
  });
  values.stakeRange.forEach((start, index) => {
    if (Number(start) < 0) errors[`startingNumber${index + 1}`] = 'Starting numbers cannot be negative.';
  });
  // Evens and odds always give both stakes; the ranges have to be set up to.
  if (values.stake === 'DUAL' && !values.stakesByEvenOdd) {
    const hasAllAge = values.stakeTypeRange.includes('ALL_AGE');
    const hasDerby = values.stakeTypeRange.includes('DERBY');
    if (!hasAllAge || !hasDerby) errors.stake = 'A dual stake needs at least one all-age range and one derby range.';
  }
  return errors;
}

/** What the chosen scoring does to a cross, in words and with this hunt's own numbers. */
function scoringDescription(values) {
  const first = Number(values.firstDogPoints) || 0;
  const step = Number(values.pointStep) || 0;
  if (!values.packScoring) {
    return (
      <>
        Every dog in a cross gets {step} fewer points than the dog ahead of it, down to zero: <span className="tabular text-ink">{ladderPreview(first, step, 0)}</span>.
      </>
    );
  }
  const minimum = Math.max(0, Number(values.packMinimumPoints) || 0);
  return (
    <>
      Points count down from {first} to {minimum}, and every dog after that also receives {minimum}:{' '}
      <span className="tabular text-ink">{ladderPreview(first, step, minimum)}</span> and so on.
    </>
  );
}

/** What endurance adds on each day of this hunt, in one sentence with the hunt's own numbers. */
function enduranceDescription(values) {
  const percents = [10, 20, values.endurancePercentDay3, values.endurancePercentDay4].slice(0, dayCount(values));
  const parts = percents.map((percent, index) => `${percent === '' || percent === null || percent === undefined ? '?' : Number(percent)}% on day ${index + 1}`);
  const list = parts.length > 1 ? `${parts.slice(0, -1).join(', ')} and ${parts[parts.length - 1]}` : parts[0];
  return `Endurance adds a share of each day's speed and drive to the dog's total: ${list}.`;
}

/**
 * Create and edit share one form. `initial` fills the fields; `onSubmit` receives the hunt payload
 * and may return a map of field errors from the server. `rangesNote` is printed under the stakes
 * by number (the ranges, or evens and odds), and `timeScoringNote` under the time scoring (blocks
 * or intervals): what changing them does to a hunt that is under way.
 */
function HuntForm({ initial = emptyHunt, onSubmit, onCancel, submitLabel = 'Save hunt', title, description, rangesNote, timeScoringNote }) {
  const [values, setValues] = useState(initial);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    setValues(initial);
  }, [initial]);

  // A dual stake always starts with one range of each type so the ranges make sense.
  useEffect(() => {
    if (values.stake !== 'DUAL') return;
    setValues((current) => {
      const next = [...current.stakeTypeRange];
      if (!next.includes('ALL_AGE')) next[0] = 'ALL_AGE';
      if (!next.includes('DERBY')) next[1] = 'DERBY';
      return next.join() === current.stakeTypeRange.join() ? current : { ...current, stakeTypeRange: next };
    });
  }, [values.stake]);

  const set = (field) => (event) => setValues((current) => ({ ...current, [field]: event.target.value }));
  const setRange = (index, field, value) =>
    setValues((current) => {
      const next = [...current[field]];
      next[index] = value;
      return { ...current, [field]: next };
    });

  const handleSubmit = async (event) => {
    event.preventDefault();
    const found = validate(values);
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    setSaving(true);
    const payload = {
      title: values.title.trim(),
      dates: values.dates,
      city: values.city.trim(),
      state: values.state.trim(),
      president: values.president.trim(),
      masterOfHounds: values.masterOfHounds.trim(),
      stake: values.stake,
      huntInterval: Number(values.huntInterval),
      intervalScoring: Boolean(values.intervalScoring),
      pointStep: Number(values.pointStep),
      firstDogPoints: Number(values.firstDogPoints),
      packScoring: Boolean(values.packScoring),
      // Kept when pack scoring is off, so switching it back on brings the same minimum.
      packMinimumPoints: Math.max(0, Number(values.packMinimumPoints) || 0),
      huntDays: Number(values.huntDays),
      // A day the hunt does not have is not on the form: it keeps the percentage it had.
      endurancePercentDay3: dayCount(values) >= 3 ? Number(values.endurancePercentDay3) : Number(initial.endurancePercentDay3 ?? emptyHunt.endurancePercentDay3),
      endurancePercentDay4: dayCount(values) >= 4 ? Number(values.endurancePercentDay4) : Number(initial.endurancePercentDay4 ?? emptyHunt.endurancePercentDay4),
      stakeTypeRange: values.stakeTypeRange,
      stakeRange: values.stakeRange.map(Number),
      // The ranges are kept as they are while the hunt goes by evens and odds.
      stakesByEvenOdd: Boolean(values.stakesByEvenOdd),
      evenNumbersDerby: Boolean(values.evenNumbersDerby),
    };
    const serverErrors = await onSubmit(payload);
    setSaving(false);
    if (serverErrors) setErrors(serverErrors);
  };

  return (
    <form onSubmit={handleSubmit} noValidate>
      <div className="grid gap-6 xl:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
        <div className="flex flex-col gap-6">
          <Panel>
            <PanelHeader title={title} description={description} />
            <PanelBody className="flex flex-col gap-4">
              <Field label="Title" required error={errors.title}>
                {({ id, invalid }) => (
                  <Input id={id} invalid={invalid} value={values.title} onChange={set('title')} placeholder="Spring Trial 2026" autoFocus />
                )}
              </Field>
              <div className="grid gap-4 sm:grid-cols-[minmax(0,1fr)_9rem]">
                <Field label="Dates" hint="Free text, printed on every report.">
                  {({ id }) => <Input id={id} value={values.dates} onChange={set('dates')} placeholder="March 14 to 17, 2026" />}
                </Field>
                <Field label="Days" error={errors.huntDays}>
                  {({ id, invalid }) => (
                    <Select id={id} invalid={invalid} value={values.huntDays} onChange={set('huntDays')}>
                      {Array.from({ length: MAX_DAYS }, (_, index) => index + 1).map((count) => (
                        <option key={count} value={count}>
                          {count} {count === 1 ? 'day' : 'days'}
                        </option>
                      ))}
                    </Select>
                  )}
                </Field>
              </div>
              <div className="grid gap-4 sm:grid-cols-[minmax(0,1fr)_9rem]">
                <Field label="City" hint="Where the hunt is held. Printed with the state on every report.">
                  {({ id }) => <Input id={id} value={values.city} onChange={set('city')} placeholder="Ocala" />}
                </Field>
                <Field label="State">
                  {({ id }) => <Input id={id} value={values.state} onChange={set('state')} placeholder="FL" />}
                </Field>
              </div>
              <div className="grid gap-4 sm:grid-cols-2">
                <Field label="President" hint="Printed on the hunt summary.">
                  {({ id }) => <Input id={id} value={values.president} onChange={set('president')} />}
                </Field>
                <Field label="Master of Hounds" hint="Printed on the hunt summary.">
                  {({ id }) => <Input id={id} value={values.masterOfHounds} onChange={set('masterOfHounds')} />}
                </Field>
              </div>
            </PanelBody>
          </Panel>

          <Panel>
            <PanelHeader title="Scoring" description="How crosses are scored in this hunt" />
            <PanelBody className="flex flex-col gap-4">
              <div className="flex flex-col gap-3">
                <p className="text-small font-medium text-ink">Time scoring</p>
                <div className="flex flex-wrap items-start gap-x-5 gap-y-3">
                  <SegmentedControl
                    label="Time scoring"
                    options={TIME_SCORING}
                    value={values.intervalScoring ? 'INTERVALS' : 'BLOCKS'}
                    onChange={(way) => setValues((current) => ({ ...current, intervalScoring: way === 'INTERVALS' }))}
                    className="shrink-0"
                  />
                  <p className="min-w-[16rem] flex-1 text-small text-ink-muted" aria-live="polite">
                    {timeScoringRule(values)}
                  </p>
                </div>
                <Field
                  label={values.intervalScoring ? 'Interval length (minutes)' : 'Block length (minutes)'}
                  hint="With 0 every cross counts."
                  error={errors.interval}
                  className="sm:w-1/3"
                >
                  {({ id, invalid }) => (
                    <Input id={id} type="number" numeric min={0} invalid={invalid} value={values.huntInterval} onChange={set('huntInterval')} />
                  )}
                </Field>
                <p className="text-small text-ink-muted">
                  {timeScoringNote ||
                    'Blocks never give a dog less than intervals do, and are the easier of the two to figure by hand. The choice and the minutes can be changed later: every day is then scored again, and the crosses keep the points they were entered with.'}
                </p>
              </div>
              <div className="grid gap-4 border-t border-line pt-4 sm:grid-cols-3">
                <Field
                  label="First-dog points"
                  hint="Points for the first dog across. Normally 35."
                  error={errors.firstDogPoints}
                >
                  {({ id, invalid }) => (
                    <Input id={id} type="number" numeric min={0} invalid={invalid} value={values.firstDogPoints} onChange={set('firstDogPoints')} />
                  )}
                </Field>
                <Field
                  label="Point step"
                  hint="Points deducted for each following dog. Normally 5."
                  error={errors.pointStep}
                >
                  {({ id, invalid }) => (
                    <Input id={id} type="number" numeric min={0} invalid={invalid} value={values.pointStep} onChange={set('pointStep')} />
                  )}
                </Field>
              </div>
              <div className="flex flex-col gap-3 border-t border-line pt-4">
                <div className="flex flex-wrap items-start gap-x-5 gap-y-3">
                  <SegmentedControl
                    label="Scoring method"
                    options={SCORING}
                    value={values.packScoring ? 'PACK' : 'STANDARD'}
                    onChange={(method) => setValues((current) => ({ ...current, packScoring: method === 'PACK' }))}
                    className="shrink-0"
                  />
                  <p className="min-w-[16rem] flex-1 text-small text-ink-muted" aria-live="polite">
                    {scoringDescription(values)}
                  </p>
                </div>
                {values.packScoring && (
                  <Field
                    label="Minimum points"
                    hint="The lowest points a dog in a cross receives. Normally 15."
                    error={errors.packMinimumPoints}
                    className="sm:w-1/3"
                  >
                    {({ id, invalid }) => (
                      <Input id={id} type="number" numeric min={0} invalid={invalid} value={values.packMinimumPoints} onChange={set('packMinimumPoints')} />
                    )}
                  </Field>
                )}
                <p className="text-small text-ink-muted">
                  The method sets the points proposed when a cross is entered; a judge&apos;s own figure can still be typed over any of them. Changing it later
                  does not alter crosses already saved.
                </p>
              </div>
              <div className="flex flex-col gap-3 border-t border-line pt-4">
                <div className="flex flex-col gap-1">
                  <p className="text-small font-medium text-ink">Endurance</p>
                  <p className="text-small text-ink-muted" aria-live="polite">
                    {enduranceDescription(values)}
                  </p>
                </div>
                {dayCount(values) >= ENDURANCE_DAYS[0] && (
                  <div className="grid gap-4 sm:grid-cols-3">
                    {ENDURANCE_DAYS.filter((day) => day <= dayCount(values)).map((day) => (
                      <Field key={day} label={`Day ${day} endurance (%)`} hint={`Normally ${day * 10}.`} error={errors[enduranceField(day)]}>
                        {({ id, invalid }) => (
                          <Input
                            id={id}
                            type="number"
                            numeric
                            min={0}
                            max={100}
                            step={1}
                            invalid={invalid}
                            value={values[enduranceField(day)]}
                            onChange={set(enduranceField(day))}
                          />
                        )}
                      </Field>
                    ))}
                  </div>
                )}
                <p className="text-small text-ink-muted">
                  {dayCount(values) >= ENDURANCE_DAYS[0]
                    ? 'Days 1 and 2 are the same in every hunt. A percentage can be changed later: the total of every dog is then added up again, and the crosses stay as they were entered.'
                    : 'Days 3 and 4 have a percentage of their own, set here when the hunt has those days.'}
                </p>
              </div>
            </PanelBody>
          </Panel>

          <Panel>
            <PanelHeader title="Stake" description="Which stakes run in this hunt" />
            <PanelBody className="flex flex-col gap-3">
              <SegmentedControl
                label="Stake"
                options={STAKES}
                value={values.stake}
                onChange={(stake) => setValues((current) => ({ ...current, stake }))}
                className="self-start"
              />
              {values.stake === 'DUAL' && (
                <Alert tone="info">
                  A dual stake scores all-age and derby dogs separately in each cross. Assign dog numbers to stakes with the number ranges, or by evens and odds.
                </Alert>
              )}
              {errors.stake && <Alert tone="danger">{errors.stake}</Alert>}
            </PanelBody>
          </Panel>
        </div>

        <Panel className="self-start">
          <PanelHeader
            title="Stakes by number"
            description={
              values.stakesByEvenOdd
                ? 'Dogs get their stake from their number: the even numbers are one stake and the odd numbers the other.'
                : 'Dogs get their stake from their number. Each range starts at the number given and runs up to the next range.'
            }
          />
          <div className="border-b border-line px-5 py-3">
            <SegmentedControl
              label="How numbers give the stake"
              options={NUMBERING}
              value={values.stakesByEvenOdd ? 'EVEN_ODD' : 'RANGES'}
              onChange={(numbering) => setValues((current) => ({ ...current, stakesByEvenOdd: numbering === 'EVEN_ODD' }))}
            />
          </div>
          {values.stakesByEvenOdd && (
            <PanelBody className="flex flex-col divide-y divide-line" padded={false}>
              {[
                { label: 'Even numbers', example: '0, 00, 2, 4, 6 and so on', derby: Boolean(values.evenNumbersDerby), evenDerbyWhen: 'DERBY' },
                { label: 'Odd numbers', example: '1, 3, 5, 7 and so on', derby: !values.evenNumbersDerby, evenDerbyWhen: 'ALL_AGE' },
              ].map((row) => (
                <div key={row.label} className="grid grid-cols-[1fr_1fr] items-end gap-3 px-5 py-3">
                  <div className="pb-1">
                    <p className="text-body font-medium text-ink">{row.label}</p>
                    <p className="text-small text-ink-muted tabular">{row.example}</p>
                  </div>
                  <Field label={`Stake of the ${row.label.toLowerCase()}`}>
                    {({ id }) => (
                      <Select
                        id={id}
                        value={row.derby ? 'DERBY' : 'ALL_AGE'}
                        onChange={(event) => setValues((current) => ({ ...current, evenNumbersDerby: event.target.value === row.evenDerbyWhen }))}
                      >
                        {RANGE_STAKES.map((stake) => (
                          <option key={stake} value={stake}>
                            {STAKE_LABELS[stake]}
                          </option>
                        ))}
                      </Select>
                    )}
                  </Field>
                </div>
              ))}
            </PanelBody>
          )}
          {!values.stakesByEvenOdd && (
            <PanelBody className="flex flex-col divide-y divide-line" padded={false}>
              {values.stakeRange.map((start, index) => (
                <div key={index} className="grid grid-cols-[auto_1fr_1fr] items-end gap-3 px-5 py-3">
                  <span className="pb-2 font-serif text-[17px] text-ink-muted tabular">{index + 1}</span>
                  <Field label="Stake">
                    {({ id }) => (
                      <Select id={id} value={values.stakeTypeRange[index]} onChange={(event) => setRange(index, 'stakeTypeRange', event.target.value)}>
                        {RANGE_STAKES.map((stake) => (
                          <option key={stake} value={stake}>
                            {STAKE_LABELS[stake]}
                          </option>
                        ))}
                      </Select>
                    )}
                  </Field>
                  <Field label="Starts at" error={errors[`startingNumber${index + 1}`]}>
                    {({ id, invalid }) => (
                      <Input
                        id={id}
                        type="number"
                        numeric
                        min={0}
                        invalid={invalid}
                        value={start}
                        onChange={(event) => setRange(index, 'stakeRange', event.target.value)}
                      />
                    )}
                  </Field>
                </div>
              ))}
            </PanelBody>
          )}
          <PanelFooter className="flex-col items-start justify-start gap-1.5">
            <p className="text-small text-ink-muted">
              {values.stakesByEvenOdd
                ? 'The two stakes are always different: choosing one sets the other. A number counts by its value, so 0 and 00, which are two dogs, are both even.'
                : 'Leave every range at 0 if all dogs share one stake.'}
            </p>
            {rangesNote && <p className="text-small text-ink-muted">{rangesNote}</p>}
          </PanelFooter>
        </Panel>
      </div>

      <div className="mt-6 flex justify-end gap-2">
        <Button variant="secondary" onClick={onCancel} disabled={saving}>
          Cancel
        </Button>
        <Button variant="primary" type="submit" loading={saving}>
          {submitLabel}
        </Button>
      </div>
    </form>
  );
}

HuntForm.propTypes = {
  initial: PropTypes.shape({
    title: PropTypes.string,
    dates: PropTypes.string,
    city: PropTypes.string,
    state: PropTypes.string,
    president: PropTypes.string,
    masterOfHounds: PropTypes.string,
    huntInterval: PropTypes.oneOfType([PropTypes.number, PropTypes.string]),
    intervalScoring: PropTypes.bool,
    pointStep: PropTypes.oneOfType([PropTypes.number, PropTypes.string]),
    firstDogPoints: PropTypes.oneOfType([PropTypes.number, PropTypes.string]),
    packScoring: PropTypes.bool,
    packMinimumPoints: PropTypes.oneOfType([PropTypes.number, PropTypes.string]),
    endurancePercentDay3: PropTypes.oneOfType([PropTypes.number, PropTypes.string]),
    endurancePercentDay4: PropTypes.oneOfType([PropTypes.number, PropTypes.string]),
    huntDays: PropTypes.oneOfType([PropTypes.number, PropTypes.string]),
    stake: PropTypes.string,
    stakeTypeRange: PropTypes.arrayOf(PropTypes.string),
    stakeRange: PropTypes.arrayOf(PropTypes.oneOfType([PropTypes.number, PropTypes.string])),
    stakesByEvenOdd: PropTypes.bool,
    evenNumbersDerby: PropTypes.bool,
  }),
  onSubmit: PropTypes.func.isRequired,
  onCancel: PropTypes.func.isRequired,
  submitLabel: PropTypes.string,
  title: PropTypes.node.isRequired,
  description: PropTypes.node,
  rangesNote: PropTypes.node,
  timeScoringNote: PropTypes.node,
};

export default HuntForm;
