import PropTypes from 'prop-types';
import { useEffect, useRef, useState } from 'react';
import { LuPrinter } from 'react-icons/lu';
import { useReactToPrint } from 'react-to-print';
import { useReportStyle } from '../hooks/useReportStyle';
import { huntLocation } from '../lib/hunt';
import { DEFAULT_REPORT_STYLE, groupColor, textOn, tint, typeSizes } from '../lib/reportStyle';
import DogService from '../services/DogService';
import { Button, EmptyState, Panel, PanelHeader } from './ui';

const isNumeric = (value) => value === '' || value === null || value === undefined || !Number.isNaN(Number(value));

/** The line around a block, and the lighter rule under a row of a sheet without blocks. */
const BLOCK_LINE = '#4d5a52';
const ROW_RULE = '#a9b9af';
/** How much white goes into a heading colour for the cells under a group heading and for plain column headings. */
const HEADING_TINT = 0.82;

const styleShape = PropTypes.shape({
  textSize: PropTypes.string,
  sheetColor: PropTypes.string,
  huntingColor: PropTypes.string,
  trailingColor: PropTypes.string,
  speedAndDriveColor: PropTypes.string,
  enduranceColor: PropTypes.string,
});

/**
 * One table of a printed sheet. The header repeats on every printed page and rows never split.
 * `columnGroups` ({ title, start, span }) put a group heading over a run of columns: a band in the
 * group's colour (Hunting, Trailing, Speed and drive and Endurance each have their own, see
 * lib/reportStyle.js), with the columns under it in a tint of that colour. `compact` is for wide
 * sheets with many narrow number columns: a step smaller and tighter cells.
 *
 * `blocks` sets the text in blocks, as on the sheets the hunts print by hand: "cells" draws a box
 * around every cell (the Daily score sheet), "first" boxes the first column only (the place on
 * Grand total points, the award under it).
 */
export function SheetTable({ columns, columnGroups = [], boldColumns = [], data, compact = false, blocks, reportStyle = DEFAULT_REPORT_STYLE }) {
  const numericColumn = (index) => data.length > 0 && data.every((row) => isNumeric(row[index]));
  const groupAt = (index) => columnGroups.find((group) => index >= group.start && index < group.start + group.span);
  const startsGroup = (index) => columnGroups.some((group) => group.start === index);
  const endsGroup = (index) => columnGroups.some((group) => group.start + group.span === index);
  const ruled = (index) => index > 0 && (startsGroup(index) || endsGroup(index));
  const bold = (index) => boldColumns.includes(index);
  const grouped = columnGroups.length > 0;
  const everyCell = blocks === 'cells';
  const firstOnly = blocks === 'first';
  // The type is a step larger and heavier than it was before 2026-12-23, so the cells are a little
  // closer together: a sheet keeps about the rows to a page and the names to a line that it had.
  const headPad = compact ? 'px-1 py-1' : 'px-1.5 py-1.5';
  const cellPad = compact ? 'px-1 py-0.5' : 'px-1.5 py-1';
  const sizes = typeSizes(reportStyle, compact);
  // A short heading ("Dog #", "Day 1") stays on one line when the page is narrower than the table
  // would like; the long ones may break. Not on a compact sheet, whose many columns need every way
  // to give.
  const oneLine = (column) => (!compact && typeof column === 'string' && column.length <= 6 ? 'whitespace-nowrap' : '');

  // A heading is a block of colour. In a sheet of blocks it has the line of the blocks around it;
  // otherwise a white gap keeps two headings apart.
  const headEdge = everyCell ? { border: `1px solid ${BLOCK_LINE}` } : { borderLeft: '1px solid #ffffff', borderRight: '1px solid #ffffff' };
  const bandStyle = (title) => {
    const color = groupColor(reportStyle, title);
    return { ...headEdge, backgroundColor: color, color: textOn(color) };
  };
  const labelStyle = (index) => {
    const group = groupAt(index);
    const color = group ? groupColor(reportStyle, group.title) : reportStyle.sheetColor;
    return { ...headEdge, backgroundColor: tint(color, HEADING_TINT), color: '#000000', ...(everyCell ? {} : { borderBottom: `2px solid ${color}` }) };
  };
  const cellStyle = (index) =>
    everyCell ? { border: `1px solid ${BLOCK_LINE}` } : { borderBottom: `1px solid ${ROW_RULE}`, ...(ruled(index) ? { borderLeft: `1px solid ${ROW_RULE}` } : {}) };

  return (
    <table className="report-table w-full border-collapse leading-snug text-black" style={{ fontSize: `${sizes.table}px` }} data-blocks={blocks || undefined}>
      <thead>
        <tr>
          {columns.map((column, index) => {
            const group = groupAt(index);
            if (group && group.start !== index) return null;
            if (group) {
              return (
                <th key={index} colSpan={group.span} className={`${headPad} text-center font-semibold`} style={bandStyle(group.title)} data-group={group.title}>
                  {group.title}
                </th>
              );
            }
            return (
              <th
                key={index}
                rowSpan={grouped ? 2 : 1}
                className={`${headPad} font-semibold ${numericColumn(index) ? 'text-right' : 'text-left'} ${grouped ? 'align-bottom' : ''} ${oneLine(column)}`}
                style={labelStyle(index)}
              >
                {column}
              </th>
            );
          })}
        </tr>
        {grouped && (
          <tr>
            {columns.map((column, index) =>
              groupAt(index) ? (
                <th key={index} className={`${headPad} font-semibold ${numericColumn(index) ? 'text-right' : 'text-left'} ${oneLine(column)}`} style={labelStyle(index)}>
                  {column}
                </th>
              ) : null,
            )}
          </tr>
        )}
      </thead>
      <tbody>
        {data.map((row, rowIndex) => (
          <tr key={rowIndex} className={!everyCell && rowIndex % 2 === 1 ? 'bg-sunken' : ''}>
            {row.map((cell, cellIndex) => (
              <td
                key={cellIndex}
                className={`${cellPad} ${numericColumn(cellIndex) ? 'text-right tabular' : 'text-left'} ${bold(cellIndex) ? 'font-bold' : 'font-medium'}`}
                style={cellStyle(cellIndex)}
              >
                {firstOnly && cellIndex === 0 && cell !== '' && cell !== null && cell !== undefined ? (
                  <span className="report-box inline-block min-w-[2.6em] border border-black px-1.5 py-px text-center align-middle font-semibold leading-[1.15]">{cell}</span>
                ) : (
                  cell
                )}
              </td>
            ))}
          </tr>
        ))}
      </tbody>
    </table>
  );
}

