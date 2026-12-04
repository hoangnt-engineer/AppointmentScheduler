(function () {
  function markError(message) {
    document.querySelectorAll('pre.mermaid').forEach(function (el) {
      el.dataset.mermaidError = 'true';
      if (message) {
        el.setAttribute('title', message);
      }
    });
  }

  function boot() {
    if (typeof window.mermaid === 'undefined') {
      markError('Mermaid failed to load. Check network access to cdn.jsdelivr.net.');
      return;
    }

    window.mermaid.initialize({
      startOnLoad: false,
      securityLevel: 'loose',
      theme: 'base',
      themeVariables: {
        primaryColor: '#fce7f3',
        primaryTextColor: '#831843',
        primaryBorderColor: '#db2777',
        secondaryColor: '#eff6ff',
        secondaryTextColor: '#0f172a',
        secondaryBorderColor: '#2563eb',
        tertiaryColor: '#ecfdf5',
        tertiaryTextColor: '#064e3b',
        tertiaryBorderColor: '#059669',
        lineColor: '#475569',
        textColor: '#0f172a',
        fontSize: '14px',
        fontFamily: 'system-ui, -apple-system, Segoe UI, Roboto, sans-serif',
      },
      er: {
        useMaxWidth: false,
        fontSize: 13,
        layoutDirection: 'TB',
        entityPadding: 12,
        minEntityWidth: 120,
        minEntityHeight: 80,
      },
      flowchart: {
        htmlLabels: true,
        curve: 'basis',
        useMaxWidth: true,
        padding: 20,
        nodeSpacing: 48,
        rankSpacing: 52,
      },
      sequence: {
        useMaxWidth: true,
        mirrorActors: true,
      },
    });

    window.mermaid
      .run({ querySelector: 'pre.mermaid' })
      .catch(function (err) {
        console.error('Mermaid render failed:', err);
        markError(String(err && err.message ? err.message : err));
      });
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', boot);
  } else {
    boot();
  }
})();