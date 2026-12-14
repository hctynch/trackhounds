import ReportService from '../services/ReportService';
import { ONE_DAY_OPTION_MARK } from '../components/Reports/format';
import { STAKE_LABELS } from '../components/ui/Badge';
import { formatTime } from './time';

/**
 * Report definitions: what a sheet is made of, without code. A definition names a dataset (the
 * rows), the columns in print order, the filters (fixed, or "ask" when the sheet is opened), a sort
 * and a title template. Built-in sheets and saved custom sheets share this shape and this runner.
 */

export const DATASETS = [
  { value: 'dogs', label: 'Dogs', description: 'One row per registered dog, ranked overall or for one day.' },
  { value: 'scores', label: 'Scores', description: 'One row per dog placing in a cross.' },
  { value: 'categoryScores', label: 'Hunting and trailing', description: 'One row per hunting or trailing score given to a dog.' },
  { value: 'scratches', label: 'Scratches', description: 'One row per scratch.' },
  { value: 'judges', label: 'Judges', description: 'One row per judge with what they recorded.' },
  { value: 'awards', label: 'Special awards', description: 'One row per award given to a dog, such as Best Mouth.' },
  { value: 'unregistered', label: 'Unregistered dogs in crosses', description: 'One row per dog number that was skipped in a cross because it is not registered, judge by judge.' },
];

export const ASK = 'ask';

export const DEFAULT_ANSWERS = { day: 1, stake: 'ALL', limit: 10, dogNumber: '', judgeNumber: '' };

/**
 * What the asked controls of a sheet show when it is opened: the usual answers, "all days" where
 * the sheet offers it, and the sheet's own `defaults` (Grand total points starts at 40 dogs).
 */
export function initialAnswers(definition) {
  return { ...DEFAULT_ANSWERS, ...(definition?.filters?.dayAllowAll ? { day: 'all' } : {}), ...(definition?.defaults || {}) };
}

/** The filters a dataset understands. */
export function filtersFor(dataset) {
  return {
    day: dataset !== 'awards',
    // A number without a dog has no stake to choose by.
    stake: dataset !== 'unregistered',
    limit: true,
    dogNumber: dataset === 'scores' || dataset === 'categoryScores' || dataset === 'unregistered',
    judgeNumber: dataset === 'scores' || dataset === 'categoryScores' || dataset === 'scratches' || dataset === 'unregistered',
    includeScratched: dataset === 'dogs',
    scoredOnly: dataset === 'dogs',
    splitByStake: dataset !== 'judges' && dataset !== 'awards' && dataset !== 'unregistered',
  };
}

export function emptyDefinition() {
  return {
    name: '',
    description: '',
    dataset: 'dogs',
    columns: [{ key: 'place' }, { key: 'number' }, { key: 'name' }, { key: 'total' }],
    filters: { day: null, stake: ASK, limit: ASK, dogNumber: null, judgeNumber: null, includeScratched: true, scoredOnly: true, splitByStake: false, dayAllowAll: false },
    sort: { key: 'rank', direction: 'asc' },
    title: '{name}, {stake}',
  };
}

/** The filter questions a definition asks when it is opened. */
export function askedFilters(definition) {
  const filters = definition.filters || {};
  const allowed = filtersFor(definition.dataset);
  return ['day', 'stake', 'limit', 'dogNumber', 'judgeNumber'].filter((key) => allowed[key] && filters[key] === ASK);
}

