/**
 * @deprecated Superseded by fziviello/k6-report-html — use perf/k6/lib/summary-export.js
 * Legacy minimal HTML report for k6 handleSummary().
 */

function esc(s) {
  return String(s ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
}

function fmtNum(v, digits = 2) {
  if (v === undefined || v === null) return '—';
  const n = Number(v);
  return Number.isFinite(n) ? n.toFixed(digits) : esc(v);
}

function trendCell(m) {
  if (!m || m.type !== 'trend') return '—';
  const v = m.values || {};
  return [
    `min ${fmtNum(v.min)}`,
    `avg ${fmtNum(v.avg)}`,
    `med ${fmtNum(v.med)}`,
    `p90 ${fmtNum(v['p(90)'])}`,
    `p95 ${fmtNum(v['p(95)'])}`,
    `p99 ${fmtNum(v['p(99)'])}`,
    `max ${fmtNum(v.max)}`,
  ].join(' · ');
}

function metricSummary(name, m) {
  if (!m) return '—';
  if (m.type === 'counter') return `count ${esc(m.values?.count ?? 0)} · rate ${fmtNum(m.values?.rate)}/s`;
  if (m.type === 'rate') {
    const r = m.values?.rate;
    return r !== undefined
      ? `${fmtNum(r * 100, 2)}% · passes ${esc(m.values?.passes)} · fails ${esc(m.values?.fails)}`
      : `count ${esc(m.values?.count)}`;
  }
  if (m.type === 'trend') return trendCell(m);
  if (m.type === 'gauge') return `value ${esc(m.values?.value)}`;
  return esc(m.type);
}

function thresholdBlock(metrics) {
  const rows = [];
  for (const [name, m] of Object.entries(metrics || {})) {
    if (!m?.thresholds) continue;
    for (const [expr, t] of Object.entries(m.thresholds)) {
      const cls = t.ok ? 'pass' : 'fail';
      rows.push(
        `<tr><td>${esc(name)}</td><td><code>${esc(expr)}</code></td><td class="${cls}">${t.ok ? 'PASS' : 'FAIL'}</td></tr>`,
      );
    }
  }
  if (!rows.length) return '<p class="muted">No thresholds configured.</p>';
  return `<table><thead><tr><th>Metric</th><th>Expression</th><th>Result</th></tr></thead><tbody>${rows.join('')}</tbody></table>`;
}

function allMetricsTable(metrics, preferred) {
  const keys = [
    ...preferred.filter((k) => metrics[k]),
    ...Object.keys(metrics).filter((k) => !preferred.includes(k)).sort(),
  ];
  return keys
    .map(
      (k) =>
        `<tr><td><code>${esc(k)}</code></td><td>${esc(metrics[k].type)}</td><td>${metricSummary(k, metrics[k])}</td></tr>`,
    )
    .join('');
}

export function htmlReport(data, title, extraRows = []) {
  const metrics = data.metrics ?? {};
  const runId = data.setup_data?.runId ?? 'n/a';
  const durationMs = data.state?.testRunDurationMs;
  const vusMax = metrics.vus_max?.values?.max ?? metrics.vus?.values?.max;
  const httpReqs = metrics.http_reqs?.values?.count;
  const httpFail = metrics.http_req_failed?.values?.rate;
  const checksRate = metrics.checks?.values?.rate;

  const preferred = [
    'booking_201',
    'booking_409',
    'booking_400',
    'read_range_ok',
    'book_latency',
    'read_range_latency',
    'http_req_duration',
    'http_req_waiting',
    'http_req_blocked',
    'http_req_connecting',
    'http_req_sending',
    'http_req_receiving',
    'http_req_failed',
    'http_reqs',
    'realistic_mix_ok',
    'checks',
    'iterations',
    'vus',
    'vus_max',
    'iteration_duration',
    'data_received',
    'data_sent',
  ];

  const extra = extraRows.map((r) => `<li>${esc(r)}</li>`).join('');
  const failBadge =
    httpFail !== undefined && httpFail > 0.05
      ? '<span class="badge fail">HTTP failures elevated</span>'
      : '<span class="badge ok">HTTP OK</span>';
  const checkBadge =
    checksRate !== undefined
      ? `<span class="badge ${checksRate >= 0.99 ? 'ok' : 'warn'}">checks ${fmtNum(checksRate * 100, 1)}%</span>`
      : '';

  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>${esc(title)}</title>
  <style>
    :root { --bg: #f8f9fb; --card: #fff; --border: #dde1e6; --text: #161616; --muted: #525252; --ok: #0d652d; --fail: #b00020; --warn: #8a6116; }
    * { box-sizing: border-box; }
    body { font-family: system-ui, "Segoe UI", sans-serif; margin: 0; background: var(--bg); color: var(--text); line-height: 1.45; }
    .wrap { max-width: 1100px; margin: 0 auto; padding: 1.5rem; }
    h1 { font-size: 1.35rem; margin: 0 0 0.5rem; }
    h2 { font-size: 1.05rem; margin: 1.25rem 0 0.5rem; }
    .meta { color: var(--muted); font-size: 0.9rem; margin-bottom: 1rem; }
    .cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(140px, 1fr)); gap: 0.75rem; margin: 1rem 0; }
    .card { background: var(--card); border: 1px solid var(--border); border-radius: 8px; padding: 0.75rem; }
    .card label { display: block; font-size: 0.72rem; text-transform: uppercase; color: var(--muted); letter-spacing: 0.04em; }
    .card strong { font-size: 1.1rem; }
    .badge { display: inline-block; padding: 0.2rem 0.5rem; border-radius: 4px; font-size: 0.8rem; margin-right: 0.35rem; }
    .badge.ok { background: #e6f4ea; color: var(--ok); }
    .badge.fail { background: #fce8e8; color: var(--fail); }
    .badge.warn { background: #fef7e0; color: var(--warn); }
    table { border-collapse: collapse; width: 100%; background: var(--card); border: 1px solid var(--border); border-radius: 8px; overflow: hidden; margin-bottom: 1rem; font-size: 0.88rem; }
    th, td { border-bottom: 1px solid var(--border); padding: 0.5rem 0.65rem; text-align: left; vertical-align: top; }
    th { background: #eef1f4; font-weight: 600; }
    tr:last-child td { border-bottom: none; }
    .pass { color: var(--ok); font-weight: 600; }
    .fail { color: var(--fail); font-weight: 600; }
    .muted { color: var(--muted); }
    ul.notes { margin: 0.5rem 0; padding-left: 1.2rem; color: var(--muted); font-size: 0.9rem; }
    code { font-size: 0.85em; }
  </style>
</head>
<body>
  <div class="wrap">
    <h1>${esc(title)}</h1>
    <p class="meta">
      ${new Date().toISOString()} · runId <code>${esc(runId)}</code> ·
      duration <strong>${durationMs ? `${(durationMs / 1000).toFixed(1)}s` : 'n/a'}</strong>
      ${vusMax ? ` · max VUs <strong>${esc(vusMax)}</strong>` : ''}
    </p>
    <p>${failBadge} ${checkBadge}</p>
    <div class="cards">
      <div class="card"><label>HTTP requests</label><strong>${esc(httpReqs ?? '—')}</strong></div>
      <div class="card"><label>booking 201</label><strong>${esc(metrics.booking_201?.values?.count ?? '—')}</strong></div>
      <div class="card"><label>booking 409</label><strong>${esc(metrics.booking_409?.values?.count ?? '—')}</strong></div>
      <div class="card"><label>http p95 (ms)</label><strong>${fmtNum(metrics.http_req_duration?.values?.['p(95)'], 1)}</strong></div>
      <div class="card"><label>http fail %</label><strong>${httpFail !== undefined ? fmtNum(httpFail * 100, 2) : '—'}</strong></div>
    </div>
    ${extra ? `<h2>Notes</h2><ul class="notes">${extra}</ul>` : ''}
    <h2>All metrics</h2>
    <table>
      <thead><tr><th>Metric</th><th>Type</th><th>Values</th></tr></thead>
      <tbody>${allMetricsTable(metrics, preferred)}</tbody>
    </table>
    <h2>Thresholds</h2>
    ${thresholdBlock(metrics)}
  </div>
</body>
</html>`;
}

export function reportPaths(suite, scenarioSlug) {
  const stamp = new Date().toISOString().replace(/[:.]/g, '-').slice(0, 19);
  return {
    html: `perf/reports/${stamp}-${scenarioSlug}.html`,
    json: `perf/reports/${stamp}-${scenarioSlug}.json`,
    stamp,
  };
}