const groupShape = PropTypes.shape({ title: PropTypes.string, start: PropTypes.number, span: PropTypes.number });
const blocksShape = PropTypes.oneOf(['cells', 'first']);

SheetTable.propTypes = {
  columns: PropTypes.arrayOf(PropTypes.node).isRequired,
  columnGroups: PropTypes.arrayOf(groupShape),
  boldColumns: PropTypes.arrayOf(PropTypes.number),
  data: PropTypes.arrayOf(PropTypes.array).isRequired,
  compact: PropTypes.bool,
  blocks: blocksShape,
  reportStyle: styleShape,
};

/** Label and value pairs printed above the tables (the hunt summary's front-page facts). */
function FactGrid({ facts, fontSize }) {
  return (
    <dl className="report-facts mb-5 grid grid-cols-2 gap-x-8 gap-y-1.5 text-black sm:grid-cols-3" style={{ fontSize: `${fontSize}px` }}>
      {facts.map((fact) => (
        <div key={fact.label} className="flex flex-col pb-1" style={{ borderBottom: `1px solid ${ROW_RULE}` }}>
          <dt className="text-[0.9em] font-medium text-ink">{fact.label}</dt>
          <dd className="font-semibold tabular">{fact.value === '' || fact.value === null || fact.value === undefined ? '—' : fact.value}</dd>
        </div>
      ))}
    </dl>
  );
}

FactGrid.propTypes = {
  facts: PropTypes.arrayOf(PropTypes.shape({ label: PropTypes.string.isRequired, value: PropTypes.node })).isRequired,
  fontSize: PropTypes.number.isRequired,
};