/** Stable id from a name, for saving. */
export function slugify(name) {
  const slug = String(name || '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/(^-|-$)/g, '')
    .slice(0, 60);
  return slug || 'report';
}

const stakeWords = (stake) => (stake === 'ALL_AGE' ? 'all age' : stake === 'DERBY' ? 'derby' : 'all dogs');

/** Fill the placeholders of a title template. */
export function formatTitle(template, values) {
  const map = {
    name: values.name || '',
    hunt: values.hunt || '',
    day: values.day ? `day ${values.day}` : 'all days',
    dayNumber: values.day ? String(values.day) : '',
    stake: stakeWords(values.stake),
    limit: values.limit ? String(values.limit) : '',
    // "top 40", or nothing when every dog is listed, so a title reads well either way.
    top: values.limit ? `top ${values.limit}` : '',
    dogNumber: values.dogNumber || '',
    judgeNumber: values.judgeNumber || '',
  };
  const text = String(template || '{name}').replace(/\{(\w+)\}/g, (match, key) => (key in map ? map[key] : match));
  const cleaned = text.replace(/,\s*(,|$)/g, '$1').replace(/,\s*(,|$)/g, '$1').replace(/\s+,/g, ',').replace(/\s{2,}/g, ' ').trim().replace(/,$/, '');
  return cleaned.charAt(0).toUpperCase() + cleaned.slice(1);
}

/** The values the run uses: fixed filters, or the answers for the asked ones. */
export function resolveFilters(definition, answers = {}) {
  const filters = definition.filters || {};
  const allowed = filtersFor(definition.dataset);
  const pick = (key, fallback) => {
    if (!allowed[key]) return null;
    const value = filters[key];
    if (value === ASK) {
      const answer = answers[key];
      return answer === undefined || answer === null || answer === '' ? fallback : answer;
    }
    return value === undefined ? null : value;
  };
  const rawDay = pick('day', filters.dayAllowAll ? 'all' : DEFAULT_ANSWERS.day);
  const day = rawDay === 'all' || rawDay === null || rawDay === '' ? null : Number(rawDay);
  // The number of rows: fixed by the sheet, or asked. An asked number left empty means every row;
  // before anything is typed it is the sheet's own default (40 for Grand total points) or 10.
  let rawLimit = allowed.limit ? filters.limit : null;
  if (rawLimit === ASK) rawLimit = answers.limit === undefined ? (definition.defaults?.limit ?? DEFAULT_ANSWERS.limit) : answers.limit;
  const limit = rawLimit === null || rawLimit === undefined || rawLimit === '' ? null : Math.max(1, Number(rawLimit) || 1);
  return {
    day: Number.isFinite(day) && day > 0 ? day : null,
    stake: pick('stake', DEFAULT_ANSWERS.stake) || 'ALL',
    limit,
    dogNumber: String(pick('dogNumber', DEFAULT_ANSWERS.dogNumber) || '').trim(),
    judgeNumber: String(pick('judgeNumber', DEFAULT_ANSWERS.judgeNumber) || '').trim(),
    includeScratched: allowed.includeScratched ? filters.includeScratched !== false : true,
    scoredOnly: allowed.scoredOnly ? Boolean(filters.scoredOnly) : false,
    splitByStake: allowed.splitByStake ? Boolean(filters.splitByStake) : false,
  };
}

/** Expand wildcard column keys ("sdDay*") against a dataset's catalogue and drop unknown keys. */
export function expandColumns(definitionColumns, catalogue, { dual, stake }) {
  const known = new Map(catalogue.map((column) => [column.key, column]));
  const result = [];
  (definitionColumns || []).forEach((column) => {
    if (column.auto && !(dual && stake === 'ALL')) return;
    if (column.key.endsWith('*')) {
      const prefix = column.key.slice(0, -1);
      catalogue.filter((entry) => entry.key.startsWith(prefix) && /^\d+$/.test(entry.key.slice(prefix.length))).forEach((entry) => result.push({ ...entry, label: entry.label }));
      return;
    }
    const entry = known.get(column.key);
    if (!entry) return;
    // A sheet can move a column under a heading of its own ("Total" under "Speed and drive").
    result.push({ ...entry, label: column.label || entry.label, group: column.group ?? entry.group, bold: Boolean(column.bold), whenFilled: Boolean(column.whenFilled) });
  });
  return result;
}

const isBlank = (value) => value === null || value === undefined || value === '' || value === false;

/**
 * Drop the columns marked `whenFilled` that have nothing in any of the rows being printed, such as
 * Awards on the standings before any award has been given. The sheet then looks as if the column
 * had never been asked for.
 */
export function dropEmptyColumns(columns, rows) {
  return columns.filter((column) => !column.whenFilled || rows.some((row) => !isBlank(row[column.key])));
}

const formatValue = (column, value) => {
  if (value === null || value === undefined) return '';
  if (typeof value === 'boolean') return value ? 'Yes' : '';
  if (column.key === 'stake') return STAKE_LABELS[value] || String(value);
  // The server sends "07:10:00"; a sheet reads 07:10, as the pages do.
  if (column.key === 'time') return formatTime(value);
  return String(value);
};

/**
 * Rows to printable cells. A dog entered as a One Day Option and a scratched dog are marked on the
 * name, or on the number without a name: "Belle (One Day Option)". A sheet with a One Day Option
 * column, or a Scratch column, says it there instead.
 */
function toCells(rows, columns) {
  const nameIndex = columns.findIndex((column) => column.key === 'name' || column.key === 'dogName');
  const numberIndex = columns.findIndex((column) => column.key === 'number' || column.key === 'dogNumber');
  const dogIndex = nameIndex >= 0 ? nameIndex : numberIndex;
  const optionIndex = columns.some((column) => column.key === 'oneDayOption') ? -1 : dogIndex;
  const scratchIndex = columns.some((column) => column.key === 'scratch') ? -1 : dogIndex;
  return rows.map((row) => {
    const cells = columns.map((column) => formatValue(column, row[column.key]));
    if (row.oneDayOption && optionIndex >= 0) cells[optionIndex] = `${cells[optionIndex]} ${ONE_DAY_OPTION_MARK}`.trim();
    if (row.scratched && scratchIndex >= 0) cells[scratchIndex] = `${cells[scratchIndex]} (scratched)`.trim();
    return cells;
  });
}

function sortRows(rows, sort, catalogue) {
  if (!sort || !sort.key || sort.key === 'rank') return rows;
  const column = catalogue.find((entry) => entry.key === sort.key);
  if (!column) return rows;
  const direction = sort.direction === 'desc' ? -1 : 1;
  const compare = (a, b) => {
    const x = a[sort.key];
    const y = b[sort.key];
    if (x === y) return 0;
    if (x === null || x === undefined) return 1;
    if (y === null || y === undefined) return -1;
    if (column.numeric || (column.key === 'number' && /^\d+$/.test(String(x)) && /^\d+$/.test(String(y)))) {
      const nx = Number(x);
      const ny = Number(y);
      if (nx !== ny) return (nx - ny) * direction;
      return (String(x).length - String(y).length) * direction;
    }
    return String(x).localeCompare(String(y), undefined, { numeric: true }) * direction;
  };
  return [...rows].sort(compare);
}

/** Consecutive columns with the same group become one header group; a group of one column is not worth a heading. */
export function groupsOf(columns) {
  const groups = [];
  columns.forEach((column, index) => {
    const last = groups[groups.length - 1];
    if (column.group && last && last.title === column.group && last.start + last.span === index) {
      last.span += 1;
    } else if (column.group) {
      groups.push({ title: column.group, start: index, span: 1 });
    }
  });
  return groups.filter((group) => group.span > 1);
}

async function runOnce(definition, filters, stake) {
  const params = {
    day: filters.day,
    stake: stake === 'ALL' ? null : stake,
    dog: filters.dogNumber || null,
    judge: filters.judgeNumber || null,
  };
  const dataset = await ReportService.getDataset(definition.dataset, params);
  if (!dataset || !Array.isArray(dataset.rows)) throw new Error(dataset?.message || 'The rows could not be loaded.');
  const catalogue = dataset.columns || [];
  let rows = dataset.rows;
  if (!filters.includeScratched) rows = rows.filter((row) => !row.scratched);
  if (filters.scoredOnly && definition.dataset === 'dogs') rows = rows.filter((row) => row.place !== null && row.place !== undefined);
  rows = sortRows(rows, definition.sort, catalogue);
  if (filters.limit) rows = rows.slice(0, filters.limit);
  const columns = dropEmptyColumns(expandColumns(definition.columns, catalogue, { dual: dataset.dual, stake }), rows);
  // A sheet about one dog that has no column for the dog ("Scores for one dog") names it in its
  // title only, so that is where a One Day Option dog is marked.
  const printsDog = columns.some((column) => ['name', 'dogName', 'number', 'dogNumber', 'oneDayOption'].includes(column.key));
  return {
    markedDog: !printsDog && Boolean(filters.dogNumber) && rows.length > 0 && rows.every((row) => row.oneDayOption),
    dual: Boolean(dataset.dual),
    columns: columns.map((column) => column.label),
    columnGroups: groupsOf(columns),
    boldColumns: columns.map((column, index) => (column.bold ? index : -1)).filter((index) => index >= 0),
    data: toCells(rows, columns),
  };
}

/**
 * What a sheet prints under its table when it asks for it: the special awards with their dogs
 * (`appendAwards`) and the judges of the hunt (`appendJudges`), as on the hunt's Grand total
 * points sheet.
 */
async function appendixSections(definition, filters, dual) {
  const sections = [];
  if (definition.appendAwards) {
    const awards = await ReportService.getDataset('awards', { stake: filters.stake === 'ALL' ? null : filters.stake });
    const rows = Array.isArray(awards?.rows) ? awards.rows : [];
    const withStake = dual && filters.stake === 'ALL';
    const withTown = rows.some((row) => row.ownerLocation);
    // As on the sheet above: the registration number is printed once a dog has one.
    const withRegistration = rows.some((row) => row.registrationNumber);
    sections.push({
      title: 'Special awards',
      columns: ['Award', 'Dog #', 'Name', ...(withRegistration ? ['Reg. no.'] : []), ...(withStake ? ['Stake'] : []), 'Sire', 'Dam', 'Owner', ...(withTown ? ['Owner town, state'] : [])],
      data: rows.map((row) => [
        row.title || '',
        String(row.dogNumber ?? ''),
[row.dogName || '', row.oneDayOption ? ONE_DAY_OPTION_MARK : '', row.scratched ? '(scratched)' : ''].filter(Boolean).join(' '),
        ...(withRegistration ? [row.registrationNumber || ''] : []),
        ...(withStake ? [STAKE_LABELS[row.stake] || ''] : []),
        row.sire || '',
        row.dam || '',
        row.owner || '',
        ...(withTown ? [row.ownerLocation || ''] : []),
      ]),
      emptyText: 'No special award has been entered.',
    });
  }
  if (definition.appendJudges) {
    const judges = await ReportService.getDataset('judges', {});
    const rows = Array.isArray(judges?.rows) ? judges.rows : [];
    sections.push({
      title: 'Judges',
      items: rows.map((row) => `${row.number}  ${row.name || ''}`.trim()),
      emptyText: 'No judges are registered.',
    });
  }
  return sections;
}

/**
 * Run a definition with the answers to its questions. Returns what ReportGenerator renders:
 * a title with one table or one section per stake, and the sections the sheet appends.
 */
export async function runDefinition(definition, answers = {}, hunt = null) {
  const filters = resolveFilters(definition, answers);
  // A sheet that asks for a dog or a judge prints nothing until the number is typed.
  const asked = askedFilters(definition);
  if ((asked.includes('dogNumber') && !filters.dogNumber) || (asked.includes('judgeNumber') && !filters.judgeNumber)) {
    return { title: formatTitle(definition.title, { ...filters, name: definition.name, hunt: hunt?.title }), day: filters.day, columns: [], data: [] };
  }
  const titleValues = { ...filters, name: definition.name, hunt: hunt?.title };
  const withMark = (values, marked) => (marked ? { ...values, dogNumber: `${values.dogNumber} ${ONE_DAY_OPTION_MARK}` } : values);
  const dual = hunt?.stake === 'DUAL';
  if (filters.splitByStake && dual && filters.stake === 'ALL') {
    const [allAge, derby] = await Promise.all([runOnce(definition, filters, 'ALL_AGE'), runOnce(definition, filters, 'DERBY')]);
    const appendix = allAge.data.length + derby.data.length > 0 ? await appendixSections(definition, filters, dual) : [];
    return {
      title: formatTitle(definition.title, withMark({ ...titleValues, stake: 'ALL' }, allAge.markedDog || derby.markedDog)),
      day: filters.day,
      sections: [
        { title: 'All age', columns: allAge.columns, columnGroups: allAge.columnGroups, boldColumns: allAge.boldColumns, data: allAge.data, emptyText: 'No all age rows.' },
        { title: 'Derby', columns: derby.columns, columnGroups: derby.columnGroups, boldColumns: derby.boldColumns, data: derby.data, emptyText: 'No derby rows.' },
        ...appendix,
      ],
      data: [],
    };
  }
  const { markedDog, ...result } = await runOnce(definition, filters, filters.stake);
  // Nothing is appended to an empty sheet: it shows "nothing to print yet" as a whole.
  const appendix = result.data.length > 0 ? await appendixSections(definition, filters, dual) : [];
  return { title: formatTitle(definition.title, withMark(titleValues, markedDog)), day: filters.day, ...result, ...(appendix.length > 0 ? { sections: appendix } : {}) };
}
