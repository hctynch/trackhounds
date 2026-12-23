import { useEffect, useState } from 'react';
import { DEFAULT_REPORT_STYLE, completeStyle } from '../lib/reportStyle';
import ReportService from '../services/ReportService';

/**
 * The look of the printed sheets, loaded from the server once and shared by every sheet on the
 * page. Until it has arrived, and when the server cannot be reached, the sheets have their usual
 * look.
 */
let current = null;
let loading = null;
const listeners = new Set();

/** Use a style from now on (after saving the report options) and tell every open sheet. */
export function setReportStyle(style) {
  current = completeStyle(style);
  listeners.forEach((listener) => listener(current));
}

function load() {
  if (current || loading) return;
  loading = ReportService.getStyle()
    .then((style) => {
      // An error answer has a message and no colours.
      if (style && style.sheetColor) setReportStyle(style);
    })
    .finally(() => {
      loading = null;
    });
}

export function useReportStyle() {
  const [style, setStyle] = useState(current || DEFAULT_REPORT_STYLE);
  useEffect(() => {
    listeners.add(setStyle);
    if (current) setStyle(current);
    else load();
    return () => {
      listeners.delete(setStyle);
    };
  }, []);
  return style;
}
