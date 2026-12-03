# Submission report style guide

HTML under `docs/submission/` shares **`submission.css`**. Use this guide to keep reports clean for **screen** and **PDF** (Keyloop Part 1 / reviewer pack).

## In-repo template (start here)

| File | Use |
|------|-----|
| **[`page-template.html`](./page-template.html)** | Copy → rename; includes cover header, TOC, KPI strip, callouts, cards, tables, checklist |
| **[`final-submission.html`](./final-submission.html)** | Polished compliance cover page — model for “impressive &amp; professional” tone |
| **[`submission.css`](./submission.css)** | Single source of truth — change once, all pages update |

**New page checklist**

1. Duplicate `page-template.html` → meaningful filename.
2. Set `header.doc-header` or `doc-header--cover`, `.eyebrow`, `.meta`.
3. Mirror `top-nav` links from `index.html`; set one `a.current`.
4. Wrap body in `layout-sdd` + `nav.toc` when the page has 4+ sections.
5. Print-test: Background graphics **on**, A4, hide `no-print` chrome.

## Reference templates (web)

| Source | What to borrow | Link |
|--------|----------------|------|
| **Roboto Studio report system** | Single CSS + template, TOC, tables, callouts, headless-Chrome PDF | [Report guidelines](https://robotostudio.com/design/reports.md) · [github.com/robotostudio/report](https://github.com/robotostudio/report) |
| **EDIC A4 报告规范 v3.0** | `@page` margins, print tokens, table/chart rules, page-break discipline | [edic.cgartlab.com/report.html](https://edic.cgartlab.com/report.html) |
| **CCM scrolling report** | Standalone HTML, `report.css` print block, no build step | [jamditis.com/ccm-report-template](https://jamditis.com/ccm-report-template/README.md) |
| **CleanDocs** | Simple doc site layout (Tailwind) — good for hub pages | [cleandocs-template.netlify.app](https://cleandocs-template.netlify.app) · [GitHub](https://github.com/lmas3009/cleandocs-template) |
| **html-reports base** | Eyebrow + serif title + card grid tokens | [andrewkobzev/html-reports](https://github.com/andrewkobzev/html-reports/blob/main/templates/base.html) |

This repo **does not vendor** those projects; `submission.css` implements a **subset**: design tokens, sticky TOC (`layout-sdd`), cards, checklist, callouts, print A4.

## Export to PDF (reviewers)

1. Open the page in Chrome or Edge (e.g. `final-submission.html`, `system-design.html`).
2. **Print** → **Save as PDF**.
3. Enable **Background graphics** so callouts and table headers print correctly.
4. Prefer **A4**; margins match CSS `@page` (≈18mm top, 16mm sides).
5. For long SDD, print `system-design.html` separately from `technical-reference.html`.
6. **Keyloop Part 1 upload:** export `system-design.html` even if the repo links HTML — portals often want a file attachment.

## CSS components (use in HTML)

| Class | Use |
|-------|-----|
| `header.doc-header` + `.meta` | Title block |
| `header.doc-header--cover` | Dark gradient cover band (prints as light gray) |
| `.eyebrow` | Optional uppercase label above `h1` |
| `p.lead` | Standfirst under title |
| `.executive` | Left-accent executive summary block |
| `.kpi-strip` + `.kpi` | At-a-glance metrics row (final submission) |
| `.no-print` | Screen-only nav / hints; hidden in PDF |
| `.layout-sdd` + `nav.toc` | Sticky table of contents (wide screens) |
| `.card` / `.card-grid` | Hub links on `index.html` |
| `.callout` / `.callout-success` / `.callout-warn` | Status or warnings |
| `.segment` | Video script timed blocks |
| `.endpoint-card` | API reference sections |
| `table.req-table` | Dense traceability matrices |
| `.table-scroll` | Wrap wide tables |
| `ul.checklist` | Pre-submit lists |
| `td.met` / `td.action` | Compliance table status |
| `.no-print` | Hide in PDF (if needed) |

## Writing rules

- One **h2** per major section; use **h3** for subsections (matches TOC in `system-design.html`).
- Tables: header row always; prefer short first column (`FR-001`, journey id).
- Links: relative paths within `docs/submission/`; repo paths as `../../README.md`.
- Diagrams: Mermaid in `pre.mermaid` (loads from CDN when online).

## Files using this system

| File | Role |
|------|------|
| `final-submission.html` | Compliance hub (cover + KPI + TOC) |
| `page-template.html` | Maintainer skeleton + component gallery |
| `system-design.html` | Part 1 SDD |
| `technical-reference.html` | Deep implementation map |
| `requirements-traceability.html` | FR/SC matrix |
| `keyloop-submission.html`, `candidate-brief.html`, `video-outline.html`, `perf-report.html` | Supporting artifacts |

Update **only** `submission.css` for global visual changes so every page stays consistent.