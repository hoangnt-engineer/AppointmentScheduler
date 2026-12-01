/**
 * Minimal HTML report for k6 handleSummary() output (no external deps).
 */

function esc(s) {
  return String(s ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
}

function metricRow(name, m) {
  if (!m || m.type === 'rate') {
    const rate = m?.values?.rate;
    const passes = m?.values?.passes;
    const fails = m?.values?.fails;
    const count = m?.values?.count;
    const val = rate !== undefined ? `${(rate * 100).toFixed(2)}%` : count ?? '—';
    return `<tr><td>${esc(name)}</td><td>${esc(m?.type ?? '')}</td><td>${esc(val)}</td><td>${esc(passes ?? '')}</td><td>${esc(fails ?? '')}</td></tr>`;
  }
  if (m.type === 'counter') {
    return `<tr><td>${esc(name)}</td><td>counter</td><td>${esc(m.values?.count ?? 0)}</td><td colspan="2"></td></tr>`;
  }
  if (m.type === 'trend') {
    const p95 = m.values?.['p(95)'];
    const avg = m.values?.avg;
    return `<tr><td>${esc(name)}</td><td>trend</td><td>p95 ${esc(p95?.toFixed?.(2) ?? p95)} ms · avg ${esc(avg?.toFixed?.(2) ?? avg)}</td><td colspan="2"></td></tr>`;
  }
  return `<tr><td>${esc(name)}</td><td>${esc(m.type)}</td><td colspan="3"></td></tr>`;
}

export function htmlReport(data, title, extraRows = []) {
  const runId = data.setup_data?.runId ?? data.state?.testRunDurationMs ?? 'n/a';
  const durationMs = data.state?.testRunDurationMs;
  const metrics = data.metrics ?? {};
  const preferred = [
    'booking_201',
    'booking_409',
    'booking_400',
    'read_range_ok',
    'book_latency',
    'read_range_latency',
    'http_req_duration',
    'http_req_failed',
    'realistic_mix_ok',
    'checks',
    'iterations',
  ];
  const keys = [
    ...preferred.filter((k) => metrics[k]),
    ...Object.keys(metrics).filter((k) => !preferred.includes(k)).sort(),
  ];

  const thresholdRows = [];
  for (const [name, m] of Object.entries(metrics)) {
    if (!m.thresholds) {
      continue;
    }
    for (const [expr, t] of Object.entries(m.thresholds)) {
      thresholdRows.push(
        `<tr><td>${esc(name)}</td><td><code>${esc(expr)}</code></td><td>${t.ok ? 'PASS' : 'FAIL'}</td></tr>`,
      );
    }
  }

  const extra = extraRows.map((r) => `<tr><td colspan="5">${esc(r)}</td></tr>`).join('');

  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <title>${esc(title)}</title>
  <style>
    body { font-family: system-ui, sans-serif; margin: 2rem; color: #1a1a1a; }
    h1 { font-size: 1.4rem; }
    .meta { color: #555; margin-bottom: 1.5rem; }
    table { border-collapse: collapse; width: 100%; max-width: 960px; margin-bottom: 1.5rem; }
    th, td { border: 1px solid #ddd; padding: 0.45rem 0.6rem; text-align: left; font-size: 0.9rem; }
    th { background: #f4f4f4; }
    .fail { color: #b00020; font-weight: 600; }
    .pass { color: #0d652d; font-weight: 600; }
  </style>
</head>
<body>
  <h1>${esc(title)}</h1>
  <p class="meta">Generated ${esc(new Date().toISOString())} · setup runId <code>${esc(runId)}</code> · duration ${esc(durationMs ? `${(durationMs / 1000).toFixed(1)}s` : 'n/a')}</p>
  <h2>Key metrics</h2>
  <table>
    <thead><tr><th>Metric</th><th>Type</th><th>Value</th><th>Passes</th><th>Fails</th></tr></thead>
    <tbody>${keys.map((k) => metricRow(k, metrics[k])).join('')}${extra}</tbody>
  </table>
  <h2>Thresholds</h2>
  <table>
    <thead><tr><th>Metric</th><th>Expression</th><th>Result</th></tr></thead>
    <tbody>${thresholdRows.length ? thresholdRows.join('') : '<tr><td colspan="3">(none)</td></tr>'}</tbody>
  </table>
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