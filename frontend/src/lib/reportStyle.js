/**
 * How the printed sheets look: the size of the type and the colours of the headings. The club sets
 * it once under Reports, Report options; the server keeps it beside the database
 * (Service/ReportStyleService.java), so it stays through a new hunt.
 *
 * Colours are worked out here and written onto the sheet as plain values, not as CSS functions:
 * the sheet is printed from its own HTML, in a browser and in the application window alike.
 */

/** The usual look. The server has the same values (ReportStyleService.defaults). */
export const DEFAULT_REPORT_STYLE = {
  textSize: 'STANDARD',
  sheetColor: '#1f4d3a',
  huntingColor: '#2e6b4f',
  trailingColor: '#8a5a12',
  speedAndDriveColor: '#1f4e79',
  enduranceColor: '#8e2e2e',
};

export const TEXT_SIZES = [
  { value: 'SMALLER', label: 'Smaller' },
  { value: 'STANDARD', label: 'Standard' },
  { value: 'LARGER', label: 'Larger' },
];

/** The colours of a sheet, in the order the options page lists them. */
export const STYLE_COLORS = [
  { key: 'sheetColor', label: 'Sheet', description: 'The band under the title, the column headings and every other group heading.' },
  { key: 'huntingColor', label: 'Hunting', description: 'The Hunting heading and its columns.' },
  { key: 'trailingColor', label: 'Trailing', description: 'The Trailing heading and its columns.' },
  { key: 'speedAndDriveColor', label: 'Speed and drive', description: 'The Speed and drive heading and its columns.' },
  { key: 'enduranceColor', label: 'Endurance', description: 'The Endurance heading and its columns.' },
];

/** Colours offered as one click: dark enough for a heading, and different enough to tell apart on paper. */
export const PALETTE = [
  { value: '#1f4d3a', label: 'Pine' },
  { value: '#2e6b4f', label: 'Green' },
  { value: '#3d6b1f', label: 'Olive' },
  { value: '#8a5a12', label: 'Brass' },
  { value: '#a5531b', label: 'Rust' },
  { value: '#8e2e2e', label: 'Red' },
  { value: '#7a2e5c', label: 'Plum' },
  { value: '#4b3b8f', label: 'Violet' },
  { value: '#1f4e79', label: 'Blue' },
  { value: '#1b6b78', label: 'Teal' },
  { value: '#4a4f57', label: 'Grey' },
  { value: '#111111', label: 'Black' },
];

const HEX = /^#[0-9a-f]{6}$/i;

/** Whether a text is a colour as the options keep it: "#" and six hex digits. */
export function isColor(value) {
  return typeof value === 'string' && HEX.test(value.trim());
}

/** A style with every value in place: what was given where it is valid, the usual look elsewhere. */
export function completeStyle(style) {
  const complete = { ...DEFAULT_REPORT_STYLE };
  if (!style || typeof style !== 'object') return complete;
  if (TEXT_SIZES.some((size) => size.value === style.textSize)) complete.textSize = style.textSize;
  STYLE_COLORS.forEach(({ key }) => {
    if (isColor(style[key])) complete[key] = style[key].trim().toLowerCase();
  });
  return complete;
}

const channels = (hex) => [1, 3, 5].map((start) => parseInt(hex.slice(start, start + 2), 16));
const toHex = (values) => `#${values.map((value) => Math.round(Math.min(255, Math.max(0, value))).toString(16).padStart(2, '0')).join('')}`;

/** A colour mixed with white: `amount` 0 is the colour itself, 1 is white. */
export function tint(hex, amount) {
  if (!isColor(hex)) return '#ffffff';
  return toHex(channels(hex).map((value) => value + (255 - value) * amount));
}

/** Black or white, whichever reads better on the colour (WCAG relative luminance). */
export function textOn(hex) {
  if (!isColor(hex)) return '#000000';
  const [r, g, b] = channels(hex).map((value) => {
    const share = value / 255;
    return share <= 0.03928 ? share / 12.92 : ((share + 0.055) / 1.055) ** 2.4;
  });
  const luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b;
  // The contrast with white is (1.05) / (L + 0.05), with black (L + 0.05) / 0.05.
  return 1.05 / (luminance + 0.05) >= (luminance + 0.05) / 0.05 ? '#ffffff' : '#000000';
}

/** The group headings that have a colour of their own, by the title the sheet prints. */
const GROUP_COLORS = {
  hunting: 'huntingColor',
  trailing: 'trailingColor',
  'speed and drive': 'speedAndDriveColor',
  endurance: 'enduranceColor',
};

/** The colour of a group heading: its own for the four score groups, the sheet's for any other. */
export function groupColor(style, title) {
  const key = GROUP_COLORS[String(title || '').trim().toLowerCase()];
  return (key && style[key]) || style.sheetColor;
}

/**
 * Type sizes in pixels for a sheet: `table` for the cells and headings of a table, `title` for the
 * sheet's title. A compact sheet (many narrow columns) is set a step smaller.
 */
export function typeSizes(style, compact = false) {
  const step = { SMALLER: -1, STANDARD: 0, LARGER: 1 }[style.textSize] ?? 0;
  return { table: (compact ? 12 : 14) + step, facts: 14 + step, title: 24 + step };
}
