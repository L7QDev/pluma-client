/**
 * Pluma Client — Interactive UI, Bilingual Engine & Accessibility
 */
(() => {
  'use strict';

  const STORAGE_KEY = 'pluma_site_lang';
  let currentLang = 'pt';
  let activeFlowStep = 0;

  function detectPageKind() {
    const path = window.location.pathname.toLowerCase();
    if (path.endsWith('privacy.html')) return 'privacy';
    if (path.endsWith('terms.html')) return 'terms';
    return 'index';
  }

  function resolveInitialLang() {
    const params = new URLSearchParams(window.location.search);
    const urlLang = params.get('lang');
    if (urlLang === 'en' || urlLang === 'pt') return urlLang;
    try {
      const saved = localStorage.getItem(STORAGE_KEY);
      if (saved === 'en' || saved === 'pt') return saved;
    } catch (_) {
      /* ignore storage access errors */
    }
    return 'pt';
  }

  function applyConfig() {
    const cfg = window.PLUMA_SITE_CONFIG || {};
    if (cfg.email) {
      document.querySelectorAll('[data-config="email"]').forEach((el) => {
        el.textContent = cfg.email;
      });
      document.querySelectorAll('[data-config-href="mailto"]').forEach((el) => {
        el.setAttribute('href', 'mailto:' + cfg.email);
      });
    }
    if (cfg.year) {
      const yearEl = document.getElementById('currentYear');
      if (yearEl) yearEl.textContent = cfg.year;
    }
  }

  function renderFlowInspector(stepIdx) {
    const details = (window.PLUMA_FLOW_DETAILS && window.PLUMA_FLOW_DETAILS[currentLang]) || [];
    const item = details[stepIdx];
    if (!item) return;

    const badge = document.getElementById('flowBadge');
    const title = document.getElementById('flowDetailTitle');
    const desc = document.getElementById('flowDetailDesc');
    const meta = document.getElementById('flowDetailMeta');

    if (badge) badge.textContent = item.badge;
    if (title) title.textContent = item.title;
    if (desc) desc.textContent = item.desc;
    if (meta) {
      meta.innerHTML = item.meta
        .map((chip) => `<span class="meta-chip">${escapeHtml(chip)}</span>`)
        .join('');
    }
  }

  function escapeHtml(str) {
    return String(str).replace(/[&<>"']/g, (c) => ({
      '&': '&amp;',
      '<': '&lt;',
      '>': '&gt;',
      '"': '&quot;',
      "'": '&#39;',
    }[c]));
  }

  function setLanguage(lang, updateUrl = false) {
    const dict = window.PLUMA_I18N && window.PLUMA_I18N[lang];
    if (!dict) return;

    currentLang = lang;
    document.documentElement.lang = lang === 'en' ? 'en' : 'pt-BR';

    const pageKind = detectPageKind();
    if (dict._pageTitles && dict._pageTitles[pageKind]) {
      document.title = dict._pageTitles[pageKind];
    }

    document.querySelectorAll('[data-i18n]').forEach((el) => {
      const key = el.dataset.i18n;
      if (Object.prototype.hasOwnProperty.call(dict, key)) {
        el.textContent = dict[key];
      }
    });

    document.querySelectorAll('[data-i18n-html]').forEach((el) => {
      const key = el.dataset.i18nHtml;
      if (Object.prototype.hasOwnProperty.call(dict, key)) {
        el.innerHTML = dict[key];
      }
    });

    document.querySelectorAll('[data-i18n-aria]').forEach((el) => {
      const key = el.dataset.i18nAria;
      if (Object.prototype.hasOwnProperty.call(dict, key)) {
        el.setAttribute('aria-label', dict[key]);
      }
    });

    document.querySelectorAll('[data-set-lang]').forEach((btn) => {
      const isMatch = btn.dataset.setLang === lang;
      btn.classList.toggle('active', isMatch);
      btn.setAttribute('aria-pressed', isMatch ? 'true' : 'false');
    });

    renderFlowInspector(activeFlowStep);
    syncInternalLangLinks(lang);

    try {
      localStorage.setItem(STORAGE_KEY, lang);
    } catch (_) {
      /* ignore */
    }

    if (updateUrl && window.history && window.history.replaceState) {
      const url = new URL(window.location.href);
      url.searchParams.set('lang', lang);
      window.history.replaceState({}, '', url.toString());
    }
  }

  function syncInternalLangLinks(lang) {
    document.querySelectorAll('a[href]').forEach((a) => {
      const raw = a.getAttribute('href');
      if (!raw || raw.startsWith('#') || raw.startsWith('mailto:') || raw.startsWith('http')) return;
      const [base, hash] = raw.split('#');
      const [file] = base.split('?');
      if (file === 'index.html' || file === 'privacy.html' || file === 'terms.html') {
        a.setAttribute('href', `${file}?lang=${lang}${hash ? '#' + hash : ''}`);
      }
    });
  }

  function initHeaderScroll() {
    const header = document.getElementById('siteHeader');
    if (!header) return;
    const onScroll = () => {
      header.classList.toggle('scrolled', window.scrollY > 12);
    };
    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });
  }

  function initMobileMenu() {
    const btn = document.getElementById('mobileMenuBtn');
    const drawer = document.getElementById('mobileDrawer');
    if (!btn || !drawer) return;

    const closeDrawer = () => {
      drawer.classList.remove('open');
      btn.setAttribute('aria-expanded', 'false');
    };

    btn.addEventListener('click', () => {
      const willOpen = !drawer.classList.contains('open');
      drawer.classList.toggle('open', willOpen);
      btn.setAttribute('aria-expanded', willOpen ? 'true' : 'false');
    });

    drawer.querySelectorAll('a').forEach((link) => {
      link.addEventListener('click', closeDrawer);
    });

    window.addEventListener('resize', () => {
      if (window.innerWidth > 1060) closeDrawer();
    });
  }

  function initShowcaseTabs() {
    const tabs = document.querySelectorAll('[data-showcase]');
    const panels = document.querySelectorAll('.showcase-panel');
    if (!tabs.length) return;

    tabs.forEach((tab) => {
      tab.addEventListener('click', () => {
        const targetId = 'panel-' + tab.dataset.showcase;
        tabs.forEach((t) => {
          const active = t === tab;
          t.classList.toggle('active', active);
          t.setAttribute('aria-selected', active ? 'true' : 'false');
        });
        panels.forEach((panel) => {
          panel.classList.toggle('active', panel.id === targetId);
        });
      });
    });
  }

  function initOAuthFlow() {
    const steps = document.querySelectorAll('[data-flow-step]');
    if (!steps.length) return;

    steps.forEach((btn) => {
      btn.addEventListener('click', () => {
        activeFlowStep = Number(btn.dataset.flowStep) || 0;
        steps.forEach((s) => {
          const active = s === btn;
          s.classList.toggle('active', active);
          s.setAttribute('aria-selected', active ? 'true' : 'false');
        });
        renderFlowInspector(activeFlowStep);
      });
    });
  }

  function initFaqAccordion() {
    const items = document.querySelectorAll('.faq-item');
    items.forEach((item) => {
      const trigger = item.querySelector('.faq-trigger');
      if (!trigger) return;
      trigger.addEventListener('click', () => {
        const willOpen = !item.classList.contains('open');
        items.forEach((other) => {
          other.classList.remove('open');
          const otherBtn = other.querySelector('.faq-trigger');
          if (otherBtn) otherBtn.setAttribute('aria-expanded', 'false');
        });
        if (willOpen) {
          item.classList.add('open');
          trigger.setAttribute('aria-expanded', 'true');
        }
      });
    });
  }

  function showToast(msg) {
    const toast = document.getElementById('toast');
    if (!toast) return;
    toast.textContent = msg;
    toast.classList.add('visible');
    window.clearTimeout(toast._timer);
    toast._timer = window.setTimeout(() => {
      toast.classList.remove('visible');
    }, 3200);
  }

  function initCopyEmail() {
    const btn = document.getElementById('copyEmailBtn');
    if (!btn) return;
    btn.addEventListener('click', async () => {
      const cfg = window.PLUMA_SITE_CONFIG || {};
      const email = cfg.email || 'contato@plumaclient.com';
      const dict = (window.PLUMA_I18N && window.PLUMA_I18N[currentLang]) || {};
      try {
        await navigator.clipboard.writeText(email);
        showToast(dict['contact.copied'] || email);
      } catch (_) {
        showToast(email);
      }
    });
  }

  function initLanguageButtons() {
    document.querySelectorAll('[data-set-lang]').forEach((btn) => {
      btn.addEventListener('click', () => {
        setLanguage(btn.dataset.setLang, true);
      });
    });
  }

  document.addEventListener('DOMContentLoaded', () => {
    applyConfig();
    initHeaderScroll();
    initMobileMenu();
    initShowcaseTabs();
    initOAuthFlow();
    initFaqAccordion();
    initCopyEmail();
    initLanguageButtons();
    setLanguage(resolveInitialLang(), false);
  });
})();
