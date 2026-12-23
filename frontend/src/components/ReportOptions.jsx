import PropTypes from 'prop-types';
import { useCallback, useEffect, useState } from 'react';
import { LuRotateCcw, LuSave } from 'react-icons/lu';
import { useNavigate } from 'react-router-dom';
import { useHunt } from '../hooks/useHunt';
import { setReportStyle, useReportStyle } from '../hooks/useReportStyle';
import { DEFAULT_REPORT_STYLE, PALETTE, STYLE_COLORS, TEXT_SIZES, isColor, textOn } from '../lib/reportStyle';
import ReportService from '../services/ReportService';
import ReportGenerator from './ReportGenerator';
import { Button, Field, Input, PageHeader, Panel, PanelBody, PanelFooter, PanelHeader, SegmentedControl, useToast } from './ui';

/** A few made-up rows of the Daily score sheet: it has every heading that takes a colour. */
const SAMPLE_GROUPS = ['Hunting', 'Trailing', 'Speed and drive', 'Endurance'];
const SAMPLE = {
  columns: ['Dog #', ...SAMPLE_GROUPS.flatMap(() => ['Day 1', 'Day 2', 'Total']), 'Grand total', 'Scratch'],
  columnGroups: SAMPLE_GROUPS.map((title, index) => ({ title, start: 1 + index * 3, span: 3 })),
  boldColumns: [13],
  data: [
    ['1', '10', '0', '10', '0', '5', '5', '455', '730', '1185', '45.5', '146', '191.5', '1391.5', ''],
    ['2', '0', '0', '0', '5', '0', '5', '580', '715', '1295', '58', '143', '201', '1501', ''],
    ['4', '0', '5', '5', '0', '0', '0', '305', '425', '730', '30.5', '85', '115.5', '850.5', 'Injured (2) 09:40'],
    ['13', '5', '5', '10', '0', '0', '0', '530', '850', '1380', '53', '170', '223', '1613', ''],
  ],
};

/**
 * One colour of the sheets: the palette to pick from, and a box for a colour of the club's own.
 * While the box holds something that is not a colour code the colour stays what it was, and
 * `onValid` says so, so the page does not save over a code that is half typed.
 */
function ColourRow({ name, label, description, value, onChange, onValid }) {
  const [text, setText] = useState(value);
  useEffect(() => {
    setText(value);
  }, [value]);
  const typed = (event) => {
    const next = event.target.value.trim();
    setText(next);
    if (isColor(next)) onChange(next.toLowerCase());
  };
  const pick = (colour) => {
    setText(colour);
    onChange(colour);
  };
  const invalid = !isColor(text);
  useEffect(() => {
    onValid(name, !invalid);
  }, [name, invalid, onValid]);
  return (
    <div className="grid gap-x-5 gap-y-2 px-5 py-3.5 md:grid-cols-[11rem_minmax(0,1fr)_8.5rem] md:items-center">
      <div>
        <p className="text-body font-medium text-ink">{label}</p>
        <p className="text-small text-ink-muted">{description}</p>
      </div>
      <div role="radiogroup" aria-label={`${label} colour`} className="flex flex-wrap gap-1.5">
        {PALETTE.map((colour) => {
          const selected = colour.value === value;
          return (
            <button
              key={colour.value}
              type="button"
              role="radio"
              aria-checked={selected}
              aria-label={colour.label}
              title={colour.label}
              onClick={() => pick(colour.value)}
              className={`h-8 w-8 rounded-md border text-tiny font-semibold ${selected ? 'border-ink ring-2 ring-brass-500 ring-offset-1' : 'border-line-strong'}`}
              style={{ backgroundColor: colour.value, color: textOn(colour.value) }}
            >
              {selected ? '✓' : ''}
            </button>
          );
        })}
      </div>
      <Field label={`${label} colour code`} error={invalid ? 'Like #1f4d3a.' : undefined}>
        {({ id, invalid: wrong }) => <Input id={id} invalid={wrong} value={text} onChange={typed} className="tabular" maxLength={7} spellCheck={false} />}
      </Field>
    </div>
  );
}

ColourRow.propTypes = {
  name: PropTypes.string.isRequired,
  label: PropTypes.string.isRequired,
  description: PropTypes.string.isRequired,
  value: PropTypes.string.isRequired,
  onChange: PropTypes.func.isRequired,
  onValid: PropTypes.func.isRequired,
};