/**
 * The printable sheet. A report is one table (columns + data), several titled sections, or a table
 * followed by sections (the placings, then the special awards and the judges), optionally preceded
 * by a grid of facts. A section is a table or, with `items`, a plain list in columns.
 *
 * Under the title the hunt is named in a band of blocks: a label over its value for the hunt, its
 * dates and place and, on the sheet of one day, the day and its start time. `officials` adds the
 * President and Master of Hounds. `landscape` turns the page sideways; `compact` sets the tables a
 * step smaller, for a sheet with many narrow columns (it follows `landscape` unless it is given);
 * `blocks` puts the text of the tables in blocks (see SheetTable). See the print rules in index.css.
 *
 * The size of the type and the colours are the club's report options (hooks/useReportStyle.js);
 * `reportStyle` overrides them, for the preview on the options page.
 */
function ReportGenerator({
  hunt,
  day,
  title,
  columns = [],
  columnGroups,
  boldColumns,
  data = [],
  facts,
  sections,
  options,
  actions,
  description,
  officials = false,
  landscape = false,
  compact,
  blocks,
  reportStyle,
}) {
  const smallType = compact ?? landscape;
  const savedStyle = useReportStyle();
  const look = reportStyle || savedStyle;
  const sizes = typeSizes(look, smallType);
  const contentRef = useRef(null);
  const [startTime, setStartTime] = useState('');

  useEffect(() => {
    if (!day) return;
    DogService.getStartTime(day).then((result) => setStartTime(result instanceof Error ? 'not set' : result || 'not set'));
  }, [day]);

  const printInBrowser = useReactToPrint({ contentRef, documentTitle: title, pageStyle: landscape ? '@page { size: landscape; }' : undefined });

  // Inside the JavaFX window there is no window.print(); the window prints the sheet itself from
  // its HTML and the page's stylesheets (see Desktop/JavaFxWindow.Bridge), and turns the page when
  // the sheet says data-orientation="landscape". Browsers print the iframe that react-to-print builds.
  const print = () => {
    const bridge = window.trackhoundsWindow;
    if (bridge && typeof bridge.print === 'function' && contentRef.current) {
      const links = Array.from(document.styleSheets)
        .map((sheet) => sheet.href)
        .filter(Boolean)
        .map((href) => new URL(href, window.location.href).href);
      const inline = Array.from(document.querySelectorAll('style'))
        .map((style) => style.textContent || '')
        .join('\n');
      bridge.print(title, contentRef.current.outerHTML, links.join('\n'), inline);
      return;
    }
    printInBrowser();
  };

  const hasSections = Array.isArray(sections) && sections.length > 0;
  const hasFacts = Array.isArray(facts) && facts.length > 0;
  const hasTable = data.length > 0;
  const empty = !hasFacts && !hasSections && !hasTable;
  const location = huntLocation(hunt);
  const band = [
    { label: 'Hunt', value: hunt?.title || 'not set' },
    hunt?.dates && { label: 'Dates', value: hunt.dates },
    location && { label: 'Location', value: location },
    officials && hunt?.president && { label: 'President', value: hunt.president },
    officials && hunt?.masterOfHounds && { label: 'Master of Hounds', value: hunt.masterOfHounds },
    day && { label: 'Day', value: day },
    day && { label: 'Start time', value: startTime, tabular: true },
  ].filter(Boolean);

  return (
    <Panel>
      <PanelHeader
        title={title}
        description={description || (options ? undefined : landscape ? 'Preview of the printed sheet. It prints on a page turned sideways (landscape).' : 'Preview of the printed sheet')}
        actions={
          <>
            {actions}
            <Button variant="primary" icon={LuPrinter} onClick={print} disabled={empty}>
              Print
            </Button>
          </>
        }
      />
      {options && <div className="border-b border-line bg-sunken px-5 py-3">{options}</div>}

      <div className="overflow-x-auto p-5 print:p-0">
        <div
          ref={contentRef}
          data-orientation={landscape ? 'landscape' : undefined}
          className={`report-sheet mx-auto bg-white text-black print:max-w-none ${landscape ? 'max-w-[1320px]' : 'max-w-[1000px]'}`}
        >
          <div className="report-sheet__header">
            <div className="mb-4">
              <h2 className="font-serif font-semibold leading-tight text-black" style={{ fontSize: `${sizes.title}px` }}>
                {title}
              </h2>
              <dl
                className="report-band mt-2 flex flex-wrap gap-x-7 gap-y-1.5 px-3 py-2"
                style={{ borderTop: `3px solid ${look.sheetColor}`, backgroundColor: tint(look.sheetColor, 0.9), fontSize: `${sizes.facts}px` }}
              >
                {band.map((fact) => (
                  <div key={fact.label} className="report-band__fact">
                    <dt className="text-[0.82em] font-semibold leading-tight text-ink">{fact.label}</dt>
                    <dd className={`font-semibold leading-snug text-black ${fact.tabular ? 'tabular' : ''}`}>{fact.value}</dd>
                  </div>
                ))}
              </dl>
            </div>
          </div>
          <div className="report-sheet__body">
            {empty ? (
              <EmptyState compact title="Nothing to print yet" description="This report has no rows for the current selection." />
            ) : (
              <>
                {hasFacts && <FactGrid facts={facts} fontSize={sizes.facts} />}
                {hasTable && (
                  <div className={hasSections ? 'mb-5' : ''}>
                    <SheetTable columns={columns} columnGroups={columnGroups} boldColumns={boldColumns} data={data} compact={smallType} blocks={blocks} reportStyle={look} />
                  </div>
                )}
                {hasSections &&
                  sections.map((section) => {
                    const items = Array.isArray(section.items) ? section.items : null;
                    const rows = Array.isArray(section.data) ? section.data : [];
                    return (
                      <section key={section.title} className="report-section mb-5 last:mb-0">
                        <h3 className="mb-1.5 font-serif font-semibold text-black" style={{ fontSize: `${sizes.facts + 3}px` }}>
                          {section.title}
                        </h3>
                        {items ? (
                          items.length === 0 ? (
                            <p className="font-medium text-ink" style={{ fontSize: `${sizes.table}px` }}>
                              {section.emptyText || 'None.'}
                            </p>
                          ) : (
                            <ul className="grid grid-cols-2 gap-x-8 gap-y-1 font-medium text-black sm:grid-cols-3" style={{ fontSize: `${sizes.table}px` }}>
                              {items.map((item, index) => (
                                <li key={index} className="pb-1 tabular" style={{ borderBottom: `1px solid ${ROW_RULE}` }}>
                                  {item}
                                </li>
                              ))}
                            </ul>
                          )
                        ) : rows.length === 0 ? (
                          <p className="font-medium text-ink" style={{ fontSize: `${sizes.table}px` }}>
                            {section.emptyText || 'None.'}
                          </p>
                        ) : (
                          <SheetTable
                            columns={section.columns}
                            columnGroups={section.columnGroups}
                            boldColumns={section.boldColumns}
                            data={rows}
                            compact={smallType}
                            blocks={blocks}
                            reportStyle={look}
                          />
                        )}
                      </section>
                    );
                  })}
              </>
            )}
          </div>
        </div>
      </div>
    </Panel>
  );
}

