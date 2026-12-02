/**
 * k6 handleSummary helper — HTML via fziviello/k6-report-html, JSON for master dashboard.
 * @see perf/k6/lib/k6-report-html/README.md
 */
import { reportHTML } from './k6-report-html/reportHtml.min.js';

/**
 * @param {object} data - k6 summary data
 * @param {object} opts
 * @param {string} opts.title - report title (passed to reportHTML)
 * @param {string} opts.slug - filename segment e.g. p2-hot-slot
 * @param {string[]} [opts.stdoutLines] - printed to console after run
 */
export function writeScenarioSummary(data, { title, slug, stdoutLines = [] }) {
  const stamp = __ENV.PERF_REPORT_STAMP || 'latest';
  const htmlPath = `perf/reports/${stamp}-${slug}.html`;
  const jsonPath = `perf/reports/${stamp}-${slug}.json`;
  const footer = [
    '',
    'HTML: ' + htmlPath + ' (k6-report-html)',
    'Overlap audit: docs/perf-run.md',
  ];
  return {
    stdout: [...stdoutLines, ...footer].join('\n'),
    [jsonPath]: JSON.stringify(data, null, 2),
    [htmlPath]: reportHTML(data, { title }),
  };
}