/**
 * How every printed sheet looks: the size of the text and the colours of the headings. The club
 * sets it once; it is kept with the application, not with the hunt. The sample underneath is drawn
 * with the options as they stand on the page, before they are saved.
 */
function ReportOptions() {
  const navigate = useNavigate();
  const toast = useToast();
  const { hunt } = useHunt();
  const saved = useReportStyle();
  const [draft, setDraft] = useState(saved);
  const [touched, setTouched] = useState(false);
  const [saving, setSaving] = useState(false);
  // The colours whose box holds something that is not a colour code.
  const [unfinished, setUnfinished] = useState([]);
  const setValid = useCallback((name, valid) => {
    setUnfinished((current) => (current.includes(name) === !valid ? current : valid ? current.filter((other) => other !== name) : [...current, name]));
  }, []);

  // The saved options arrive a moment after the page: they fill the form unless it was already changed.
  useEffect(() => {
    if (!touched) setDraft(saved);
  }, [saved, touched]);

  const change = (patch) => {
    setTouched(true);
    setDraft((current) => ({ ...current, ...patch }));
  };

  const isUsual = Object.keys(DEFAULT_REPORT_STYLE).every((key) => draft[key] === DEFAULT_REPORT_STYLE[key]);

  const save = async () => {
    setSaving(true);
    const result = await ReportService.saveStyle(draft);
    setSaving(false);
    if (!result || !result.sheetColor) {
      toast.error(result?.message || 'The report options could not be saved.');
      return;
    }
    setReportStyle(result);
    toast.success('Report options saved. Every sheet prints with them from now on.');
    navigate('/reports');
  };

  return (
    <>
      <PageHeader
        backTo="/reports"
        backLabel="All reports"
        title="Report options"
        description="How every printed sheet looks: the size of the text and the colours of the headings. Kept with the application, so they stay when a new hunt is started."
      />

      <Panel className="mb-6">
        <PanelHeader title="Text" description="Every sheet is set in black. Sheets with many narrow columns, such as the Daily score sheet, are a step smaller than the others at every size." />
        <PanelBody className="flex flex-wrap items-center gap-x-5 gap-y-2">
          <SegmentedControl label="Text size" options={TEXT_SIZES} value={draft.textSize} onChange={(textSize) => change({ textSize })} />
          <p className="min-w-[16rem] flex-1 text-small text-ink-muted">
            Standard is a step larger than the sheets were before, so a long name takes a second line sooner; Smaller is the size they had. Larger suits sheets with
            few columns: on a wide sheet more names and headings take two lines.
          </p>
        </PanelBody>
        <div className="border-t border-line">
          <div className="px-5 pt-3.5">
            <p className="text-heading font-semibold text-ink">Colours</p>
            <p className="mt-0.5 text-small text-ink-muted">
              A heading is printed as a band of its colour, and the columns under it in a lighter shade. Pick a colour, or type the code of one of your own.
            </p>
          </div>
          <div className="divide-y divide-line">
            {STYLE_COLORS.map((colour) => (
              <ColourRow
                key={colour.key}
                name={colour.key}
                label={colour.label}
                description={colour.description}
                value={draft[colour.key]}
                onChange={(value) => change({ [colour.key]: value })}
                onValid={setValid}
              />
            ))}
          </div>
        </div>
        <PanelFooter className="justify-between">
          <Button icon={LuRotateCcw} onClick={() => change({ ...DEFAULT_REPORT_STYLE })} disabled={isUsual || saving} title="The text size and the colours the sheets have without any options">
            Usual look
          </Button>
          <div className="flex items-center gap-2">
            <Button variant="secondary" onClick={() => navigate('/reports')} disabled={saving}>
              Cancel
            </Button>
            <Button
              variant="primary"
              icon={LuSave}
              onClick={save}
              loading={saving}
              disabled={unfinished.length > 0}
              title={unfinished.length > 0 ? 'A colour code is not finished: six digits or letters a to f after the #, like #1f4d3a.' : undefined}
            >
              Save options
            </Button>
          </div>
        </PanelFooter>
      </Panel>

      <ReportGenerator
        hunt={hunt || undefined}
        title="Daily score sheet, sample"
        description="A sample with the options as they stand above, saved or not. The dogs and scores are made up. Print it to see the colours on paper."
        columns={SAMPLE.columns}
        columnGroups={SAMPLE.columnGroups}
        boldColumns={SAMPLE.boldColumns}
        data={SAMPLE.data}
        landscape
        blocks="cells"
        reportStyle={draft}
      />
    </>
  );
}

export default ReportOptions;