const sectionShape = PropTypes.shape({
  title: PropTypes.string.isRequired,
  columns: PropTypes.arrayOf(PropTypes.node),
  columnGroups: PropTypes.arrayOf(groupShape),
  boldColumns: PropTypes.arrayOf(PropTypes.number),
  data: PropTypes.arrayOf(PropTypes.array),
  items: PropTypes.arrayOf(PropTypes.node),
  emptyText: PropTypes.string,
});

ReportGenerator.propTypes = {
  hunt: PropTypes.shape({
    title: PropTypes.string,
    dates: PropTypes.string,
    city: PropTypes.string,
    state: PropTypes.string,
    president: PropTypes.string,
    masterOfHounds: PropTypes.string,
  }),
  day: PropTypes.number,
  title: PropTypes.string.isRequired,
  description: PropTypes.node,
  columns: PropTypes.arrayOf(PropTypes.node),
  columnGroups: PropTypes.arrayOf(groupShape),
  boldColumns: PropTypes.arrayOf(PropTypes.number),
  data: PropTypes.arrayOf(PropTypes.array),
  facts: PropTypes.arrayOf(PropTypes.shape({ label: PropTypes.string.isRequired, value: PropTypes.node })),
  sections: PropTypes.arrayOf(sectionShape),
  options: PropTypes.node,
  actions: PropTypes.node,
  officials: PropTypes.bool,
  landscape: PropTypes.bool,
  compact: PropTypes.bool,
  blocks: blocksShape,
  reportStyle: styleShape,
};

export default ReportGenerator;
