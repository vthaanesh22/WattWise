(() => {
  // --- Constants & Storage Keys ---
  const STORAGE_KEYS = {
    THEME: 'wattwise-theme',
    HOUSEHOLD: 'wattwise-household',
    ACTIVITY: 'wattwise-activity',
    DOWNLOADS: 'wattwise-downloads',
    VIEW: 'wattwise-active-view',
    SCHEDULE_PREFS: 'wattwise-schedule-prefs',
    SCHEDULE_RESULT: 'wattwise-schedule-result',
    BUDGET_CONFIG: 'wattwise-budget-config',
    BUDGET_RESULT: 'wattwise-budget-result'
  };

  const VALID_CATEGORIES = new Set(['Cooling', 'Kitchen', 'Lighting', 'Other']);

  const VIEW_META = {
    dashboard: {
      title: 'Dashboard',
      subtitle: 'Household consumption, cost estimates, and savings overview'
    },
    appliances: {
      title: 'Appliances',
      subtitle: 'Add, categorize, search, edit, and analyze household appliances'
    },
    analytics: {
      title: 'Energy Analytics',
      subtitle: 'Daily, monthly, and yearly estimated consumption & cost distribution'
    },
    savings: {
      title: 'Savings & Recommendations',
      subtitle: 'Simulate usage reductions and inspect rule-based Java recommendations'
    },
    scheduling: {
      title: 'Smart Scheduling',
      subtitle: 'Intelligent priority-based daily appliance scheduling & conflict resolution'
    },
    budget: {
      title: 'Energy Budget Management',
      subtitle: 'Monthly spending limits, calendar-aware forecasts, threshold alerts, and savings tips'
    },
    reports: {
      title: 'Reports',
      subtitle: 'Export Excel-compatible CSV reports and print-to-PDF summaries'
    },
    settings: {
      title: 'Settings & Data Management',
      subtitle: 'Electricity tariff, theme preference, and local device backup/restore'
    }
  };

  // --- Formatters (display only — all math runs in Java) ---
  const kwhFormatter = new Intl.NumberFormat('en-IN', {
    minimumFractionDigits: 3,
    maximumFractionDigits: 3
  });
  const inrCostFormatter = new Intl.NumberFormat('en-IN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  });
  const inrRateFormatter = new Intl.NumberFormat('en-IN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 3
  });
  const pctFormatter = new Intl.NumberFormat('en-IN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  });

  const formatKwh = (v) => `${kwhFormatter.format(Number(v || 0))} kWh`;
  const formatCurrency = (v) => `₹${inrCostFormatter.format(Number(v || 0))}`;
  const formatRate = (v) => `₹${inrRateFormatter.format(Number(v || 0))}`;
  const formatPct = (v) => `${pctFormatter.format(Number(v || 0))}%`;

  const getCurrentYearMonth = () => {
    const now = new Date();
    const y = now.getFullYear();
    const m = String(now.getMonth() + 1).padStart(2, '0');
    return `${y}-${m}`;
  };

  // --- Application State ---
  let state = {
    activeView: 'dashboard',
    tariffPerKwh: 7.5,
    appliances: [], // [{ applianceName, category, powerWatts, hoursPerDay }]
    analysis: null, // Latest HouseholdAnalysisResult from Java
    advancedAnalysis: null, // Latest AdvancedAnalysisResult from Java
    recommendations: null, // Latest RecommendationsResult from Java
    latestSimulation: null,
    exclusiveScheduling: false,
    schedulePrefs: {},
    latestSchedule: null,
    budgetConfig: {
      monthlyBudget: '',
      budgetMonth: getCurrentYearMonth(),
      calculationMode: 'HOUSEHOLD'
    },
    latestBudgetResult: null,
    activity: [], // [{ action, timestamp }]
    downloads: [], // [{ type, timestamp, count, tariff, monthlyKwh, monthlyCost }]
    searchQuery: '',
    categoryFilter: 'ALL',
    analyticsPeriod: 'monthly',
    distributionMode: 'appliance',
    editingIndex: null
  };

  // --- Safe localStorage Helpers ---
  const readJsonStorage = (key, fallback) => {
    try {
      const raw = localStorage.getItem(key);
      if (!raw) return fallback;
      return JSON.parse(raw);
    } catch {
      return fallback;
    }
  };

  const writeJsonStorage = (key, value) => {
    try {
      localStorage.setItem(key, JSON.stringify(value));
    } catch {
      // Ignore quota/private-mode storage errors
    }
  };

  const persistHousehold = () => {
    writeJsonStorage(STORAGE_KEYS.HOUSEHOLD, {
      tariffPerKwh: state.tariffPerKwh,
      appliances: state.appliances
    });
  };

  const recordActivity = (action) => {
    const entry = {
      action,
      timestamp: new Date().toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' })
    };
    state.activity = [entry, ...state.activity].slice(0, 15);
    writeJsonStorage(STORAGE_KEYS.ACTIVITY, state.activity);
    renderRecentActivity();
  };

  const recordDownload = ({ filename, format, status }) => {
    if (!state.analysis) return;
    const entry = {
      filename,
      format,
      status,
      timestamp: new Date().toLocaleString('en-IN'),
      count: state.analysis.appliances.length,
      tariff: state.analysis.tariffPerKwh,
      monthlyKwh: state.analysis.totalMonthlyKwh,
      monthlyCost: state.analysis.totalMonthlyCost
    };
    state.downloads = [entry, ...state.downloads].slice(0, 12);
    writeJsonStorage(STORAGE_KEYS.DOWNLOADS, state.downloads);
    renderReportHistory();
  };

  // --- Theme Management ---
  const themeToggleBtn = document.getElementById('theme-toggle-btn');
  const themeToggleLabel = document.getElementById('theme-toggle-label');
  const settingsThemeDark = document.getElementById('settings-theme-dark');
  const settingsThemeLight = document.getElementById('settings-theme-light');
  const colorSchemeMeta = document.querySelector('meta[name="color-scheme"]');

  const getCurrentTheme = () => (document.documentElement.dataset.theme === 'light' ? 'light' : 'dark');

  const applyTheme = (theme, persist = true) => {
    const resolved = theme === 'light' ? 'light' : 'dark';
    document.documentElement.dataset.theme = resolved;
    if (colorSchemeMeta) colorSchemeMeta.content = resolved;

    if (resolved === 'dark') {
      themeToggleLabel.textContent = 'Light Mode';
      themeToggleBtn.setAttribute('aria-label', 'Switch to light mode');
    } else {
      themeToggleLabel.textContent = 'Dark Mode';
      themeToggleBtn.setAttribute('aria-label', 'Switch to dark mode');
    }

    settingsThemeDark.classList.toggle('is-active', resolved === 'dark');
    settingsThemeLight.classList.toggle('is-active', resolved === 'light');
    settingsThemeDark.setAttribute('aria-pressed', resolved === 'dark' ? 'true' : 'false');
    settingsThemeLight.setAttribute('aria-pressed', resolved === 'light' ? 'true' : 'false');

    if (persist) {
      try {
        localStorage.setItem(STORAGE_KEYS.THEME, resolved);
      } catch {
        // Ignore storage errors
      }
    }
  };

  themeToggleBtn.addEventListener('click', () => {
    applyTheme(getCurrentTheme() === 'dark' ? 'light' : 'dark', true);
  });
  settingsThemeDark.addEventListener('click', () => applyTheme('dark', true));
  settingsThemeLight.addEventListener('click', () => applyTheme('light', true));

  window.addEventListener('storage', (event) => {
    if (event.key === STORAGE_KEYS.THEME && (event.newValue === 'light' || event.newValue === 'dark')) {
      applyTheme(event.newValue, false);
    }
  });

  // --- Navigation & Mobile Sidebar Drawer ---
  const sidebar = document.getElementById('sidebar');
  const sidebarBackdrop = document.getElementById('sidebar-backdrop');
  const mobileNavBtn = document.getElementById('mobile-nav-btn');
  const sidebarCloseBtn = document.getElementById('sidebar-close-btn');
  const pageTitleEl = document.getElementById('page-title');
  const pageSubtitleEl = document.getElementById('page-subtitle');
  const navItems = [...document.querySelectorAll('.nav-item[data-view]')];
  const viewPanels = [...document.querySelectorAll('.view-panel[data-view]')];

  const openMobileSidebar = () => {
    sidebar.classList.add('is-open');
    sidebarBackdrop.hidden = false;
    mobileNavBtn.setAttribute('aria-expanded', 'true');
    sidebarCloseBtn.focus();
  };

  const closeMobileSidebar = () => {
    sidebar.classList.remove('is-open');
    sidebarBackdrop.hidden = true;
    mobileNavBtn.setAttribute('aria-expanded', 'false');
  };

  mobileNavBtn.addEventListener('click', openMobileSidebar);
  sidebarCloseBtn.addEventListener('click', closeMobileSidebar);
  sidebarBackdrop.addEventListener('click', closeMobileSidebar);
  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape' && sidebar.classList.contains('is-open')) {
      closeMobileSidebar();
      mobileNavBtn.focus();
    }
  });

  const navigateTo = (viewName) => {
    if (!VIEW_META[viewName]) return;
    state.activeView = viewName;

    navItems.forEach((btn) => {
      const active = btn.dataset.view === viewName;
      btn.classList.toggle('is-active', active);
      if (active) btn.setAttribute('aria-current', 'page');
      else btn.removeAttribute('aria-current');
    });

    viewPanels.forEach((panel) => {
      panel.hidden = panel.dataset.view !== viewName;
    });

    pageTitleEl.textContent = VIEW_META[viewName].title;
    pageSubtitleEl.textContent = VIEW_META[viewName].subtitle;

    try {
      localStorage.setItem(STORAGE_KEYS.VIEW, viewName);
    } catch {
      // Ignore storage errors
    }

    if (sidebar.classList.contains('is-open')) {
      closeMobileSidebar();
    }
  };

  navItems.forEach((btn) => {
    btn.addEventListener('click', () => navigateTo(btn.dataset.view));
  });

  document.querySelectorAll('[data-nav-target]').forEach((btn) => {
    btn.addEventListener('click', () => navigateTo(btn.dataset.navTarget));
  });

  // --- Accessible Form Validation Helpers ---
  const announcer = document.createElement('div');
  announcer.setAttribute('aria-live', 'polite');
  announcer.classList.add('visually-hidden');
  document.body.append(announcer);

  let announceTimer;
  let announcedField;
  const flagged = new WeakSet();
  const announced = new WeakSet();
  const supportsUserInvalid = typeof CSS !== 'undefined'
    && typeof CSS.supports === 'function'
    && (() => {
      try {
        return CSS.supports('selector(:user-invalid)');
      } catch {
        return false;
      }
    })();
  const dirtyState = new WeakMap();

  const linkError = (el, shown) => {
    const errorId = el.dataset.error;
    if (!errorId) return;
    const ids = (el.getAttribute('aria-describedby') || '')
      .split(/\s+/)
      .filter((id) => id && id !== errorId);
    if (shown) ids.push(errorId);
    if (ids.length) el.setAttribute('aria-describedby', ids.join(' '));
    else el.removeAttribute('aria-describedby');
  };

  const spokenText = (node) => {
    const copy = node.cloneNode(true);
    copy.querySelectorAll('[aria-hidden="true"]').forEach((n) => n.remove());
    copy.querySelectorAll('[role="img"][aria-label]').forEach((n) => {
      n.replaceWith(`${n.getAttribute('aria-label')}: `);
    });
    return copy.textContent.replace(/\s+/g, ' ').trim();
  };

  const announceError = (el) => {
    const error = document.getElementById(el.dataset.error);
    if (!error) return;
    const label = el.labels?.[0] ? `${spokenText(el.labels[0])}: ` : '';
    clearTimeout(announceTimer);
    announcer.textContent = '';
    announcedField = el;
    announceTimer = setTimeout(() => {
      announcer.textContent = label + spokenText(error);
    }, 500);
  };

  const isFieldUserInvalid = (el) => {
    if (supportsUserInvalid && el.matches(':user-invalid')) return true;
    const s = dirtyState.get(el);
    return Boolean(s && (s.hasSubmitted || (s.hasInteracted && s.hasBlurred)) && !el.validity.valid);
  };

  const syncAria = (el, announce = false) => {
    if (!el.matches?.('input, select')) return;
    const invalid = isFieldUserInvalid(el);
    el.classList.toggle('user-invalid-fallback', invalid);
    if (invalid) {
      if (announce && !announced.has(el)) {
        announceError(el);
        announced.add(el);
      }
      el.setAttribute('aria-invalid', 'true');
      linkError(el, true);
      flagged.add(el);
    } else if (flagged.has(el) || el.getAttribute('aria-invalid') !== 'true') {
      el.setAttribute('aria-invalid', 'false');
      linkError(el, false);
      flagged.delete(el);
      announced.delete(el);
      if (announcedField === el) {
        clearTimeout(announceTimer);
        announcer.textContent = '';
      }
    }
  };

  const resetFormValidation = (form) => {
    form.querySelectorAll('input, select').forEach((el) => {
      dirtyState.delete(el);
      el.classList.remove('user-invalid-fallback');
      syncAria(el);
    });
  };

  const validateFormFields = (form) => {
    if (form.checkValidity()) return true;
    const controls = [...form.querySelectorAll('input, select')];
    let firstInvalid = null;
    for (const c of controls) {
      if (!c.validity.valid) {
        c.dispatchEvent(new Event('invalid', { cancelable: true }));
        if (!firstInvalid) firstInvalid = c;
      }
    }
    if (firstInvalid) firstInvalid.focus();
    return false;
  };

  const attachValidation = (form) => {
    form.querySelectorAll('input, select').forEach((el) => syncAria(el));

    form.addEventListener('blur', (e) => {
      const c = e.target;
      if (c.matches?.('input, select')) {
        const s = dirtyState.get(c) || { hasInteracted: false, hasBlurred: false, hasSubmitted: false };
        s.hasBlurred = true;
        dirtyState.set(c, s);
      }
      syncAria(c, true);
    }, true);

    form.addEventListener('input', (e) => {
      const c = e.target;
      if (c.matches?.('input, select')) {
        const s = dirtyState.get(c) || { hasInteracted: false, hasBlurred: false, hasSubmitted: false };
        s.hasInteracted = true;
        dirtyState.set(c, s);
      }
      if (c.hasAttribute?.('aria-invalid')) syncAria(c);
    });

    form.addEventListener('change', (e) => {
      const c = e.target;
      if (c.matches?.('select')) {
        const s = dirtyState.get(c) || { hasInteracted: false, hasBlurred: false, hasSubmitted: false };
        s.hasInteracted = true;
        s.hasBlurred = true;
        dirtyState.set(c, s);
        syncAria(c, true);
      }
    });

    form.addEventListener('invalid', (e) => {
      const c = e.target;
      if (c.matches?.('input, select')) {
        const s = dirtyState.get(c) || { hasInteracted: false, hasBlurred: false, hasSubmitted: false };
        s.hasSubmitted = true;
        dirtyState.set(c, s);
      }
      announced.add(c);
      syncAria(c);
    }, true);
  };

  const setBanner = (el, message) => {
    el.textContent = message || '';
    el.hidden = !message;
  };

  const globalStatusBanner = document.getElementById('global-status-banner');
  let globalBannerTimer;
  const flashGlobalStatus = (message) => {
    clearTimeout(globalBannerTimer);
    setBanner(globalStatusBanner, message);
    globalBannerTimer = setTimeout(() => setBanner(globalStatusBanner, ''), 4000);
  };

  // --- Shared DOM Helpers ---
  const createCell = (text, className) => {
    const td = document.createElement('td');
    if (className) td.className = className;
    td.textContent = text;
    return td;
  };

  const createInsightStat = (label, value) => {
    const row = document.createElement('div');
    row.className = 'insight-stat';
    const span = document.createElement('span');
    span.textContent = label;
    const strong = document.createElement('strong');
    strong.textContent = value;
    row.append(span, strong);
    return row;
  };

  const createEmptyNotice = (text) => {
    const div = document.createElement('div');
    div.className = 'empty-state';
    const p = document.createElement('p');
    p.textContent = text;
    div.append(p);
    return div;
  };

  const categoryBadgeClass = (category) => {
    switch (category) {
      case 'Cooling': return 'badge-blue';
      case 'Kitchen': return 'badge-orange';
      case 'Lighting': return 'badge-emerald';
      default: return 'badge-purple';
    }
  };

  // --- Backend Sync (Java Calculation Engine) ---
  const syncHouseholdAndRecommendations = async (candidateAppliances, tariffValue, options = {}) => {
    const preserveMatchingSchedule = Boolean(options.preserveMatchingSchedule);
    if (!candidateAppliances || candidateAppliances.length === 0) {
      state.appliances = [];
      state.analysis = null;
      state.advancedAnalysis = null;
      state.recommendations = null;
      state.latestSchedule = null;
      state.latestBudgetResult = null;
      try {
        localStorage.removeItem(STORAGE_KEYS.SCHEDULE_RESULT);
        localStorage.removeItem(STORAGE_KEYS.BUDGET_RESULT);
      } catch {
        // Ignore storage errors
      }
      if (typeof schedStaleNotice !== 'undefined' && schedStaleNotice) {
        setBanner(schedStaleNotice, '');
      }
      if (typeof budgetStaleNotice !== 'undefined' && budgetStaleNotice) {
        setBanner(budgetStaleNotice, '');
      }
      persistHousehold();
      renderAllViews();
      return { ok: true, empty: true };
    }

    const apiPayload = {
      tariffPerKwh: Number(tariffValue),
      appliances: candidateAppliances.map((item) => ({
        applianceName: item.applianceName,
        powerWatts: Number(item.powerWatts),
        hoursPerDay: Number(item.hoursPerDay)
      }))
    };

    const advPayload = {
      tariffPerKwh: Number(tariffValue),
      appliances: candidateAppliances.map((item) => ({
        applianceName: item.applianceName,
        category: VALID_CATEGORIES.has(item.category) ? item.category : 'Other',
        powerWatts: Number(item.powerWatts),
        hoursPerDay: Number(item.hoursPerDay)
      }))
    };

    const [hhResp, recResp, advResp] = await Promise.all([
      fetch('/api/analyze-household', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(apiPayload)
      }),
      fetch('/api/recommendations', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(apiPayload)
      }),
      fetch('/api/advanced-analysis', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(advPayload)
      })
    ]);

    const hhData = await hhResp.json();
    if (!hhResp.ok) {
      return { ok: false, error: hhData.error || 'Unable to analyze household appliances.' };
    }

    const recData = await recResp.json();
    if (!recResp.ok) {
      return { ok: false, error: recData.error || 'Unable to compute recommendations.' };
    }

    const advData = await advResp.json();
    if (!advResp.ok) {
      return { ok: false, error: advData.error || 'Unable to run advanced energy analysis.' };
    }

    state.tariffPerKwh = hhData.tariffPerKwh;
    state.appliances = hhData.appliances.map((item, idx) => ({
      applianceName: item.applianceName,
      category: VALID_CATEGORIES.has(candidateAppliances[idx]?.category)
        ? candidateAppliances[idx].category
        : 'Other',
      powerWatts: item.powerWatts,
      hoursPerDay: item.hoursPerDay
    }));
    state.analysis = hhData;
    state.advancedAnalysis = advData;
    state.recommendations = recData;
    if (preserveMatchingSchedule) {
      if (typeof restoreSavedScheduleResult === 'function') {
        restoreSavedScheduleResult();
      }
      if (typeof restoreSavedBudgetResult === 'function') {
        restoreSavedBudgetResult();
      }
    } else {
      invalidateScheduleResult('Your household appliances or electricity tariff changed. Generate a new schedule to view updated results.');
      invalidateBudgetResult('Your household appliances or electricity tariff changed. Save & Analyze Budget to view updated results.');
    }
    persistHousehold();
    renderAllViews();
    return { ok: true, analysis: hhData };
  };

  // --- View 1: Dashboard Rendering ---
  const sidebarTariffValue = document.getElementById('sidebar-tariff-value');
  const kpiTotalKwh = document.getElementById('kpi-total-kwh');
  const kpiTotalKwhSub = document.getElementById('kpi-total-kwh-sub');
  const kpiMonthlyBill = document.getElementById('kpi-monthly-bill');
  const kpiMonthlyBillSub = document.getElementById('kpi-monthly-bill-sub');
  const kpiApplianceCount = document.getElementById('kpi-appliance-count');
  const kpiApplianceCountSub = document.getElementById('kpi-appliance-count-sub');
  const kpiPotentialSavings = document.getElementById('kpi-potential-savings');
  const kpiPotentialSavingsSub = document.getElementById('kpi-potential-savings-sub');
  const dashDailyKwh = document.getElementById('dash-daily-kwh');
  const dashDailyCost = document.getElementById('dash-daily-cost');
  const dashMonthlyKwh = document.getElementById('dash-monthly-kwh');
  const dashMonthlyCost = document.getElementById('dash-monthly-cost');
  const dashYearlyKwh = document.getElementById('dash-yearly-kwh');
  const dashYearlyCost = document.getElementById('dash-yearly-cost');
  const dashTrendChart = document.getElementById('dash-trend-chart');
  const dashApplianceBarChart = document.getElementById('dash-appliance-bar-chart');
  const dashHighestConsumer = document.getElementById('dash-highest-consumer');
  const dashExpenseOverview = document.getElementById('dash-expense-overview');
  const dashSavingsOverview = document.getElementById('dash-savings-overview');
  const dashRecentActivity = document.getElementById('dash-recent-activity');

  const renderRecentActivity = () => {
    dashRecentActivity.textContent = '';
    if (state.activity.length === 0) {
      dashRecentActivity.append(createEmptyNotice('No household activity recorded yet. Add an appliance, simulate savings, or export a report to see recent actions.'));
      return;
    }

    const ul = document.createElement('ul');
    ul.className = 'activity-list';
    state.activity.forEach((item) => {
      const li = document.createElement('li');
      li.className = 'activity-item';
      const actionSpan = document.createElement('span');
      actionSpan.textContent = item.action;
      const timeSpan = document.createElement('span');
      timeSpan.className = 'activity-time';
      timeSpan.textContent = item.timestamp;
      li.append(actionSpan, timeSpan);
      ul.append(li);
    });
    dashRecentActivity.append(ul);
  };

  const renderDashboard = () => {
    const a = state.analysis;
    const rec = state.recommendations;

    sidebarTariffValue.textContent = `${formatRate(state.tariffPerKwh)} / kWh`;
    kpiMonthlyBillSub.textContent = `At ${formatRate(state.tariffPerKwh)}/kWh tariff`;

    if (!a || a.appliances.length === 0) {
      kpiTotalKwh.textContent = formatKwh(0);
      kpiTotalKwhSub.textContent = 'No appliances registered yet';
      kpiMonthlyBill.textContent = formatCurrency(0);
      kpiApplianceCount.textContent = '0';
      kpiApplianceCountSub.textContent = 'Add appliances to begin';
      kpiPotentialSavings.textContent = formatKwh(0);
      kpiPotentialSavingsSub.textContent = 'Requires registered appliances';

      dashDailyKwh.textContent = formatKwh(0);
      dashDailyCost.textContent = `${formatCurrency(0)} / day`;
      dashMonthlyKwh.textContent = formatKwh(0);
      dashMonthlyCost.textContent = `${formatCurrency(0)} / month`;
      dashYearlyKwh.textContent = formatKwh(0);
      dashYearlyCost.textContent = `${formatCurrency(0)} / year`;

      WattWiseCharts.renderLineChart(dashTrendChart, {
        labels: [], values: [],
        emptyMessage: 'No projected consumption trend yet. Add household appliances to compute your daily and 12-month projection.',
        ctaLabel: 'Add Appliance',
        onCta: () => navigateTo('appliances')
      });

      WattWiseCharts.renderBarChart(dashApplianceBarChart, {
        items: [],
        emptyMessage: 'No appliances registered yet. Add appliances to compare their monthly consumption.',
        ctaLabel: 'Go to Appliances',
        onCta: () => navigateTo('appliances')
      });

      dashHighestConsumer.textContent = '';
      dashHighestConsumer.append(createEmptyNotice('Add appliances to identify your highest energy-consuming load.'));
      dashExpenseOverview.textContent = '';
      dashExpenseOverview.append(createEmptyNotice('No expense estimates yet. Register appliances to calculate daily, monthly, and yearly bills.'));
      dashSavingsOverview.textContent = '';
      dashSavingsOverview.append(createEmptyNotice('Add appliances to generate rule-based energy savings recommendations.'));
      renderRecentActivity();
      return;
    }

    kpiTotalKwh.textContent = formatKwh(a.totalMonthlyKwh);
    kpiTotalKwhSub.textContent = `${formatKwh(a.totalDailyKwh)} / day · ${formatKwh(a.totalYearlyKwh)} / year`;
    kpiMonthlyBill.textContent = formatCurrency(a.totalMonthlyCost);
    kpiApplianceCount.textContent = String(a.appliances.length);

    const sorted = [...a.appliances].sort((x, y) => y.monthlyKwh - x.monthlyKwh);
    const highest = sorted[0];
    kpiApplianceCountSub.textContent = `Highest: ${highest.applianceName}`;

    const potKwh = rec ? rec.totalPotentialMonthlyKwhSaved : 0;
    const potCost = rec ? rec.totalPotentialMonthlyCostSaved : 0;
    kpiPotentialSavings.textContent = formatKwh(potKwh);
    kpiPotentialSavingsSub.textContent = `Est. ${formatCurrency(potCost)}/month saveable`;

    dashDailyKwh.textContent = formatKwh(a.totalDailyKwh);
    dashDailyCost.textContent = `${formatCurrency(a.totalDailyCost)} / day`;
    dashMonthlyKwh.textContent = formatKwh(a.totalMonthlyKwh);
    dashMonthlyCost.textContent = `${formatCurrency(a.totalMonthlyCost)} / month`;
    dashYearlyKwh.textContent = formatKwh(a.totalYearlyKwh);
    dashYearlyCost.textContent = `${formatCurrency(a.totalYearlyCost)} / year`;

    // Consistent 12-month estimated monthly consumption from Java totalMonthlyKwh (no fabricated seasonal/historical trend)
    const months = ['M1', 'M2', 'M3', 'M4', 'M5', 'M6', 'M7', 'M8', 'M9', 'M10', 'M11', 'M12'];
    const monthlyProjection = months.map(() => Number(a.totalMonthlyKwh));
    WattWiseCharts.renderLineChart(dashTrendChart, {
      labels: months,
      values: monthlyProjection,
      unit: 'kWh/month (est.)',
      decimals: 3,
      color: 'var(--accent-blue)'
    });

    WattWiseCharts.renderBarChart(dashApplianceBarChart, {
      items: sorted.map((item) => ({
        label: item.applianceName,
        value: item.monthlyKwh,
        formattedValue: `${formatKwh(item.monthlyKwh)} (${formatCurrency(item.monthlyCost)})`
      })),
      unit: 'kWh'
    });

    const highestShare = a.totalMonthlyKwh > 0 ? (highest.monthlyKwh / a.totalMonthlyKwh) * 100 : 0;
    dashHighestConsumer.textContent = '';
    dashHighestConsumer.append(
      createInsightStat('Appliance', highest.applianceName),
      createInsightStat('Share of Household Load', formatPct(highestShare)),
      createInsightStat('Monthly Consumption', formatKwh(highest.monthlyKwh)),
      createInsightStat('Monthly Cost', formatCurrency(highest.monthlyCost))
    );

    dashExpenseOverview.textContent = '';
    dashExpenseOverview.append(
      createInsightStat('Electricity Tariff', `${formatRate(a.tariffPerKwh)} / kWh`),
      createInsightStat('Daily Estimated Expense', formatCurrency(a.totalDailyCost)),
      createInsightStat('Monthly Estimated Expense', formatCurrency(a.totalMonthlyCost)),
      createInsightStat('Yearly Estimated Expense', formatCurrency(a.totalYearlyCost))
    );

    dashSavingsOverview.textContent = '';
    if (rec && rec.recommendations.length > 0) {
      const topRec = rec.recommendations[0];
      dashSavingsOverview.append(
        createInsightStat('Rule-Based Potential (Monthly)', `${formatKwh(rec.totalPotentialMonthlyKwhSaved)}`),
        createInsightStat('Estimated Bill Savings', `${formatCurrency(rec.totalPotentialMonthlyCostSaved)} / mo`),
        createInsightStat('Top Target Appliance', `${topRec.applianceName} (${topRec.currentHoursPerDay} → ${topRec.suggestedTargetHoursPerDay} hrs)`)
      );
    } else {
      dashSavingsOverview.append(createEmptyNotice('All registered appliances currently have 0 daily usage hours.'));
    }

    renderRecentActivity();
  };

  // --- View 2: Appliances Management & Quick Estimate ---
  const hhForm = document.getElementById('household-appliance-form');
  const hhFormHeading = document.getElementById('hh-form-heading');
  const hhSaveBtn = document.getElementById('hh-save-btn');
  const hhCancelEditBtn = document.getElementById('hh-cancel-edit-btn');
  const hhServerError = document.getElementById('hh-server-error');
  const appliancesSearchInput = document.getElementById('appliances-search');
  const appliancesCategoryFilter = document.getElementById('appliances-category-filter');
  const hhEmptyState = document.getElementById('hh-empty-state');
  const hhTableWrap = document.getElementById('hh-table-wrap');
  const hhTableBody = document.getElementById('hh-appliances-tbody');
  const hhTotalsSection = document.getElementById('hh-totals-section');
  const hhTotalDailyKwh = document.getElementById('hh-total-daily-kwh');
  const hhTotalDailyCost = document.getElementById('hh-total-daily-cost');
  const hhTotalMonthlyKwh = document.getElementById('hh-total-monthly-kwh');
  const hhTotalMonthlyCost = document.getElementById('hh-total-monthly-cost');
  const hhTotalYearlyKwh = document.getElementById('hh-total-yearly-kwh');
  const hhTotalYearlyCost = document.getElementById('hh-total-yearly-cost');
  const topbarSearchInput = document.getElementById('topbar-search-input');
  const topbarAddBtn = document.getElementById('topbar-add-btn');

  attachValidation(hhForm);

  const exitEditMode = () => {
    state.editingIndex = null;
    hhFormHeading.textContent = 'Add Household Appliance';
    hhSaveBtn.textContent = 'Add Appliance';
    hhCancelEditBtn.hidden = true;
    hhForm.reset();
    hhForm.category.value = 'Cooling';
    resetFormValidation(hhForm);
  };

  const enterEditMode = (index) => {
    const item = state.appliances[index];
    if (!item) return;
    state.editingIndex = index;
    hhFormHeading.textContent = 'Edit Household Appliance';
    hhSaveBtn.textContent = 'Save Changes';
    hhCancelEditBtn.hidden = false;
    hhForm.applianceName.value = item.applianceName;
    hhForm.category.value = VALID_CATEGORIES.has(item.category) ? item.category : 'Other';
    hhForm.powerWatts.value = item.powerWatts;
    hhForm.hoursPerDay.value = item.hoursPerDay;
    resetFormValidation(hhForm);
    setBanner(hhServerError, '');
    navigateTo('appliances');
    hhForm.applianceName.focus();
  };

  const renderAppliancesTable = () => {
    hhTableBody.textContent = '';
    const a = state.analysis;

    if (!a || a.appliances.length === 0) {
      hhEmptyState.hidden = false;
      hhEmptyState.querySelector('p').textContent =
        'No household appliances registered yet. Add your first appliance using the form to view consumption and costs.';
      hhTableWrap.hidden = true;
      hhTotalsSection.hidden = true;
      return;
    }

    const q = state.searchQuery.trim().toLowerCase();
    const catFilter = state.categoryFilter;

    const rows = a.appliances
      .map((item, index) => ({
        ...item,
        index,
        category: state.appliances[index]?.category || 'Other'
      }))
      .filter((item) => {
        const matchesName = !q || item.applianceName.toLowerCase().includes(q);
        const matchesCat = catFilter === 'ALL' || item.category === catFilter;
        return matchesName && matchesCat;
      });

    if (rows.length === 0) {
      hhEmptyState.hidden = false;
      hhEmptyState.querySelector('p').textContent = 'No appliances match your current search or category filter.';
      hhTableWrap.hidden = true;
    } else {
      hhEmptyState.hidden = true;
      hhTableWrap.hidden = false;

      rows.forEach((item) => {
        const sharePct = a.totalMonthlyKwh > 0 ? (item.monthlyKwh / a.totalMonthlyKwh) * 100 : 0;
        const isHigh = item.dailyKwh >= 3.0 || sharePct >= 35.0;

        const tr = document.createElement('tr');
        if (isHigh) tr.classList.add('is-high-consumer');

        const nameTd = document.createElement('td');
        const nameWrap = document.createElement('div');
        nameWrap.className = 'appliance-cell';
        const nameStrong = document.createElement('strong');
        nameStrong.textContent = item.applianceName;
        nameWrap.append(nameStrong);
        if (isHigh) {
          const badge = document.createElement('span');
          badge.className = 'badge badge-orange';
          badge.textContent = 'High Usage';
          nameWrap.append(badge);
        }
        nameTd.append(nameWrap);

        const catTd = document.createElement('td');
        const catBadge = document.createElement('span');
        catBadge.className = `badge ${categoryBadgeClass(item.category)}`;
        catBadge.textContent = item.category;
        catTd.append(catBadge);

        const actionsTd = document.createElement('td');
        const actionsWrap = document.createElement('div');
        actionsWrap.className = 'row-actions';

        const editBtn = document.createElement('button');
        editBtn.type = 'button';
        editBtn.className = 'table-btn';
        editBtn.textContent = 'Edit';
        editBtn.setAttribute('aria-label', `Edit ${item.applianceName}`);
        editBtn.addEventListener('click', () => enterEditMode(item.index));

        const deleteBtn = document.createElement('button');
        deleteBtn.type = 'button';
        deleteBtn.className = 'table-btn table-btn-danger';
        deleteBtn.textContent = 'Delete';
        deleteBtn.setAttribute('aria-label', `Delete ${item.applianceName}`);
        deleteBtn.addEventListener('click', () => handleDeleteAppliance(item.index));

        actionsWrap.append(editBtn, deleteBtn);
        actionsTd.append(actionsWrap);

        tr.append(
          nameTd,
          catTd,
          createCell(String(item.powerWatts), 'num'),
          createCell(String(item.hoursPerDay), 'num'),
          createCell(kwhFormatter.format(item.dailyKwh), 'num'),
          createCell(kwhFormatter.format(item.monthlyKwh), 'num'),
          createCell(kwhFormatter.format(item.yearlyKwh), 'num'),
          createCell(formatCurrency(item.monthlyCost), 'num'),
          actionsTd
        );
        hhTableBody.append(tr);
      });
    }

    hhTotalDailyKwh.textContent = formatKwh(a.totalDailyKwh);
    hhTotalDailyCost.textContent = formatCurrency(a.totalDailyCost);
    hhTotalMonthlyKwh.textContent = formatKwh(a.totalMonthlyKwh);
    hhTotalMonthlyCost.textContent = formatCurrency(a.totalMonthlyCost);
    hhTotalYearlyKwh.textContent = formatKwh(a.totalYearlyKwh);
    hhTotalYearlyCost.textContent = formatCurrency(a.totalYearlyCost);
    hhTotalsSection.hidden = false;
  };

  let isBusy = false;

  const handleDeleteAppliance = async (index) => {
    if (isBusy) return;
    const removed = state.appliances[index];
    if (!removed) return;
    setBanner(hhServerError, '');

    if (state.editingIndex === index) {
      exitEditMode();
    } else if (state.editingIndex !== null && state.editingIndex > index) {
      state.editingIndex -= 1;
    }

    const remaining = state.appliances.filter((_, i) => i !== index);
    isBusy = true;
    try {
      const res = await syncHouseholdAndRecommendations(remaining, state.tariffPerKwh);
      if (res.ok) {
        recordActivity(`Deleted appliance: ${removed.applianceName}`);
        flashGlobalStatus(`Removed "${removed.applianceName}" from household list.`);
      } else {
        setBanner(hhServerError, res.error);
      }
    } catch {
      setBanner(hhServerError, 'Network error while contacting the WattWise Java backend.');
    } finally {
      isBusy = false;
    }
  };

  hhCancelEditBtn.addEventListener('click', () => {
    setBanner(hhServerError, '');
    exitEditMode();
  });

  hhForm.addEventListener('submit', async (event) => {
    event.preventDefault();
    if (isBusy) return;
    setBanner(hhServerError, '');

    if (!validateFormFields(hhForm)) return;

    const entry = {
      applianceName: hhForm.applianceName.value.trim(),
      category: VALID_CATEGORIES.has(hhForm.category.value) ? hhForm.category.value : 'Other',
      powerWatts: Number(hhForm.powerWatts.value),
      hoursPerDay: Number(hhForm.hoursPerDay.value)
    };

    const wasEditing = state.editingIndex !== null;
    const candidate = wasEditing
      ? state.appliances.map((item, idx) => (idx === state.editingIndex ? entry : item))
      : [...state.appliances, entry];

    isBusy = true;
    hhSaveBtn.disabled = true;
    hhSaveBtn.textContent = wasEditing ? 'Saving...' : 'Adding...';

    try {
      const res = await syncHouseholdAndRecommendations(candidate, state.tariffPerKwh);
      if (!res.ok) {
        setBanner(hhServerError, res.error);
        return;
      }
      recordActivity(
        wasEditing
          ? `Updated ${entry.applianceName} (${entry.powerWatts} W, ${entry.hoursPerDay} hrs/day)`
          : `Added ${entry.applianceName} (${entry.powerWatts} W, ${entry.hoursPerDay} hrs/day)`
      );
      flashGlobalStatus(wasEditing ? `Updated "${entry.applianceName}".` : `Added "${entry.applianceName}".`);
      exitEditMode();
    } catch {
      setBanner(hhServerError, 'Network error while contacting the WattWise Java backend.');
    } finally {
      isBusy = false;
      hhSaveBtn.disabled = false;
      if (state.editingIndex === null) {
        hhSaveBtn.textContent = 'Add Appliance';
      } else {
        hhSaveBtn.textContent = 'Save Changes';
      }
    }
  });

  appliancesSearchInput.addEventListener('input', (e) => {
    state.searchQuery = e.target.value;
    topbarSearchInput.value = e.target.value;
    renderAppliancesTable();
  });

  appliancesCategoryFilter.addEventListener('change', (e) => {
    state.categoryFilter = e.target.value;
    renderAppliancesTable();
  });

  topbarSearchInput.addEventListener('input', (e) => {
    state.searchQuery = e.target.value;
    appliancesSearchInput.value = e.target.value;
    renderAppliancesTable();
    if (e.target.value.trim() && state.activeView !== 'appliances') {
      navigateTo('appliances');
    }
  });

  topbarAddBtn.addEventListener('click', () => {
    navigateTo('appliances');
    hhForm.applianceName.focus();
  });

  // Quick Single-Appliance Calculator (POST /api/analyze)
  const singleForm = document.getElementById('analyze-form');
  const analyzeBtn = document.getElementById('analyze-btn');
  const serverError = document.getElementById('server-error');
  const resultSection = document.getElementById('result-section');
  const resultSummary = document.getElementById('result-summary');
  const dailyKwhEl = document.getElementById('daily-kwh');
  const monthlyKwhEl = document.getElementById('monthly-kwh');
  const yearlyKwhEl = document.getElementById('yearly-kwh');
  const dailyCostEl = document.getElementById('daily-cost');
  const monthlyCostEl = document.getElementById('monthly-cost');
  const yearlyCostEl = document.getElementById('yearly-cost');

  attachValidation(singleForm);

  singleForm.addEventListener('reset', () => {
    setBanner(serverError, '');
    resultSection.hidden = true;
    setTimeout(() => resetFormValidation(singleForm));
  });

  singleForm.addEventListener('submit', async (event) => {
    event.preventDefault();
    setBanner(serverError, '');
    if (!validateFormFields(singleForm)) return;

    const payload = {
      applianceName: singleForm.applianceName.value.trim(),
      powerWatts: Number(singleForm.powerWatts.value),
      hoursPerDay: Number(singleForm.hoursPerDay.value),
      tariffPerKwh: Number(singleForm.tariffPerKwh.value)
    };

    analyzeBtn.disabled = true;
    analyzeBtn.textContent = 'Calculating...';

    try {
      const response = await fetch('/api/analyze', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });
      const data = await response.json();
      if (!response.ok) {
        setBanner(serverError, data.error || 'Unable to calculate estimate.');
        return;
      }
      resultSummary.textContent =
        `${data.applianceName} (${data.powerWatts} W, ${data.hoursPerDay} hrs/day at ${formatRate(data.tariffPerKwh)}/kWh)`;
      dailyKwhEl.textContent = formatKwh(data.dailyKwh);
      monthlyKwhEl.textContent = formatKwh(data.monthlyKwh);
      yearlyKwhEl.textContent = formatKwh(data.yearlyKwh);
      dailyCostEl.textContent = formatCurrency(data.dailyCost);
      monthlyCostEl.textContent = formatCurrency(data.monthlyCost);
      yearlyCostEl.textContent = formatCurrency(data.yearlyCost);
      resultSection.hidden = false;
    } catch {
      setBanner(serverError, 'Network error while contacting the WattWise Java backend.');
    } finally {
      analyzeBtn.disabled = false;
      analyzeBtn.textContent = 'Calculate Estimate';
    }
  });

  // --- View 3: Energy Analytics ---
  const periodButtons = [...document.querySelectorAll('.seg-btn[data-period]')];
  const distButtons = [...document.querySelectorAll('.seg-btn[data-dist]')];
  const analyticsPeriodTitle = document.getElementById('analytics-period-chart-title');
  const analyticsHighestBadge = document.getElementById('analytics-highest-badge');
  const analyticsPeriodChart = document.getElementById('analytics-period-chart');
  const analyticsDistChart = document.getElementById('analytics-distribution-chart');
  const analyticsDailyChart = document.getElementById('analytics-daily-chart');
  const analyticsYearlyChart = document.getElementById('analytics-yearly-chart');
  const analyticsBreakdownEmpty = document.getElementById('analytics-breakdown-empty');
  const analyticsBreakdownWrap = document.getElementById('analytics-breakdown-wrap');
  const analyticsBreakdownBody = document.getElementById('analytics-breakdown-tbody');
  const advSummaryStrip = document.getElementById('adv-summary-strip');
  const advAvgDaily = document.getElementById('adv-avg-daily');
  const advAvgMonthly = document.getElementById('adv-avg-monthly');
  const advAvgCost = document.getElementById('adv-avg-cost');
  const advHighestAppliance = document.getElementById('adv-highest-appliance');
  const advHighestShare = document.getElementById('adv-highest-share');
  const advTop3Label = document.getElementById('adv-top3-label');
  const advTop3Share = document.getElementById('adv-top3-share');
  const advTop3Kwh = document.getElementById('adv-top3-kwh');
  const advRankingEmpty = document.getElementById('adv-ranking-empty');
  const advRankingWrap = document.getElementById('adv-ranking-wrap');
  const advRankingBody = document.getElementById('adv-ranking-tbody');
  const advCategoryEmpty = document.getElementById('adv-category-empty');
  const advCategoryList = document.getElementById('adv-category-list');
  const advInsightsContainer = document.getElementById('adv-insights-container');

  const renderAdvancedEnergyAnalysis = () => {
    const adv = state.advancedAnalysis;
    if (!adv || !adv.applianceRankings || adv.applianceRankings.length === 0) {
      advSummaryStrip.hidden = true;
      advRankingEmpty.hidden = false;
      advRankingWrap.hidden = true;
      advCategoryEmpty.hidden = false;
      advCategoryList.hidden = true;
      advInsightsContainer.textContent = '';
      advInsightsContainer.append(
        createEmptyNotice('Add household appliances to generate automatic energy insights.')
      );
      return;
    }

    const s = adv.summary;
    advSummaryStrip.hidden = false;
    advAvgDaily.textContent = formatKwh(s.averageDailyKwhPerAppliance);
    advAvgMonthly.textContent = formatKwh(s.averageMonthlyKwhPerAppliance);
    advAvgCost.textContent = `${formatCurrency(s.averageMonthlyCostPerAppliance)} / appliance / mo`;
    advHighestAppliance.textContent = s.highestConsumingAppliance;
    advHighestShare.textContent = `${formatPct(s.highestConsumingSharePercent)} of household load`;
    advTop3Label.textContent = s.topNCount < 3
      ? `Top ${s.topNCount} Appliance${s.topNCount === 1 ? '' : 's'} Share`
      : 'Top 3 Appliances Share';
    advTop3Share.textContent = formatPct(s.topThreeSharePercent);
    advTop3Kwh.textContent = `${formatKwh(s.topThreeMonthlyKwh)} / month`;

    advRankingEmpty.hidden = true;
    advRankingWrap.hidden = false;
    advRankingBody.textContent = '';

    adv.applianceRankings.forEach((item) => {
      const tr = document.createElement('tr');

      const rankTd = document.createElement('td');
      const rankPill = document.createElement('span');
      rankPill.className = `rank-pill ${item.rank === 1 ? 'rank-top' : ''}`;
      rankPill.textContent = `#${item.rank}`;
      rankTd.append(rankPill);

      const catTd = document.createElement('td');
      const catBadge = document.createElement('span');
      catBadge.className = `badge ${categoryBadgeClass(item.category)}`;
      catBadge.textContent = item.category;
      catTd.append(catBadge);

      const shareTd = document.createElement('td');
      shareTd.className = 'num';
      const shareWrap = document.createElement('div');
      shareWrap.className = 'share-bar-cell';
      const track = document.createElement('div');
      track.className = 'share-bar-track';
      const fill = document.createElement('div');
      fill.className = 'share-bar-fill';
      fill.style.width = `${Math.min(100, Math.max(0, item.sharePercent))}%`;
      track.append(fill);
      const pctText = document.createElement('span');
      pctText.textContent = formatPct(item.sharePercent);
      shareWrap.append(track, pctText);
      shareTd.append(shareWrap);

      tr.append(
        rankTd,
        createCell(item.applianceName),
        catTd,
        createCell(kwhFormatter.format(item.monthlyKwh), 'num'),
        createCell(formatCurrency(item.monthlyCost), 'num'),
        shareTd
      );
      advRankingBody.append(tr);
    });

    advCategoryEmpty.hidden = true;
    advCategoryList.hidden = false;
    advCategoryList.textContent = '';

    adv.categoryBreakdown.forEach((cat) => {
      const card = document.createElement('div');
      card.className = 'adv-category-card';

      const top = document.createElement('div');
      top.className = 'adv-category-top';
      const badge = document.createElement('span');
      badge.className = `badge ${categoryBadgeClass(cat.category)}`;
      badge.textContent = `${cat.category} (${cat.applianceCount})`;
      const shareStrong = document.createElement('strong');
      shareStrong.textContent = `${formatPct(cat.sharePercent)} · ${formatKwh(cat.monthlyKwh)}`;
      top.append(badge, shareStrong);

      const bar = document.createElement('div');
      bar.className = 'adv-category-bar';
      const fill = document.createElement('div');
      fill.className = 'adv-category-fill';
      fill.style.width = `${Math.min(100, Math.max(0, cat.sharePercent))}%`;
      bar.append(fill);

      const metrics = document.createElement('div');
      metrics.className = 'adv-category-metrics';
      const dailySpan = document.createElement('span');
      dailySpan.textContent = `Daily: ${formatKwh(cat.dailyKwh)}`;
      const yearlySpan = document.createElement('span');
      yearlySpan.textContent = `Yearly: ${formatKwh(cat.yearlyKwh)}`;
      const costSpan = document.createElement('span');
      costSpan.textContent = `Monthly Cost: ${formatCurrency(cat.monthlyCost)}`;
      metrics.append(dailySpan, yearlySpan, costSpan);

      card.append(top, bar, metrics);
      advCategoryList.append(card);
    });

    advInsightsContainer.textContent = '';
    adv.insights.forEach((text) => {
      const row = document.createElement('div');
      row.className = 'adv-insight-item';
      const dot = document.createElement('span');
      dot.className = 'adv-insight-dot';
      dot.setAttribute('aria-hidden', 'true');
      const p = document.createElement('span');
      p.textContent = text;
      row.append(dot, p);
      advInsightsContainer.append(row);
    });
  };

  const renderAnalytics = () => {
    const a = state.analysis;
    if (!a || a.appliances.length === 0) {
      analyticsHighestBadge.textContent = 'Highest Consumer: —';
      WattWiseCharts.renderBarChart(analyticsPeriodChart, {
        items: [],
        emptyMessage: 'Add appliances to view daily, monthly, and yearly consumption analytics.'
      });
      WattWiseCharts.renderDonutChart(analyticsDistChart, {
        items: [],
        emptyMessage: 'Add appliances to view energy share distribution.'
      });
      WattWiseCharts.renderBarChart(analyticsDailyChart, {
        items: [],
        emptyMessage: 'No daily appliance data yet.'
      });
      WattWiseCharts.renderBarChart(analyticsYearlyChart, {
        items: [],
        emptyMessage: 'No yearly appliance data yet.'
      });
      analyticsBreakdownEmpty.hidden = false;
      analyticsBreakdownWrap.hidden = true;
      renderAdvancedEnergyAnalysis();
      return;
    }

    const sorted = [...a.appliances].sort((x, y) => y.monthlyKwh - x.monthlyKwh);
    const highest = sorted[0];
    const highestShare = a.totalMonthlyKwh > 0 ? (highest.monthlyKwh / a.totalMonthlyKwh) * 100 : 0;
    analyticsHighestBadge.textContent = `Highest Consumer: ${highest.applianceName} (${formatPct(highestShare)})`;

    const periodConfig = {
      daily: {
        shortLabel: 'Daily',
        title: 'Daily Consumption by Appliance (kWh)',
        getTotal: () => a.totalDailyKwh,
        getValue: (it) => it.dailyKwh,
        getCost: (it) => it.dailyCost
      },
      monthly: {
        shortLabel: 'Monthly',
        title: 'Monthly Consumption by Appliance (30 days, kWh)',
        getTotal: () => a.totalMonthlyKwh,
        getValue: (it) => it.monthlyKwh,
        getCost: (it) => it.monthlyCost
      },
      yearly: {
        shortLabel: 'Yearly',
        title: 'Yearly Consumption Overview by Appliance (365 days, kWh)',
        getTotal: () => a.totalYearlyKwh,
        getValue: (it) => it.yearlyKwh,
        getCost: (it) => it.yearlyCost
      }
    }[state.analyticsPeriod];

    analyticsPeriodTitle.textContent = periodConfig.title;
    WattWiseCharts.renderBarChart(analyticsPeriodChart, {
      items: sorted.map((it) => ({
        label: it.applianceName,
        value: periodConfig.getValue(it),
        formattedValue: `${formatKwh(periodConfig.getValue(it))} · ${formatCurrency(periodConfig.getCost(it))}`
      })),
      unit: 'kWh'
    });

    const distSubtitle = analyticsDistChart.closest('.chart-panel')?.querySelector('.panel-subtitle');
    if (distSubtitle) {
      distSubtitle.textContent = state.distributionMode === 'category'
        ? `Percentage share by category (${periodConfig.shortLabel})`
        : `Percentage share by appliance (${periodConfig.shortLabel})`;
    }

    if (state.distributionMode === 'category') {
      const byCategory = new Map();
      a.appliances.forEach((it, idx) => {
        const cat = state.appliances[idx]?.category || 'Other';
        byCategory.set(cat, (byCategory.get(cat) || 0) + periodConfig.getValue(it));
      });
      const categoryItems = [...byCategory.entries()]
        .map(([label, value]) => ({ label, value }))
        .sort((x, y) => y.value - x.value);
      WattWiseCharts.renderDonutChart(analyticsDistChart, {
        items: categoryItems,
        centerLabel: periodConfig.shortLabel,
        centerValue: formatKwh(periodConfig.getTotal()),
        decimals: 3,
        unit: 'kWh'
      });
    } else {
      WattWiseCharts.renderDonutChart(analyticsDistChart, {
        items: sorted.map((it) => ({ label: it.applianceName, value: periodConfig.getValue(it) })),
        centerLabel: periodConfig.shortLabel,
        centerValue: formatKwh(periodConfig.getTotal()),
        decimals: 3,
        unit: 'kWh'
      });
    }

    WattWiseCharts.renderBarChart(analyticsDailyChart, {
      items: sorted.map((it) => ({
        label: it.applianceName,
        value: it.dailyKwh,
        formattedValue: `${formatKwh(it.dailyKwh)} (${formatCurrency(it.dailyCost)})`
      })),
      unit: 'kWh',
      palette: ['var(--accent-emerald)', 'var(--accent-blue)', 'var(--accent-purple)', 'var(--accent-orange)']
    });

    WattWiseCharts.renderBarChart(analyticsYearlyChart, {
      items: sorted.map((it) => ({
        label: it.applianceName,
        value: it.yearlyKwh,
        formattedValue: `${formatKwh(it.yearlyKwh)} (${formatCurrency(it.yearlyCost)})`
      })),
      unit: 'kWh',
      palette: ['var(--accent-purple)', 'var(--accent-orange)', 'var(--accent-blue)', 'var(--accent-emerald)']
    });

    analyticsBreakdownEmpty.hidden = true;
    analyticsBreakdownWrap.hidden = false;
    analyticsBreakdownBody.textContent = '';

    a.appliances.forEach((item, idx) => {
      const cat = state.appliances[idx]?.category || 'Other';
      const share = a.totalMonthlyKwh > 0 ? (item.monthlyKwh / a.totalMonthlyKwh) * 100 : 0;
      const tr = document.createElement('tr');
      const catTd = document.createElement('td');
      const catBadge = document.createElement('span');
      catBadge.className = `badge ${categoryBadgeClass(cat)}`;
      catBadge.textContent = cat;
      catTd.append(catBadge);

      tr.append(
        createCell(item.applianceName),
        catTd,
        createCell(formatPct(share), 'num'),
        createCell(kwhFormatter.format(item.dailyKwh), 'num'),
        createCell(kwhFormatter.format(item.monthlyKwh), 'num'),
        createCell(kwhFormatter.format(item.yearlyKwh), 'num'),
        createCell(formatCurrency(item.dailyCost), 'num'),
        createCell(formatCurrency(item.monthlyCost), 'num'),
        createCell(formatCurrency(item.yearlyCost), 'num')
      );
      analyticsBreakdownBody.append(tr);
    });
    renderAdvancedEnergyAnalysis();
  };

  periodButtons.forEach((btn) => {
    btn.addEventListener('click', () => {
      state.analyticsPeriod = btn.dataset.period;
      periodButtons.forEach((b) => b.classList.toggle('is-active', b === btn));
      renderAnalytics();
    });
  });

  distButtons.forEach((btn) => {
    btn.addEventListener('click', () => {
      state.distributionMode = btn.dataset.dist;
      distButtons.forEach((b) => b.classList.toggle('is-active', b === btn));
      renderAnalytics();
    });
  });

  // --- View 4: Savings Simulator & Rule-Based Recommendations ---
  const simEmptyState = document.getElementById('sim-empty-state');
  const simForm = document.getElementById('savings-form');
  const simApplianceSelect = document.getElementById('sim-appliance');
  const simCurrentHours = document.getElementById('sim-current-hours');
  const simTargetInput = document.getElementById('sim-targetHours');
  const simTargetErrorText = document.getElementById('sim-targetHours-error-text');
  const simServerError = document.getElementById('sim-server-error');
  const simSubmitBtn = document.getElementById('sim-submit-btn');
  const simResultSection = document.getElementById('sim-result-section');
  const simResultSummary = document.getElementById('sim-result-summary');
  const simReductionPct = document.getElementById('sim-reduction-pct');
  const simMonthlyKwhSaved = document.getElementById('sim-monthly-kwh-saved');
  const simMonthlyCostSaved = document.getElementById('sim-monthly-cost-saved');
  const simYearlyCostSaved = document.getElementById('sim-yearly-cost-saved');
  const simComparisonChart = document.getElementById('sim-comparison-chart');
  const simComparisonBody = document.getElementById('sim-comparison-tbody');
  const recommendationsContainer = document.getElementById('recommendations-container');

  attachValidation(simForm);

  const getSelectedSimAppliance = () => {
    const idx = Number(simApplianceSelect.value);
    if (!Number.isInteger(idx) || idx < 0 || idx >= state.appliances.length) return null;
    return state.appliances[idx];
  };

  const updateSimulatorSelection = () => {
    const selected = getSelectedSimAppliance();
    setBanner(simServerError, '');
    simResultSection.hidden = true;

    if (!selected) {
      simCurrentHours.textContent = '—';
      simTargetInput.max = '24';
      simTargetErrorText.textContent = 'Enter a target between 0 and current hours.';
      return;
    }

    simCurrentHours.textContent = `${selected.hoursPerDay} hrs/day (${selected.powerWatts} W)`;
    simTargetInput.max = String(selected.hoursPerDay);
    simTargetErrorText.textContent = `Enter a target between 0 and ${selected.hoursPerDay} hours per day.`;
    resetFormValidation(simForm);
  };

  const refreshSimulatorOptions = () => {
    const prev = simApplianceSelect.value;
    simApplianceSelect.textContent = '';

    if (state.appliances.length === 0) {
      simEmptyState.hidden = false;
      simForm.hidden = true;
      simResultSection.hidden = true;
      setBanner(simServerError, '');
      return;
    }

    simEmptyState.hidden = true;
    simForm.hidden = false;

    state.appliances.forEach((item, index) => {
      const option = document.createElement('option');
      option.value = String(index);
      option.textContent = `${item.applianceName} (${item.powerWatts} W — ${item.hoursPerDay} hrs/day)`;
      simApplianceSelect.append(option);
    });

    const parsedPrev = Number(prev);
    simApplianceSelect.value =
      prev !== '' && Number.isInteger(parsedPrev) && parsedPrev >= 0 && parsedPrev < state.appliances.length
        ? prev
        : '0';

    updateSimulatorSelection();
  };

  simApplianceSelect.addEventListener('change', updateSimulatorSelection);

  const renderSavingsResult = (data) => {
    simResultSummary.textContent =
      `${data.applianceName} (${data.powerWatts} W): reducing usage from ${data.currentHoursPerDay} hrs/day to ` +
      `${data.targetHoursPerDay} hrs/day at ${formatRate(data.tariffPerKwh)}/kWh`;

    simReductionPct.textContent = formatPct(data.reductionPercent);
    simMonthlyKwhSaved.textContent = formatKwh(data.monthlyKwhSaved);
    simMonthlyCostSaved.textContent = formatCurrency(data.monthlyCostSaved);
    simYearlyCostSaved.textContent = formatCurrency(data.yearlyCostSaved);

    WattWiseCharts.renderBarChart(simComparisonChart, {
      items: [
        {
          label: 'Current Monthly',
          value: data.originalMonthlyKwh,
          color: 'var(--accent-blue)',
          formattedValue: `${formatKwh(data.originalMonthlyKwh)} (${formatCurrency(data.originalMonthlyCost)})`
        },
        {
          label: 'Target Monthly',
          value: data.reducedMonthlyKwh,
          color: 'var(--accent-emerald)',
          formattedValue: `${formatKwh(data.reducedMonthlyKwh)} (${formatCurrency(data.reducedMonthlyCost)})`
        },
        {
          label: 'Monthly Saved',
          value: data.monthlyKwhSaved,
          color: 'var(--accent-orange)',
          formattedValue: `${formatKwh(data.monthlyKwhSaved)} (${formatCurrency(data.monthlyCostSaved)})`
        }
      ],
      unit: 'kWh'
    });

    simComparisonBody.textContent = '';
    const rows = [
      ['Daily Usage (hrs/day)', `${data.currentHoursPerDay} hrs`, `${data.targetHoursPerDay} hrs`, `${formatPct(data.reductionPercent)} reduction`],
      ['Daily Energy', formatKwh(data.originalDailyKwh), formatKwh(data.reducedDailyKwh), formatKwh(data.dailyKwhSaved)],
      ['Monthly Energy (30 days)', formatKwh(data.originalMonthlyKwh), formatKwh(data.reducedMonthlyKwh), formatKwh(data.monthlyKwhSaved)],
      ['Yearly Energy (365 days)', formatKwh(data.originalYearlyKwh), formatKwh(data.reducedYearlyKwh), formatKwh(data.yearlyKwhSaved)],
      ['Daily Cost', formatCurrency(data.originalDailyCost), formatCurrency(data.reducedDailyCost), formatCurrency(data.dailyCostSaved)],
      ['Monthly Cost (30 days)', formatCurrency(data.originalMonthlyCost), formatCurrency(data.reducedMonthlyCost), formatCurrency(data.monthlyCostSaved)],
      ['Yearly Cost (365 days)', formatCurrency(data.originalYearlyCost), formatCurrency(data.reducedYearlyCost), formatCurrency(data.yearlyCostSaved)]
    ];

    rows.forEach(([label, cur, tgt, sav]) => {
      const tr = document.createElement('tr');
      tr.append(createCell(label), createCell(cur, 'num'), createCell(tgt, 'num'), createCell(sav, 'num'));
      simComparisonBody.append(tr);
    });

    simResultSection.hidden = false;
  };

  const runSimulationRequest = async (appliance, targetHours) => {
    setBanner(simServerError, '');
    simSubmitBtn.disabled = true;
    simSubmitBtn.textContent = 'Simulating...';

    try {
      const response = await fetch('/api/savings', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          applianceName: appliance.applianceName,
          powerWatts: Number(appliance.powerWatts),
          currentHoursPerDay: Number(appliance.hoursPerDay),
          targetHoursPerDay: Number(targetHours),
          tariffPerKwh: Number(state.tariffPerKwh)
        })
      });
      const data = await response.json();
      if (!response.ok) {
        setBanner(simServerError, data.error || 'Unable to simulate energy savings.');
        return;
      }
      state.latestSimulation = data;
      renderSavingsResult(data);
      recordActivity(`Simulated ${data.applianceName}: ${data.currentHoursPerDay} → ${data.targetHoursPerDay} hrs/day (saves ${formatCurrency(data.monthlyCostSaved)}/mo)`);
    } catch {
      setBanner(simServerError, 'Network error while contacting the WattWise Java backend.');
    } finally {
      simSubmitBtn.disabled = false;
      simSubmitBtn.textContent = 'Simulate Savings';
    }
  };

  simForm.addEventListener('submit', async (event) => {
    event.preventDefault();
    const selected = getSelectedSimAppliance();
    if (!selected) {
      setBanner(simServerError, 'Select a valid household appliance first.');
      return;
    }
    if (!validateFormFields(simForm)) return;
    await runSimulationRequest(selected, simTargetInput.value);
  });

  const renderRecommendations = () => {
    recommendationsContainer.textContent = '';
    const rec = state.recommendations;
    if (!rec || rec.recommendations.length === 0) {
      recommendationsContainer.append(
        createEmptyNotice('Add appliances with positive daily usage hours to generate rule-based energy recommendations.')
      );
      return;
    }

    rec.recommendations.forEach((item) => {
      const card = document.createElement('div');
      card.className = `rec-card rec-severity-${item.severity === 'high' ? 'high' : item.severity === 'medium' ? 'medium' : 'low'}`;

      const top = document.createElement('div');
      top.className = 'rec-top';
      const title = document.createElement('h3');
      title.textContent = item.title;
      const sev = document.createElement('span');
      sev.className = `badge ${item.severity === 'high' ? 'badge-orange' : item.severity === 'medium' ? 'badge-blue' : 'badge-emerald'}`;
      sev.textContent = `${item.severity.toUpperCase()} IMPACT`;
      top.append(title, sev);

      const desc = document.createElement('p');
      desc.textContent = item.description;

      const impact = document.createElement('div');
      impact.className = 'rec-impact';

      const metricsWrap = document.createElement('div');
      metricsWrap.className = 'rec-metrics-pills';

      const makeMetric = (label, val, accentClass) => {
        const box = document.createElement('div');
        box.className = 'rec-metric-item';
        const lbl = document.createElement('span');
        lbl.textContent = label;
        const strong = document.createElement('strong');
        if (accentClass) strong.className = accentClass;
        strong.textContent = val;
        box.append(lbl, strong);
        return box;
      };

      metricsWrap.append(
        makeMetric('Suggested Target', `${item.currentHoursPerDay} → ${item.suggestedTargetHoursPerDay} hrs/day`),
        makeMetric('Monthly Energy Saved', `${formatKwh(item.monthlyKwhSaved)}`),
        makeMetric('Monthly Savings', formatCurrency(item.monthlyCostSaved), 'rec-cost-accent'),
        makeMetric('Yearly Savings', formatCurrency(item.yearlyCostSaved), 'rec-cost-accent')
      );

      const simBtn = document.createElement('button');
      simBtn.type = 'button';
      simBtn.className = 'primary-btn rec-sim-btn';
      simBtn.textContent = 'Simulate This';
      simBtn.addEventListener('click', () => {
        let idx = state.appliances.findIndex(
          (a) => a.applianceName === item.applianceName && Number(a.hoursPerDay) === Number(item.currentHoursPerDay)
        );
        if (idx < 0) {
          idx = state.appliances.findIndex((a) => a.applianceName === item.applianceName);
        }
        if (idx >= 0) {
          simApplianceSelect.value = String(idx);
          updateSimulatorSelection();
          simTargetInput.value = String(item.suggestedTargetHoursPerDay);
          runSimulationRequest(state.appliances[idx], item.suggestedTargetHoursPerDay);
        }
      });

      impact.append(metricsWrap, simBtn);
      card.append(top, desc, impact);
      recommendationsContainer.append(card);
    });
  };

  // --- View: Intelligent Appliance Scheduling (POST /api/schedule) ---
  const schedEmptyState = document.getElementById('sched-empty-state');
  const schedWorkspace = document.getElementById('sched-workspace');
  const schedExclusiveToggle = document.getElementById('sched-exclusive-toggle');
  const schedResetBtn = document.getElementById('sched-reset-btn');
  const schedGenerateBtn = document.getElementById('sched-generate-btn');
  const schedCapacityBanner = document.getElementById('sched-capacity-banner');
  const schedServerError = document.getElementById('sched-server-error');
  const schedStaleNotice = document.getElementById('sched-stale-notice');
  const schedPreferencesBody = document.getElementById('sched-preferences-tbody');
  const schedResultsArea = document.getElementById('sched-results-area');
  const schedKpiCount = document.getElementById('sched-kpi-count');
  const schedKpiMode = document.getElementById('sched-kpi-mode');
  const schedKpiDailyKwh = document.getElementById('sched-kpi-daily-kwh');
  const schedKpiMonthlyKwh = document.getElementById('sched-kpi-monthly-kwh');
  const schedKpiDailyCost = document.getElementById('sched-kpi-daily-cost');
  const schedKpiMonthlyCost = document.getElementById('sched-kpi-monthly-cost');
  const schedKpiDiff = document.getElementById('sched-kpi-diff');
  const schedKpiDiffSub = document.getElementById('sched-kpi-diff-sub');
  const schedConflictsPanel = document.getElementById('sched-conflicts-panel');
  const schedConflictsList = document.getElementById('sched-conflicts-list');
  const schedTimelineContainer = document.getElementById('sched-timeline-container');
  const schedTariffBadge = document.getElementById('sched-tariff-badge');
  const schedResultBody = document.getElementById('sched-result-tbody');

  const VALID_PRIORITIES = new Set(['HIGH', 'MEDIUM', 'LOW']);
  const VALID_WINDOW_MODES = new Set(['flexible', 'fixed', 'continuous']);
  const CONTINUOUS_NAME_RE = /\b(fridge|refrigerator|freezer|deep\s*freeze|router|modem|wi-?fi|cctv|security\s*cam|camera|aquarium|nas|server|purifier|ups|inverter)\b/i;

  const persistSchedulePrefs = () => {
    writeJsonStorage(STORAGE_KEYS.SCHEDULE_PREFS, {
      schemaVersion: 2,
      exclusiveScheduling: state.exclusiveScheduling,
      prefs: state.schedulePrefs
    });
  };

  const clearSavedScheduleResult = () => {
    try {
      localStorage.removeItem(STORAGE_KEYS.SCHEDULE_RESULT);
    } catch {
      // Ignore storage errors
    }
  };

  const buildScheduleInputSnapshot = () => {
    const keys = buildApplianceScheduleKeys(state.appliances);
    return {
      tariffPerKwh: Number(state.tariffPerKwh),
      exclusiveOperation: Boolean(state.exclusiveScheduling),
      appliances: state.appliances.map((item, idx) => {
        const pref = normalizeSchedulePref(state.schedulePrefs[keys[idx]], item);
        return {
          applianceName: String(item.applianceName || '').trim(),
          category: VALID_CATEGORIES.has(item.category) ? item.category : 'Other',
          powerWatts: Number(item.powerWatts),
          hoursPerDay: Number(item.hoursPerDay),
          priority: pref.priority,
          preferredStartTime: pref.windowMode === 'continuous' ? '00:00' : pref.preferredStartTime,
          preferredEndTime: pref.windowMode === 'continuous' ? '24:00' : pref.preferredEndTime,
          requiredDurationHours: pref.requiredDurationHours === '' ? null : Number(pref.requiredDurationHours),
          windowMode: pref.windowMode
        };
      })
    };
  };

  const snapshotsMatch = (saved, current) => {
    if (!saved || !current || typeof saved !== 'object' || typeof current !== 'object') return false;
    if (Number(saved.tariffPerKwh) !== Number(current.tariffPerKwh)) return false;
    if (Boolean(saved.exclusiveOperation) !== Boolean(current.exclusiveOperation)) return false;
    if (!Array.isArray(saved.appliances) || !Array.isArray(current.appliances)) return false;
    if (saved.appliances.length === 0 || saved.appliances.length !== current.appliances.length) return false;

    for (let i = 0; i < current.appliances.length; i++) {
      const a = saved.appliances[i];
      const b = current.appliances[i];
      if (!a || !b || typeof a !== 'object') return false;
      if (a.applianceName !== b.applianceName) return false;
      if (a.category !== b.category) return false;
      if (Number(a.powerWatts) !== Number(b.powerWatts)) return false;
      if (Number(a.hoursPerDay) !== Number(b.hoursPerDay)) return false;
      if (a.priority !== b.priority) return false;
      if (a.preferredStartTime !== b.preferredStartTime) return false;
      if (a.preferredEndTime !== b.preferredEndTime) return false;
      if (Number(a.requiredDurationHours) !== Number(b.requiredDurationHours)) return false;
      if (a.windowMode !== b.windowMode) return false;
    }
    return true;
  };

  const isValidScheduleResultPayload = (result, expectedApplianceCount) => {
    if (!result || typeof result !== 'object' || Array.isArray(result)) return false;
    if (!Number.isFinite(result.tariffPerKwh)) return false;
    if (typeof result.exclusiveOperation !== 'boolean') return false;
    if (!Number.isInteger(result.scheduledCount) || result.scheduledCount < 0) return false;
    if (!Number.isInteger(result.unscheduledCount) || result.unscheduledCount < 0) return false;
    if (!Number.isFinite(result.totalScheduledDailyKwh) || !Number.isFinite(result.totalScheduledMonthlyKwh)) return false;
    if (!Number.isFinite(result.totalScheduledDailyCost) || !Number.isFinite(result.totalScheduledMonthlyCost)) return false;
    if (!Array.isArray(result.conflictWarnings) || !Array.isArray(result.scheduledAppliances)) return false;
    if (result.scheduledAppliances.length !== expectedApplianceCount) return false;

    return result.scheduledAppliances.every((item) => (
      item && typeof item === 'object'
      && typeof item.applianceName === 'string' && item.applianceName.trim().length > 0
      && typeof item.priority === 'string'
      && typeof item.startTime === 'string'
      && typeof item.endTime === 'string'
      && Number.isFinite(item.powerWatts)
      && Number.isFinite(item.durationHours)
      && Number.isFinite(item.dailyKwh)
      && Number.isFinite(item.monthlyKwh)
      && Number.isFinite(item.dailyCost)
      && Number.isFinite(item.monthlyCost)
    ));
  };

  const persistScheduleResult = (resultData) => {
    writeJsonStorage(STORAGE_KEYS.SCHEDULE_RESULT, {
      schemaVersion: 2,
      savedAt: new Date().toISOString(),
      snapshot: buildScheduleInputSnapshot(),
      result: resultData
    });
  };

  const invalidateScheduleResult = (reasonMessage = 'Your scheduling settings changed. Generate a new schedule to view updated results.') => {
    let hadSaved = Boolean(state.latestSchedule);
    if (!hadSaved) {
      hadSaved = readJsonStorage(STORAGE_KEYS.SCHEDULE_RESULT, null) !== null;
    }
    state.latestSchedule = null;
    clearSavedScheduleResult();
    renderScheduleResults();
    if (hadSaved && state.appliances.length > 0 && reasonMessage) {
      setBanner(schedStaleNotice, reasonMessage);
    } else if (state.appliances.length === 0) {
      setBanner(schedStaleNotice, '');
    }
    if (state.budgetConfig.calculationMode === 'SCHEDULED' && typeof invalidateBudgetResult === 'function') {
      invalidateBudgetResult('Your Smart Schedule changed or became stale. Regenerate a schedule or switch calculation basis.');
    }
    if (typeof renderBudget === 'function') {
      renderBudget();
    }
  };

  const restoreSavedScheduleResult = () => {
    if (state.appliances.length === 0) {
      state.latestSchedule = null;
      clearSavedScheduleResult();
      return false;
    }
    const saved = readJsonStorage(STORAGE_KEYS.SCHEDULE_RESULT, null);
    if (!saved || typeof saved !== 'object' || saved.schemaVersion !== 2) {
      clearSavedScheduleResult();
      state.latestSchedule = null;
      return false;
    }
    const currentSnapshot = buildScheduleInputSnapshot();
    if (!snapshotsMatch(saved.snapshot, currentSnapshot)
        || !isValidScheduleResultPayload(saved.result, state.appliances.length)) {
      clearSavedScheduleResult();
      state.latestSchedule = null;
      return false;
    }
    state.latestSchedule = saved.result;
    setBanner(schedStaleNotice, '');
    renderScheduleResults();
    return true;
  };

  const buildApplianceScheduleKeys = (appliances) => {
    const seen = new Map();
    return appliances.map((item) => {
      const base = (item.applianceName || '').trim().toLowerCase();
      const count = seen.get(base) || 0;
      seen.set(base, count + 1);
      return `${base}#${count}`;
    });
  };

  const isLikelyContinuousAppliance = (item) => {
    const name = String(item?.applianceName || '');
    const hours = Number(item?.hoursPerDay || 0);
    return CONTINUOUS_NAME_RE.test(name) || hours >= 22;
  };

  const formatHoursCompact = (minutes) => {
    const hours = Number((minutes / 60).toFixed(2));
    return `${hours}`;
  };

  const parseHhMmMinutes = (timeStr) => {
    if (timeStr === '24:00') return 1440;
    const [hh, mm] = String(timeStr || '00:00').split(':').map(Number);
    if (!Number.isFinite(hh) || !Number.isFinite(mm)) return 0;
    return Math.max(0, Math.min(1440, hh * 60 + mm));
  };

  const isValidTimeString = (value, allow24 = false) => {
    if (typeof value !== 'string' || !/^\d{2}:\d{2}$/.test(value)) return false;
    if (value === '24:00') return allow24;
    const [hh, mm] = value.split(':').map(Number);
    return hh >= 0 && hh <= 23 && mm >= 0 && mm <= 59;
  };

  const buildDefaultFlexiblePref = (item) => {
    const name = String(item?.applianceName || '');
    const category = String(item?.category || 'Other');
    const watts = Number(item?.powerWatts || 0);
    const rawHours = Number(item?.hoursPerDay) > 0 ? Number(item.hoursPerDay) : 1;

    let priority = 'LOW';
    let preferredStartTime = '18:00';
    let preferredEndTime = '23:00';
    let capHours = 4;

    if (/\b(geyser|water\s*heater|boiler|room\s*heater|heater)\b/i.test(name)) {
      priority = 'HIGH';
      preferredStartTime = '06:00';
      preferredEndTime = '10:00';
      capHours = 2;
    } else if (/\b(washing|washer|dryer|dishwasher|vacuum)\b/i.test(name)) {
      priority = 'MEDIUM';
      preferredStartTime = '07:00';
      preferredEndTime = '12:00';
      capHours = 2;
    } else if (/\b(ev|charger|pump|motor)\b/i.test(name)) {
      priority = 'LOW';
      preferredStartTime = '19:00';
      preferredEndTime = '23:59';
      capHours = 3;
    } else if (category === 'Cooling' || /\b(ac|air\s*cond|split|hvac|fan|cooler)\b/i.test(name)) {
      const isHeavyCooling = watts >= 900 || /\b(ac|air\s*cond|split|hvac)\b/i.test(name);
      priority = isHeavyCooling ? 'HIGH' : 'MEDIUM';
      preferredStartTime = isHeavyCooling ? '14:00' : '12:00';
      preferredEndTime = '23:00';
      capHours = 6;
    } else if (category === 'Kitchen' || /\b(microwave|oven|toaster|induction|kettle|coffee|mixer)\b/i.test(name)) {
      priority = 'MEDIUM';
      preferredStartTime = '07:00';
      preferredEndTime = '21:00';
      capHours = 2;
    } else if (category === 'Lighting' || /\b(light|lamp|bulb|led)\b/i.test(name)) {
      priority = 'LOW';
      preferredStartTime = '18:00';
      preferredEndTime = '23:30';
      capHours = 4;
    } else {
      priority = watts >= 1200 ? 'HIGH' : (watts >= 400 ? 'MEDIUM' : 'LOW');
      preferredStartTime = '18:00';
      preferredEndTime = '23:00';
      capHours = 4;
    }

    const windowMinutes = parseHhMmMinutes(preferredEndTime) - parseHhMmMinutes(preferredStartTime);
    const maxWindowHours = Math.max(0.25, Math.floor((windowMinutes / 60) * 100) / 100);
    const minHours = rawHours < 0.25 ? Math.max(0.05, rawHours) : 0.25;
    const duration = Number(Math.min(maxWindowHours, Math.max(minHours, Math.min(rawHours, capHours))).toFixed(2));

    return {
      priority,
      preferredStartTime,
      preferredEndTime,
      requiredDurationHours: duration,
      windowMode: 'flexible',
      fixedWindow: false,
      continuous: false
    };
  };

  const buildDefaultSchedulePref = (item) => {
    if (isLikelyContinuousAppliance(item)) {
      const rawHours = Number(item?.hoursPerDay) > 0 ? Number(item.hoursPerDay) : 24;
      const duration = Number(Math.min(24, Math.max(0.25, rawHours)).toFixed(2));
      return {
        priority: 'HIGH',
        preferredStartTime: '00:00',
        preferredEndTime: '24:00',
        requiredDurationHours: duration,
        windowMode: 'continuous',
        fixedWindow: false,
        continuous: true
      };
    }
    return buildDefaultFlexiblePref(item);
  };

  const normalizeSchedulePref = (raw, item) => {
    const defaults = buildDefaultSchedulePref(item);
    if (!raw || typeof raw !== 'object') return defaults;

    let windowMode = 'flexible';
    if (typeof raw.windowMode === 'string' && VALID_WINDOW_MODES.has(raw.windowMode)) {
      windowMode = raw.windowMode;
    } else if (raw.continuous) {
      windowMode = 'continuous';
    } else if (raw.fixedWindow) {
      windowMode = 'fixed';
    }

    const prio = typeof raw.priority === 'string' && VALID_PRIORITIES.has(raw.priority.toUpperCase())
      ? raw.priority.toUpperCase()
      : defaults.priority;

    const isContinuous = windowMode === 'continuous';
    const start = isContinuous
      ? '00:00'
      : (typeof raw.preferredStartTime === 'string' && /^\d{2}:\d{2}$/.test(raw.preferredStartTime)
        ? raw.preferredStartTime
        : (defaults.continuous ? '07:00' : defaults.preferredStartTime));
    const end = isContinuous
      ? '24:00'
      : (typeof raw.preferredEndTime === 'string' && /^\d{2}:\d{2}$/.test(raw.preferredEndTime)
        ? raw.preferredEndTime
        : (defaults.continuous ? '22:00' : defaults.preferredEndTime));
    const dur = raw.requiredDurationHours === ''
      ? ''
      : (Number.isFinite(Number(raw.requiredDurationHours)) ? Number(raw.requiredDurationHours) : defaults.requiredDurationHours);

    return {
      priority: prio,
      preferredStartTime: start,
      preferredEndTime: end,
      requiredDurationHours: dur,
      windowMode,
      fixedWindow: windowMode === 'fixed',
      continuous: isContinuous
    };
  };

  const validateScheduleRow = (pref, applianceName) => {
    const label = applianceName || 'Appliance';
    const isContinuous = pref.windowMode === 'continuous' || pref.continuous;
    const rawDur = pref.requiredDurationHours;

    if (rawDur === '' || !Number.isFinite(Number(rawDur)) || Number(rawDur) <= 0 || Number(rawDur) > 24) {
      return {
        valid: false,
        continuous: isContinuous,
        windowMinutes: isContinuous ? 1440 : 0,
        durationMinutes: 0,
        error: `${label}: Duration must be greater than 0 and at most 24 hrs.`
      };
    }

    const durationMinutes = Math.round(Number(rawDur) * 60);
    if (durationMinutes < 1) {
      return {
        valid: false,
        continuous: isContinuous,
        windowMinutes: isContinuous ? 1440 : 0,
        durationMinutes: 0,
        error: `${label}: Duration must be at least 1 minute (0.02 hrs).`
      };
    }

    if (isContinuous) {
      return {
        valid: true,
        continuous: true,
        windowMinutes: 1440,
        durationMinutes,
        info: 'Always-On 24/7 (excluded from exclusive slot conflicts)'
      };
    }

    if (!isValidTimeString(pref.preferredStartTime, false)) {
      return {
        valid: false,
        continuous: false,
        windowMinutes: 0,
        durationMinutes,
        error: `${label}: Enter a valid preferred start time (00:00–23:59).`
      };
    }

    if (!isValidTimeString(pref.preferredEndTime, true)) {
      return {
        valid: false,
        continuous: false,
        windowMinutes: 0,
        durationMinutes,
        error: `${label}: Enter a valid preferred end time (00:01–24:00).`
      };
    }

    const startMin = parseHhMmMinutes(pref.preferredStartTime);
    const endMin = parseHhMmMinutes(pref.preferredEndTime);
    const windowMinutes = endMin - startMin;

    if (windowMinutes <= 0) {
      return {
        valid: false,
        continuous: false,
        windowMinutes: 0,
        durationMinutes,
        error: `${label}: Preferred end time (${pref.preferredEndTime}) must be after start time (${pref.preferredStartTime}).`
      };
    }

    if (durationMinutes > windowMinutes) {
      const modeName = pref.windowMode === 'fixed' ? 'fixed' : 'preferred';
      return {
        valid: false,
        continuous: false,
        windowMinutes,
        durationMinutes,
        error: `${label}: Duration (${Number(rawDur)} hrs) exceeds ${modeName} window (${pref.preferredStartTime}–${pref.preferredEndTime}, ${formatHoursCompact(windowMinutes)} hrs available).`
      };
    }

    return {
      valid: true,
      continuous: false,
      windowMinutes,
      durationMinutes,
      info: `Window: ${formatHoursCompact(windowMinutes)} hrs available`
    };
  };

  const getSchedulePrefForIndex = (index) => {
    const item = state.appliances[index];
    if (!item) return null;
    const keys = buildApplianceScheduleKeys(state.appliances);
    const key = keys[index];
    const normalized = normalizeSchedulePref(state.schedulePrefs[key], item);
    state.schedulePrefs[key] = normalized;
    return { key, pref: normalized };
  };

  const updateScheduleCapacityBanner = () => {
    if (!schedCapacityBanner) return;
    if (state.appliances.length === 0) {
      schedCapacityBanner.textContent = '';
      schedCapacityBanner.className = 'sched-capacity-banner';
      return;
    }

    const keys = buildApplianceScheduleKeys(state.appliances);
    let continuousCount = 0;
    let schedulableCount = 0;
    let totalSchedulableMinutes = 0;
    let invalidCount = 0;

    state.appliances.forEach((item, idx) => {
      const pref = normalizeSchedulePref(state.schedulePrefs[keys[idx]], item);
      const check = validateScheduleRow(pref, item.applianceName);
      if (!check.valid) invalidCount++;
      if (check.continuous) {
        continuousCount++;
      } else {
        schedulableCount++;
        totalSchedulableMinutes += check.durationMinutes;
      }
    });

    schedCapacityBanner.textContent = '';
    const lead = document.createElement('strong');
    const detail = document.createElement('span');
    detail.className = 'sched-capacity-detail';

    if (invalidCount > 0) {
      schedCapacityBanner.className = 'sched-capacity-banner is-row-invalid';
      lead.textContent = `${invalidCount} scheduling input(s) need attention`;
      detail.textContent = 'Ensure preferred end time is after start time and duration fits within each appliance window.';
    } else if (state.exclusiveScheduling) {
      const schedHours = formatHoursCompact(totalSchedulableMinutes);
      if (totalSchedulableMinutes > 1440) {
        const excessHours = formatHoursCompact(totalSchedulableMinutes - 1440);
        schedCapacityBanner.className = 'sched-capacity-banner is-exclusive-over';
        lead.textContent = `Exclusive 24h Capacity Exceeded: ${schedHours} / 24 hrs (${excessHours} hrs over)`;
        detail.textContent = 'Shorten durations, mark always-on appliances (like refrigerators) as Always-On (24/7), or turn OFF Exclusive Operation.';
      } else {
        schedCapacityBanner.className = 'sched-capacity-banner is-exclusive-ok';
        lead.textContent = `Exclusive Mode Active: ${schedHours} / 24 hrs across ${schedulableCount} schedulable appliance(s)`;
        detail.textContent = continuousCount > 0
          ? `${continuousCount} Always-On (24/7) appliance(s) run continuously without blocking exclusive slots.`
          : 'No overlapping slots allowed; High → Medium → Low priority order applies.';
      }
    } else {
      schedCapacityBanner.className = 'sched-capacity-banner';
      lead.textContent = `Concurrent Mode (Default): ${state.appliances.length} appliance(s) scheduled at preferred times`;
      detail.textContent = continuousCount > 0
        ? `${continuousCount} Always-On (24/7) + ${schedulableCount} flexible/fixed appliance(s) can run simultaneously.`
        : 'Appliances may operate concurrently. Enable Exclusive Operation above to avoid overlaps.';
    }

    schedCapacityBanner.append(lead, detail);
  };

  const priorityBadgeClass = (priority) => {
    const p = String(priority || '').toUpperCase();
    if (p === 'HIGH') return 'badge-orange';
    if (p === 'MEDIUM') return 'badge-blue';
    return 'badge-emerald';
  };

  const priorityTimelineClass = (priority, continuous = false) => {
    if (continuous) return 'is-continuous';
    const p = String(priority || '').toUpperCase();
    if (p === 'HIGH') return 'prio-high';
    if (p === 'MEDIUM') return 'prio-medium';
    return 'prio-low';
  };

  const renderScheduleTimeline = (scheduledAppliances) => {
    schedTimelineContainer.textContent = '';

    const ruler = document.createElement('div');
    ruler.className = 'sched-timeline-ruler';
    const rulerSpacer = document.createElement('div');
    rulerSpacer.className = 'sched-lane-label-head';
    rulerSpacer.textContent = 'Appliance';
    const rulerTrack = document.createElement('div');
    rulerTrack.className = 'sched-ruler-track';
    ['00:00', '04:00', '08:00', '12:00', '16:00', '20:00', '24:00'].forEach((tick, idx) => {
      const span = document.createElement('span');
      span.style.left = `${(idx / 6) * 100}%`;
      span.textContent = tick;
      rulerTrack.append(span);
    });
    ruler.append(rulerSpacer, rulerTrack);
    schedTimelineContainer.append(ruler);

    scheduledAppliances.forEach((item) => {
      const isUnscheduled = item.status === 'UNSCHEDULED' || item.scheduled === false;
      const row = document.createElement('div');
      row.className = 'sched-timeline-row';

      const labelCol = document.createElement('div');
      labelCol.className = 'sched-lane-label';
      const title = document.createElement('strong');
      title.textContent = item.applianceName;
      const meta = document.createElement('span');
      if (isUnscheduled) {
        const missingHrs = item.unscheduledDurationHours || item.durationHours || 0;
        meta.textContent = `UNSCHEDULED · Pref ${item.preferredStartTime}–${item.preferredEndTime} (${missingHrs}h needed)`;
      } else if (item.continuous) {
        meta.textContent = `Always-On · 00:00–24:00 (${item.durationHours}h eff.)`;
      } else {
        meta.textContent = `${item.startTime}–${item.endTime} (${item.durationHours}h)`;
      }
      labelCol.append(title, meta);

      const trackCol = document.createElement('div');
      trackCol.className = 'sched-lane-track';

      for (let g = 1; g < 6; g++) {
        const line = document.createElement('span');
        line.className = 'sched-track-gridline';
        line.style.left = `${(g / 6) * 100}%`;
        trackCol.append(line);
      }

      const prefStart = parseHhMmMinutes(item.preferredStartTime);
      const prefEnd = parseHhMmMinutes(item.preferredEndTime);
      if (!item.continuous && prefEnd > prefStart) {
        const prefGuide = document.createElement('div');
        prefGuide.className = 'sched-pref-guide';
        prefGuide.style.left = `${(prefStart / 1440) * 100}%`;
        prefGuide.style.width = `${Math.max(1.2, ((prefEnd - prefStart) / 1440) * 100)}%`;
        prefGuide.title = `Preferred window: ${item.preferredStartTime}–${item.preferredEndTime}`;
        trackCol.append(prefGuide);
      }

      const block = document.createElement('div');
      if (isUnscheduled) {
        const missingHrs = item.unscheduledDurationHours || 0;
        const winStart = prefEnd > prefStart ? prefStart : 0;
        const winEnd = prefEnd > prefStart ? prefEnd : 1440;
        const widthPct = Math.max(8, ((winEnd - winStart) / 1440) * 100);
        block.className = 'sched-slot-block is-unscheduled';
        block.style.left = `${(winStart / 1440) * 100}%`;
        block.style.width = `${widthPct}%`;
        block.title = item.conflictNote || `${item.applianceName}: UNSCHEDULED (${missingHrs} hrs could not fit in ${item.preferredStartTime}–${item.preferredEndTime})`;
        block.textContent = `UNSCHEDULED (${missingHrs}h conflict)`;
      } else {
        const allocStart = parseHhMmMinutes(item.startTime);
        const allocEnd = parseHhMmMinutes(item.endTime);
        block.className = `sched-slot-block ${priorityTimelineClass(item.priority, item.continuous)}${item.shiftedFromPreferred ? ' is-shifted' : ''}`;
        const widthPct = Math.max(2, ((allocEnd - allocStart) / 1440) * 100);
        block.style.left = `${(allocStart / 1440) * 100}%`;
        block.style.width = `${widthPct}%`;
        block.title = `${item.applianceName} (${item.continuous ? 'Always-On 24/7' : item.priority}): ${item.startTime}–${item.endTime} · ${formatKwh(item.dailyKwh)} · ${formatCurrency(item.dailyCost)}/day`;
        if (item.continuous) {
          block.textContent = 'Always-On · 00:00–24:00';
        } else if (widthPct >= 11) {
          block.textContent = `${item.startTime}–${item.endTime}`;
        }
      }
      trackCol.append(block);

      row.append(labelCol, trackCol);
      schedTimelineContainer.append(row);
    });
  };

  const renderScheduleResults = () => {
    const res = state.latestSchedule;
    if (!res || !res.scheduledAppliances || res.scheduledAppliances.length === 0) {
      schedResultsArea.hidden = true;
      return;
    }

    schedResultsArea.hidden = false;
    const totalCount = res.scheduledAppliances.length;
    const unscheduledCount = Number(res.unscheduledCount || 0);
    schedKpiCount.textContent = unscheduledCount > 0
      ? `${res.scheduledCount} / ${totalCount}`
      : String(res.scheduledCount);
    const modeParts = [res.exclusiveOperation ? 'Exclusive (no overlaps)' : 'Concurrent allowed'];
    if (res.continuousCount > 0) modeParts.push(`${res.continuousCount} Always-On`);
    if (unscheduledCount > 0) modeParts.push(`${unscheduledCount} Unscheduled`);
    schedKpiMode.textContent = modeParts.join(' · ');
    schedKpiDailyKwh.textContent = `${formatKwh(res.totalScheduledDailyKwh)} / day`;
    schedKpiMonthlyKwh.textContent = `${formatKwh(res.totalScheduledMonthlyKwh)} / month`;
    schedKpiDailyCost.textContent = `${formatCurrency(res.totalScheduledDailyCost)} / day`;
    schedKpiMonthlyCost.textContent = `${formatCurrency(res.totalScheduledMonthlyCost)} / month`;

    if (res.hasBaselineComparison) {
      const mCostDiff = Number(res.monthlyCostDifference || 0);
      const dKwhDiff = Number(res.dailyKwhDifference || 0);
      if (mCostDiff > 0) {
        schedKpiDiff.textContent = `Saves ${formatCurrency(mCostDiff)}/mo`;
        schedKpiDiffSub.textContent = `${formatKwh(dKwhDiff)}/day less than unscheduled`;
      } else if (mCostDiff < 0) {
        schedKpiDiff.textContent = `+${formatCurrency(Math.abs(mCostDiff))}/mo`;
        schedKpiDiffSub.textContent = `+${formatKwh(Math.abs(dKwhDiff))}/day vs registered hours`;
      } else {
        schedKpiDiff.textContent = '0.000 kWh diff';
        schedKpiDiffSub.textContent = `Matches ${formatCurrency(res.baselineMonthlyCost)}/mo baseline`;
      }
    } else {
      schedKpiDiff.textContent = 'Scheduled Only';
      schedKpiDiffSub.textContent = 'No unscheduled baseline supplied';
    }

    schedTariffBadge.textContent = `${formatRate(res.tariffPerKwh)} / kWh`;

    if (res.conflictWarnings && res.conflictWarnings.length > 0) {
      schedConflictsPanel.hidden = false;
      schedConflictsList.textContent = '';
      res.conflictWarnings.forEach((warning) => {
        const li = document.createElement('li');
        li.textContent = warning;
        schedConflictsList.append(li);
      });
    } else {
      schedConflictsPanel.hidden = true;
      schedConflictsList.textContent = '';
    }

    renderScheduleTimeline(res.scheduledAppliances);

    schedResultBody.textContent = '';
    res.scheduledAppliances.forEach((item) => {
      const isUnscheduled = item.status === 'UNSCHEDULED' || item.scheduled === false;
      const tr = document.createElement('tr');
      if (isUnscheduled) {
        tr.classList.add('is-unscheduled-row');
      } else if (item.shiftedFromPreferred) {
        tr.classList.add('is-high-consumer');
      }

      const nameTd = document.createElement('td');
      const nameWrap = document.createElement('div');
      nameWrap.className = 'appliance-cell';
      const strong = document.createElement('strong');
      strong.textContent = item.applianceName;
      const catBadge = document.createElement('span');
      catBadge.className = `badge ${categoryBadgeClass(item.category)}`;
      catBadge.textContent = item.category;
      const wattsNote = document.createElement('span');
      wattsNote.className = 'sched-row-meta';
      wattsNote.textContent = `${item.powerWatts} W`;
      nameWrap.append(strong, catBadge);
      nameTd.append(nameWrap, wattsNote);

      const prioTd = document.createElement('td');
      const prioBadge = document.createElement('span');
      prioBadge.className = `badge ${priorityBadgeClass(item.priority)}`;
      prioBadge.textContent = item.priority.toUpperCase();
      prioTd.append(prioBadge);

      const slotTd = document.createElement('td');
      if (isUnscheduled) {
        const unschedBadge = document.createElement('span');
        unschedBadge.className = 'badge badge-red';
        unschedBadge.textContent = 'UNSCHEDULED';
        slotTd.append(unschedBadge);
      } else {
        const slotStrong = document.createElement('strong');
        slotStrong.className = 'sched-slot-time';
        slotStrong.textContent = item.continuous ? '00:00 – 24:00' : `${item.startTime} – ${item.endTime}`;
        slotTd.append(slotStrong);
      }

      const durTd = document.createElement('td');
      durTd.className = 'num';
      durTd.textContent = `${item.durationHours} hrs`;
      if (isUnscheduled && item.unscheduledDurationHours > 0) {
        const missingNote = document.createElement('span');
        missingNote.className = 'sched-row-meta';
        missingNote.textContent = `${item.unscheduledDurationHours} hrs unscheduled`;
        durTd.append(missingNote);
      }

      const modeTd = document.createElement('td');
      const modeBadge = document.createElement('span');
      if (item.continuous) {
        modeBadge.className = 'badge badge-purple';
        modeBadge.textContent = 'Always-On';
      } else {
        modeBadge.className = `badge ${item.fixedWindow ? 'badge-blue' : 'badge-neutral'}`;
        modeBadge.textContent = item.fixedWindow ? 'Fixed' : 'Flexible';
      }
      const prefNote = document.createElement('span');
      prefNote.className = 'sched-row-meta';
      prefNote.textContent = item.continuous
        ? '24/7 continuous'
        : `Pref: ${item.preferredStartTime}–${item.preferredEndTime}`;
      modeTd.append(modeBadge, prefNote);

      const statusTd = document.createElement('td');
      statusTd.className = 'sched-note-cell';
      statusTd.textContent = item.conflictNote || 'Scheduled';

      tr.append(
        nameTd,
        prioTd,
        slotTd,
        durTd,
        modeTd,
        createCell(kwhFormatter.format(item.dailyKwh), 'num'),
        createCell(kwhFormatter.format(item.monthlyKwh), 'num'),
        createCell(formatCurrency(item.dailyCost), 'num'),
        createCell(formatCurrency(item.monthlyCost), 'num'),
        statusTd
      );
      schedResultBody.append(tr);
    });
  };

  const renderScheduling = () => {
    schedExclusiveToggle.checked = state.exclusiveScheduling;

    if (state.appliances.length === 0) {
      schedEmptyState.hidden = false;
      schedWorkspace.hidden = true;
      schedResultsArea.hidden = true;
      setBanner(schedServerError, '');
      setBanner(schedStaleNotice, '');
      updateScheduleCapacityBanner();
      return;
    }

    schedEmptyState.hidden = true;
    schedWorkspace.hidden = false;
    schedPreferencesBody.textContent = '';

    const keys = buildApplianceScheduleKeys(state.appliances);

    state.appliances.forEach((item, index) => {
      const key = keys[index];
      const pref = normalizeSchedulePref(state.schedulePrefs[key], item);
      state.schedulePrefs[key] = pref;

      const tr = document.createElement('tr');
      const isContinuous = pref.windowMode === 'continuous';

      const nameTd = document.createElement('td');
      const nameWrap = document.createElement('div');
      nameWrap.className = 'appliance-cell';
      const strong = document.createElement('strong');
      strong.textContent = item.applianceName;
      const catBadge = document.createElement('span');
      catBadge.className = `badge ${categoryBadgeClass(item.category)}`;
      catBadge.textContent = item.category;
      nameWrap.append(strong, catBadge);
      const subMeta = document.createElement('span');
      subMeta.className = 'sched-row-meta';
      subMeta.textContent = `${item.powerWatts} W · Registered: ${item.hoursPerDay} hrs/day`;
      nameTd.append(nameWrap, subMeta);

      const prioTd = document.createElement('td');
      const prioSel = document.createElement('select');
      prioSel.className = 'sched-control';
      prioSel.setAttribute('aria-label', `Priority for ${item.applianceName}`);
      [
        ['HIGH', 'High Priority'],
        ['MEDIUM', 'Medium Priority'],
        ['LOW', 'Low Priority']
      ].forEach(([val, lbl]) => {
        const opt = document.createElement('option');
        opt.value = val;
        opt.textContent = lbl;
        prioSel.append(opt);
      });
      prioSel.value = pref.priority;
      prioSel.addEventListener('change', () => {
        const entry = getSchedulePrefForIndex(index);
        if (!entry) return;
        entry.pref.priority = prioSel.value;
        persistSchedulePrefs();
        invalidateScheduleResult();
      });
      prioTd.append(prioSel);

      const startTd = document.createElement('td');
      let startInput = null;
      if (isContinuous) {
        const chip = document.createElement('span');
        chip.className = 'sched-always-on-chip';
        chip.textContent = '00:00 (Always-On)';
        startTd.append(chip);
      } else {
        startInput = document.createElement('input');
        startInput.type = 'time';
        startInput.className = 'sched-control';
        startInput.value = pref.preferredStartTime;
        startInput.setAttribute('aria-label', `Preferred start time for ${item.applianceName}`);
        startTd.append(startInput);
      }

      const endTd = document.createElement('td');
      let endInput = null;
      if (isContinuous) {
        const chip = document.createElement('span');
        chip.className = 'sched-always-on-chip';
        chip.textContent = '24:00 (24/7)';
        endTd.append(chip);
      } else {
        endInput = document.createElement('input');
        endInput.type = 'time';
        endInput.className = 'sched-control';
        endInput.value = pref.preferredEndTime;
        endInput.setAttribute('aria-label', `Preferred end time for ${item.applianceName}`);
        endTd.append(endInput);
      }

      const durTd = document.createElement('td');
      const durInput = document.createElement('input');
      durInput.type = 'number';
      durInput.min = '0.25';
      durInput.max = '24';
      durInput.step = 'any';
      durInput.inputMode = 'decimal';
      durInput.className = 'sched-control sched-duration-input';
      durInput.value = pref.requiredDurationHours;
      durInput.setAttribute('aria-label', `Required operating hours for ${item.applianceName}`);
      durTd.append(durInput);

      const modeTd = document.createElement('td');
      const modeSel = document.createElement('select');
      modeSel.className = 'sched-control';
      modeSel.setAttribute('aria-label', `Window flexibility for ${item.applianceName}`);
      [
        ['flexible', 'Flexible Window'],
        ['fixed', 'Fixed Time Window'],
        ['continuous', 'Always-On (24/7)']
      ].forEach(([val, lbl]) => {
        const opt = document.createElement('option');
        opt.value = val;
        opt.textContent = lbl;
        modeSel.append(opt);
      });
      modeSel.value = pref.windowMode;

      const rowValidationNote = document.createElement('span');
      rowValidationNote.className = 'sched-row-validation';

      const syncRowValidation = () => {
        const currentPref = getSchedulePrefForIndex(index)?.pref || pref;
        const check = validateScheduleRow(currentPref, item.applianceName);
        if (check.valid) {
          if (startInput) startInput.classList.remove('is-invalid');
          if (endInput) endInput.classList.remove('is-invalid');
          durInput.classList.remove('is-invalid');
          rowValidationNote.classList.remove('is-error');
          rowValidationNote.textContent = check.info;
        } else {
          if (startInput) startInput.classList.add('is-invalid');
          if (endInput) endInput.classList.add('is-invalid');
          durInput.classList.add('is-invalid');
          rowValidationNote.classList.add('is-error');
          rowValidationNote.textContent = check.error.replace(`${item.applianceName}: `, '');
        }
        updateScheduleCapacityBanner();
      };

      if (startInput) {
        startInput.addEventListener('change', () => {
          const entry = getSchedulePrefForIndex(index);
          if (!entry) return;
          entry.pref.preferredStartTime = startInput.value;
          persistSchedulePrefs();
          invalidateScheduleResult();
          syncRowValidation();
        });
      }

      if (endInput) {
        endInput.addEventListener('change', () => {
          const entry = getSchedulePrefForIndex(index);
          if (!entry) return;
          entry.pref.preferredEndTime = endInput.value;
          persistSchedulePrefs();
          invalidateScheduleResult();
          syncRowValidation();
        });
      }

      durInput.addEventListener('input', () => {
        const entry = getSchedulePrefForIndex(index);
        if (!entry) return;
        entry.pref.requiredDurationHours = durInput.value === '' ? '' : Number(durInput.value);
        persistSchedulePrefs();
        invalidateScheduleResult();
        syncRowValidation();
      });

      modeSel.addEventListener('change', () => {
        const entry = getSchedulePrefForIndex(index);
        if (!entry) return;
        const nextMode = modeSel.value;
        entry.pref.windowMode = nextMode;
        entry.pref.fixedWindow = nextMode === 'fixed';
        entry.pref.continuous = nextMode === 'continuous';

        if (nextMode === 'continuous') {
          entry.pref.preferredStartTime = '00:00';
          entry.pref.preferredEndTime = '24:00';
          const regHours = Number(item.hoursPerDay) > 0 ? Math.min(24, Number(item.hoursPerDay)) : 24;
          if (regHours >= 20 || !entry.pref.requiredDurationHours) {
            entry.pref.requiredDurationHours = Number(regHours.toFixed(2));
          }
        } else if (entry.pref.preferredEndTime === '24:00' && entry.pref.preferredStartTime === '00:00') {
          const flex = buildDefaultFlexiblePref(item);
          entry.pref.preferredStartTime = flex.preferredStartTime;
          entry.pref.preferredEndTime = flex.preferredEndTime;
          entry.pref.requiredDurationHours = flex.requiredDurationHours;
        }

        persistSchedulePrefs();
        invalidateScheduleResult();
        renderScheduling();
      });

      modeTd.append(modeSel, rowValidationNote);

      tr.append(nameTd, prioTd, startTd, endTd, durTd, modeTd);
      schedPreferencesBody.append(tr);
      syncRowValidation();
    });

    persistSchedulePrefs();
    updateScheduleCapacityBanner();
    renderScheduleResults();
  };

  schedExclusiveToggle.addEventListener('change', () => {
    state.exclusiveScheduling = schedExclusiveToggle.checked;
    setBanner(schedServerError, '');
    persistSchedulePrefs();
    invalidateScheduleResult();
    updateScheduleCapacityBanner();
  });

  schedResetBtn.addEventListener('click', () => {
    setBanner(schedServerError, '');
    setBanner(schedStaleNotice, '');
    const keys = buildApplianceScheduleKeys(state.appliances);
    const nextPrefs = {};
    state.appliances.forEach((item, idx) => {
      nextPrefs[keys[idx]] = buildDefaultSchedulePref(item);
    });
    state.schedulePrefs = nextPrefs;
    state.exclusiveScheduling = false;
    state.latestSchedule = null;
    clearSavedScheduleResult();
    persistSchedulePrefs();
    renderScheduling();
    flashGlobalStatus('Reset scheduling preferences to sensible concurrent defaults.');
  });

  schedGenerateBtn.addEventListener('click', async () => {
    if (state.appliances.length === 0) return;
    setBanner(schedServerError, '');
    setBanner(schedStaleNotice, '');

    const keys = buildApplianceScheduleKeys(state.appliances);
    const rowErrors = [];
    let schedulableMinutes = 0;
    let schedulableCount = 0;

    const appliancesPayload = state.appliances.map((item, idx) => {
      const pref = normalizeSchedulePref(state.schedulePrefs[keys[idx]], item);
      const check = validateScheduleRow(pref, item.applianceName);
      if (!check.valid) {
        rowErrors.push(check.error);
      } else if (!check.continuous) {
        schedulableMinutes += check.durationMinutes;
        schedulableCount += 1;
      }

      return {
        applianceName: item.applianceName,
        category: VALID_CATEGORIES.has(item.category) ? item.category : 'Other',
        powerWatts: Number(item.powerWatts),
        currentHoursPerDay: Number(item.hoursPerDay),
        priority: pref.priority,
        preferredStartTime: check.continuous ? '00:00' : (pref.preferredStartTime || ''),
        preferredEndTime: check.continuous ? '24:00' : (pref.preferredEndTime || ''),
        requiredDurationHours: pref.requiredDurationHours === '' ? -1 : Number(pref.requiredDurationHours),
        fixedWindow: pref.windowMode === 'fixed',
        continuous: pref.windowMode === 'continuous'
      };
    });

    if (rowErrors.length > 0) {
      state.latestSchedule = null;
      clearSavedScheduleResult();
      renderScheduleResults();
      setBanner(schedServerError, rowErrors[0]);
      return;
    }

    if (state.exclusiveScheduling && schedulableMinutes > 1440) {
      const totalHrs = formatHoursCompact(schedulableMinutes);
      const excessHrs = formatHoursCompact(schedulableMinutes - 1440);
      state.latestSchedule = null;
      clearSavedScheduleResult();
      renderScheduleResults();
      setBanner(
        schedServerError,
        `Exclusive scheduling cannot fit ${schedulableCount} non-continuous appliance(s) into 24 hours `
        + `(total ${totalHrs} hrs, ${excessHrs} hrs over capacity). Reduce durations, mark always-on appliances `
        + `as Always-On (24/7), or turn OFF Exclusive Operation.`
      );
      return;
    }

    const payload = {
      tariffPerKwh: Number(state.tariffPerKwh),
      exclusiveOperation: Boolean(state.exclusiveScheduling),
      appliances: appliancesPayload
    };

    schedGenerateBtn.disabled = true;
    schedGenerateBtn.textContent = 'Scheduling...';

    try {
      const response = await fetch('/api/schedule', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });
      const data = await response.json();
      if (!response.ok) {
        state.latestSchedule = null;
        clearSavedScheduleResult();
        renderScheduleResults();
        setBanner(schedServerError, data.error || 'Unable to generate appliance schedule.');
        return;
      }
      state.latestSchedule = data;
      persistScheduleResult(data);
      renderScheduleResults();
      if (state.budgetConfig.calculationMode === 'SCHEDULED') {
        invalidateBudgetResult('A new Smart Schedule was generated. Click Save & Analyze Budget to update your Scheduled Consumption budget.');
      }
      renderBudget();
      recordActivity(`Generated daily schedule for ${data.scheduledCount} appliance(s) (${formatKwh(data.totalScheduledDailyKwh)})`);
      flashGlobalStatus(`Generated daily schedule for ${data.scheduledCount} appliance(s).`);
    } catch {
      state.latestSchedule = null;
      clearSavedScheduleResult();
      renderScheduleResults();
      setBanner(schedServerError, 'Network error while contacting the WattWise scheduling service.');
    } finally {
      schedGenerateBtn.disabled = false;
      schedGenerateBtn.textContent = 'Generate Schedule';
    }
  });

  // --- View: Energy Budget Management (POST /api/budget/analyze) ---
  const budgetConfigForm = document.getElementById('budget-config-form');
  const budgetAmountInput = document.getElementById('budget-amount-input');
  const budgetMonthInput = document.getElementById('budget-month-input');
  const budgetMonthDaysHint = document.getElementById('budget-month-days-hint');
  const budgetModeSelect = document.getElementById('budget-mode-select');
  const budgetScheduleStatusHint = document.getElementById('budget-schedule-status-hint');
  const budgetTariffDisplay = document.getElementById('budget-tariff-display');
  const budgetAnalyzeBtn = document.getElementById('budget-analyze-btn');
  const budgetResetBtn = document.getElementById('budget-reset-btn');
  const budgetServerError = document.getElementById('budget-server-error');
  const budgetStaleNotice = document.getElementById('budget-stale-notice');
  const budgetEmptyState = document.getElementById('budget-empty-state');
  const budgetResultsArea = document.getElementById('budget-results-area');
  const budgetAlertCard = document.getElementById('budget-alert-card');
  const budgetAlertBadge = document.getElementById('budget-alert-badge');
  const budgetAlertTitle = document.getElementById('budget-alert-title');
  const budgetAlertMetrics = document.getElementById('budget-alert-metrics');
  const budgetAlertAction = document.getElementById('budget-alert-action');
  const budgetBasisBadge = document.getElementById('budget-basis-badge');
  const budgetDashboardSubtitle = document.getElementById('budget-dashboard-subtitle');
  const budgetKpiLimit = document.getElementById('budget-kpi-limit');
  const budgetKpiMonth = document.getElementById('budget-kpi-month');
  const budgetKpiMonthlyCost = document.getElementById('budget-kpi-monthly-cost');
  const budgetKpiMonthlyKwh = document.getElementById('budget-kpi-monthly-kwh');
  const budgetKpiRemaining = document.getElementById('budget-kpi-remaining');
  const budgetKpiRemainingSub = document.getElementById('budget-kpi-remaining-sub');
  const budgetKpiUtilization = document.getElementById('budget-kpi-utilization');
  const budgetKpiStatusText = document.getElementById('budget-kpi-status-text');
  const budgetKpiDailyCost = document.getElementById('budget-kpi-daily-cost');
  const budgetKpiDailyKwh = document.getElementById('budget-kpi-daily-kwh');
  const budgetKpiProjectedCost = document.getElementById('budget-kpi-projected-cost');
  const budgetKpiProjectedDays = document.getElementById('budget-kpi-projected-days');
  const budgetProgressLabel = document.getElementById('budget-progress-label');
  const budgetProgressBar = document.getElementById('budget-progressbar');
  const budgetProgressFill = document.getElementById('budget-progress-fill');
  const budgetForecastNote = document.getElementById('budget-forecast-note');
  const forecastCurrentMonthly = document.getElementById('forecast-current-monthly');
  const forecastProjectedCost = document.getElementById('forecast-projected-cost');
  const forecastExpectedRemaining = document.getElementById('forecast-expected-remaining');
  const forecastOverspending = document.getElementById('forecast-overspending');
  const forecastStatusBadge = document.getElementById('forecast-status-badge');
  const budgetForecastBars = document.getElementById('budget-forecast-bars');
  const budgetBreakdownBasisBadge = document.getElementById('budget-breakdown-basis-badge');
  const budgetBreakdownBody = document.getElementById('budget-breakdown-tbody');
  const budgetSuggestionsList = document.getElementById('budget-suggestions-list');

  const VALID_BUDGET_MODES = new Set(['HOUSEHOLD', 'SCHEDULED']);

  const getDaysInMonth = (ym) => {
    const match = /^(\d{4})-(\d{2})$/.exec(String(ym || ''));
    if (!match) return 30;
    const year = Number(match[1]);
    const month = Number(match[2]);
    if (month < 1 || month > 12) return 30;
    return new Date(year, month, 0).getDate();
  };

  const formatBudgetMonthLabel = (ym) => {
    const match = /^(\d{4})-(\d{2})$/.exec(String(ym || ''));
    if (!match) return 'Selected Month';
    const d = new Date(Number(match[1]), Number(match[2]) - 1, 1);
    return d.toLocaleDateString('en-IN', { month: 'long', year: 'numeric' });
  };

  const persistBudgetConfig = () => {
    writeJsonStorage(STORAGE_KEYS.BUDGET_CONFIG, {
      schemaVersion: 2,
      monthlyBudget: state.budgetConfig.monthlyBudget,
      budgetMonth: state.budgetConfig.budgetMonth,
      calculationMode: state.budgetConfig.calculationMode
    });
  };

  const clearSavedBudgetResult = () => {
    try {
      localStorage.removeItem(STORAGE_KEYS.BUDGET_RESULT);
    } catch {
      // Ignore storage errors
    }
  };

  const hasValidScheduleForBudget = () => Boolean(
    state.appliances.length > 0
    && state.latestSchedule
    && Array.isArray(state.latestSchedule.scheduledAppliances)
    && state.latestSchedule.scheduledAppliances.length === state.appliances.length
    && (!schedStaleNotice || schedStaleNotice.hidden)
  );

  const buildBudgetAppliancesPayload = (mode) => {
    if (mode === 'SCHEDULED' && hasValidScheduleForBudget()) {
      return state.latestSchedule.scheduledAppliances.map((item) => ({
        applianceName: item.applianceName,
        category: VALID_CATEGORIES.has(item.category) ? item.category : 'Other',
        powerWatts: Number(item.powerWatts),
        hoursPerDay: Number(item.durationHours)
      }));
    }
    return state.appliances.map((item) => ({
      applianceName: item.applianceName,
      category: VALID_CATEGORIES.has(item.category) ? item.category : 'Other',
      powerWatts: Number(item.powerWatts),
      hoursPerDay: Number(item.hoursPerDay)
    }));
  };

  const buildBudgetSnapshot = (modeOverride) => {
    const mode = modeOverride || state.budgetConfig.calculationMode;
    return {
      monthlyBudget: Number(state.budgetConfig.monthlyBudget),
      budgetMonth: String(state.budgetConfig.budgetMonth || getCurrentYearMonth()),
      calculationMode: mode,
      tariffPerKwh: Number(state.tariffPerKwh),
      appliances: buildBudgetAppliancesPayload(mode)
    };
  };

  const budgetSnapshotsMatch = (saved, current) => {
    if (!saved || !current || typeof saved !== 'object' || typeof current !== 'object') return false;
    if (!Number.isFinite(Number(saved.monthlyBudget)) || Number(saved.monthlyBudget) !== Number(current.monthlyBudget)) return false;
    if (saved.budgetMonth !== current.budgetMonth) return false;
    if (saved.calculationMode !== current.calculationMode) return false;
    if (Number(saved.tariffPerKwh) !== Number(current.tariffPerKwh)) return false;
    if (!Array.isArray(saved.appliances) || !Array.isArray(current.appliances)) return false;
    if (saved.appliances.length === 0 || saved.appliances.length !== current.appliances.length) return false;

    for (let i = 0; i < current.appliances.length; i++) {
      const a = saved.appliances[i];
      const b = current.appliances[i];
      if (!a || !b || typeof a !== 'object') return false;
      if (a.applianceName !== b.applianceName) return false;
      if (a.category !== b.category) return false;
      if (Number(a.powerWatts) !== Number(b.powerWatts)) return false;
      if (Number(a.hoursPerDay) !== Number(b.hoursPerDay)) return false;
    }
    return true;
  };

  const isValidBudgetResultPayload = (result, expectedApplianceCount) => {
    if (!result || typeof result !== 'object' || Array.isArray(result)) return false;
    if (!Number.isFinite(result.monthlyBudget) || result.monthlyBudget <= 0) return false;
    if (!Number.isFinite(result.tariffPerKwh)) return false;
    if (!Number.isInteger(result.daysInMonth) || result.daysInMonth < 28 || result.daysInMonth > 31) return false;
    if (!Number.isFinite(result.estimatedMonthlyCost) || !Number.isFinite(result.projectedMonthlyCost)) return false;
    if (!Number.isFinite(result.utilizationPercent) || !Number.isFinite(result.budgetRemaining)) return false;
    if (!result.alert || typeof result.alert !== 'object' || typeof result.alert.title !== 'string') return false;
    if (!Array.isArray(result.applianceBreakdown) || result.applianceBreakdown.length !== expectedApplianceCount) return false;
    if (!Array.isArray(result.optimizationSuggestions)) return false;
    return result.applianceBreakdown.every((item) => (
      item && typeof item === 'object'
      && typeof item.applianceName === 'string' && item.applianceName.trim().length > 0
      && Number.isFinite(item.powerWatts)
      && Number.isFinite(item.hoursPerDay)
      && Number.isFinite(item.dailyKwh)
      && Number.isFinite(item.monthlyKwh)
      && Number.isFinite(item.monthlyCost)
      && Number.isFinite(item.costContributionPercent)
    ));
  };

  const persistBudgetResult = (resultData) => {
    writeJsonStorage(STORAGE_KEYS.BUDGET_RESULT, {
      schemaVersion: 2,
      savedAt: new Date().toISOString(),
      snapshot: buildBudgetSnapshot(resultData.calculationMode),
      result: resultData
    });
  };

  function invalidateBudgetResult(reasonMessage = 'Your budget settings changed. Save & Analyze Budget to view updated results.') {
    let hadSaved = Boolean(state.latestBudgetResult);
    if (!hadSaved) {
      hadSaved = readJsonStorage(STORAGE_KEYS.BUDGET_RESULT, null) !== null;
    }
    state.latestBudgetResult = null;
    clearSavedBudgetResult();
    renderBudgetResults();
    if (hadSaved && state.appliances.length > 0 && reasonMessage) {
      setBanner(budgetStaleNotice, reasonMessage);
    } else if (state.appliances.length === 0) {
      setBanner(budgetStaleNotice, '');
    }
  }

  const restoreSavedBudgetResult = () => {
    if (state.appliances.length === 0) {
      state.latestBudgetResult = null;
      clearSavedBudgetResult();
      return false;
    }
    const saved = readJsonStorage(STORAGE_KEYS.BUDGET_RESULT, null);
    if (!saved || typeof saved !== 'object' || saved.schemaVersion !== 2) {
      clearSavedBudgetResult();
      state.latestBudgetResult = null;
      return false;
    }
    if (saved.snapshot?.calculationMode === 'SCHEDULED' && !hasValidScheduleForBudget()) {
      clearSavedBudgetResult();
      state.latestBudgetResult = null;
      return false;
    }
    const currentSnapshot = buildBudgetSnapshot(state.budgetConfig.calculationMode);
    if (!budgetSnapshotsMatch(saved.snapshot, currentSnapshot)
        || !isValidBudgetResultPayload(saved.result, state.appliances.length)) {
      clearSavedBudgetResult();
      state.latestBudgetResult = null;
      return false;
    }
    state.latestBudgetResult = saved.result;
    setBanner(budgetStaleNotice, '');
    renderBudgetResults();
    return true;
  };

  const alertBadgeClassForSeverity = (severity) => {
    switch (severity) {
      case 'success': return 'badge-emerald';
      case 'info': return 'badge-blue';
      case 'warning': return 'badge-orange';
      default: return 'badge-red';
    }
  };

  const renderForecastBars = (res) => {
    budgetForecastBars.textContent = '';
    const maxVal = Math.max(res.monthlyBudget, res.estimatedMonthlyCost, res.projectedMonthlyCost, 1);
    const rows = [
      { label: 'Monthly Budget Limit', val: res.monthlyBudget, cls: 'is-budget' },
      { label: 'Est. Monthly Bill (30-Day)', val: res.estimatedMonthlyCost, cls: 'is-monthly' },
      {
        label: `Projected (${res.daysInMonth} Days)`,
        val: res.projectedMonthlyCost,
        cls: res.projectedMonthlyCost > res.monthlyBudget ? 'is-projected is-over' : 'is-projected'
      }
    ];

    rows.forEach((row) => {
      const wrap = document.createElement('div');
      wrap.className = 'budget-bar-row';

      const lbl = document.createElement('span');
      lbl.textContent = row.label;

      const track = document.createElement('div');
      track.className = 'budget-bar-track';
      const fill = document.createElement('div');
      fill.className = `budget-bar-fill ${row.cls}`;
      fill.style.width = `${Math.min(100, Math.max(2, (row.val / maxVal) * 100)).toFixed(1)}%`;
      track.append(fill);

      const val = document.createElement('span');
      val.className = 'budget-bar-val';
      val.textContent = formatCurrency(row.val);

      wrap.append(lbl, track, val);
      budgetForecastBars.append(wrap);
    });
  };

  function renderBudgetResults() {
    const res = state.latestBudgetResult;
    if (!res || state.appliances.length === 0) {
      budgetResultsArea.hidden = true;
      return;
    }

    budgetResultsArea.hidden = false;
    const alert = res.alert;
    budgetAlertCard.className = `panel budget-alert-card is-${alert.severity}`;
    budgetAlertBadge.className = `badge ${alertBadgeClassForSeverity(alert.severity)}`;
    budgetAlertBadge.textContent = `${formatPct(alert.utilizationPercent)} Used`;
    budgetAlertTitle.textContent = alert.title;
    budgetAlertMetrics.textContent = alert.exceededAmount > 0
      ? `30-Day Est. ${formatCurrency(alert.estimatedMonthlyCost)} · Exceeded by ${formatCurrency(alert.exceededAmount)}`
      : `30-Day Est. ${formatCurrency(alert.estimatedMonthlyCost)} · ${formatCurrency(alert.remainingAmount)} remaining`;
    budgetAlertAction.textContent = alert.recommendedAction;

    const isScheduledMode = res.calculationMode === 'SCHEDULED';
    budgetBasisBadge.className = `badge ${isScheduledMode ? 'badge-purple' : 'badge-blue'}`;
    budgetBasisBadge.textContent = isScheduledMode
      ? 'Scheduled Consumption Estimate'
      : 'Normal Household Estimate';
    budgetDashboardSubtitle.textContent = `Basis: ${res.calculationBasisLabel} · Alerts & utilization use 30-day equivalent; forecast uses ${res.daysInMonth} days in ${res.budgetMonthLabel} · Tariff ${formatRate(res.tariffPerKwh)}/kWh`;

    budgetKpiLimit.textContent = formatCurrency(res.monthlyBudget);
    budgetKpiMonth.textContent = `${res.budgetMonthLabel} (${res.daysInMonth} calendar days)`;
    budgetKpiMonthlyCost.textContent = formatCurrency(res.estimatedMonthlyCost);
    budgetKpiMonthlyKwh.textContent = `${formatKwh(res.estimatedMonthlyKwh)} / 30 days (est.)`;

    budgetKpiRemaining.textContent = res.budgetRemaining >= 0
      ? formatCurrency(res.budgetRemaining)
      : `−${formatCurrency(Math.abs(res.budgetRemaining))}`;
    budgetKpiRemainingSub.textContent = res.budgetRemaining >= 0
      ? 'Remaining in 30-day estimate'
      : 'Over monthly budget (30-day basis)';

    budgetKpiUtilization.textContent = formatPct(res.utilizationPercent);
    budgetKpiStatusText.textContent = `${alert.title} (30-day basis)`;

    budgetKpiDailyCost.textContent = `${formatCurrency(res.estimatedDailyCost)} / day`;
    budgetKpiDailyKwh.textContent = `${formatKwh(res.estimatedDailyKwh)} / day`;

    budgetKpiProjectedCost.textContent = formatCurrency(res.projectedMonthlyCost);
    budgetKpiProjectedDays.textContent = `Daily avg × ${res.daysInMonth} days in ${res.budgetMonthLabel}`;

    const clampedPct = Math.min(100, Math.max(0, res.utilizationPercent));
    budgetProgressFill.className = `budget-progress-fill is-${alert.severity}`;
    budgetProgressFill.style.width = `${clampedPct.toFixed(1)}%`;
    budgetProgressBar.setAttribute('aria-valuenow', String(Math.round(clampedPct)));
    budgetProgressLabel.textContent = `30-Day Budget Utilization: ${formatPct(res.utilizationPercent)} (${alert.title})`;

    budgetForecastNote.textContent = res.forecastNote;
    forecastCurrentMonthly.textContent = `${formatCurrency(res.estimatedMonthlyCost)} (30d est.)`;
    forecastProjectedCost.textContent = `${formatCurrency(res.projectedMonthlyCost)} (${res.daysInMonth}d est.)`;
    forecastExpectedRemaining.textContent = res.projectedRemainingBudget >= 0
      ? formatCurrency(res.projectedRemainingBudget)
      : `−${formatCurrency(Math.abs(res.projectedRemainingBudget))}`;
    forecastOverspending.textContent = formatCurrency(res.potentialOverspendingAmount);
    const projSeverity = res.projectedStatusCode === 'BUDGET_EXCEEDED'
      ? 'danger'
      : (res.projectedStatusCode === 'BUDGET_WARNING'
        ? 'warning'
        : (res.projectedStatusCode === 'APPROACHING_LIMIT' ? 'info' : 'success'));
    forecastStatusBadge.className = `badge ${alertBadgeClassForSeverity(projSeverity)}`;
    forecastStatusBadge.textContent = `Calendar (${res.daysInMonth}d): ${res.projectedStatusTitle} (${formatPct(res.projectedUtilizationPercent)})`;

    renderForecastBars(res);

    budgetBreakdownBasisBadge.textContent = res.calculationBasisLabel;
    budgetBreakdownBody.textContent = '';
    res.applianceBreakdown.forEach((item) => {
      const tr = document.createElement('tr');
      if (item.highestCost) tr.classList.add('is-high-consumer');

      const nameTd = document.createElement('td');
      const nameWrap = document.createElement('div');
      nameWrap.className = 'appliance-cell';
      const strong = document.createElement('strong');
      strong.textContent = item.applianceName;
      const catBadge = document.createElement('span');
      catBadge.className = `badge ${categoryBadgeClass(item.category)}`;
      catBadge.textContent = item.category;
      nameWrap.append(strong, catBadge);
      if (item.highestCost) {
        const topBadge = document.createElement('span');
        topBadge.className = 'badge badge-orange';
        topBadge.textContent = 'Top Cost';
        nameWrap.append(topBadge);
      }
      nameTd.append(nameWrap);

      const shareTd = document.createElement('td');
      shareTd.className = 'num';
      const shareWrap = document.createElement('div');
      shareWrap.className = 'budget-share-cell';
      const mini = document.createElement('div');
      mini.className = 'budget-share-mini';
      const miniFill = document.createElement('span');
      miniFill.style.width = `${Math.min(100, Math.max(0, item.costContributionPercent)).toFixed(1)}%`;
      mini.append(miniFill);
      const pctText = document.createElement('span');
      pctText.textContent = formatPct(item.costContributionPercent);
      shareWrap.append(mini, pctText);
      shareTd.append(shareWrap);

      tr.append(
        createCell(`#${item.rank}`, 'num'),
        nameTd,
        createCell(`${item.powerWatts}`, 'num'),
        createCell(`${item.hoursPerDay}`, 'num'),
        createCell(kwhFormatter.format(item.dailyKwh), 'num'),
        createCell(kwhFormatter.format(item.monthlyKwh), 'num'),
        createCell(formatCurrency(item.monthlyCost), 'num'),
        shareTd
      );
      budgetBreakdownBody.append(tr);
    });

    budgetSuggestionsList.textContent = '';
    if (!res.optimizationSuggestions || res.optimizationSuggestions.length === 0) {
      const emptyTip = document.createElement('p');
      emptyTip.className = 'hint';
      emptyTip.textContent = 'No actionable runtime reductions available for the current zero-tariff or zero-hour appliances.';
      budgetSuggestionsList.append(emptyTip);
    } else {
      res.optimizationSuggestions.forEach((s) => {
        const card = document.createElement('article');
        card.className = 'budget-suggestion-card';

        const head = document.createElement('div');
        head.className = 'budget-suggestion-head';
        const title = document.createElement('strong');
        title.textContent = s.applianceName;
        const ruleBadge = document.createElement('span');
        ruleBadge.className = `badge ${s.ruleId === 'SMART_SCHEDULING' ? 'badge-purple' : 'badge-blue'}`;
        ruleBadge.textContent = s.ruleId === 'SMART_SCHEDULING'
          ? 'Smart Scheduling Opportunity'
          : (s.ruleId === 'DUTY_CYCLE' ? 'Duty Cycle Trim' : 'Runtime Reduction');
        head.append(title, ruleBadge);

        const changeP = document.createElement('p');
        changeP.className = 'budget-suggestion-change';
        changeP.textContent = s.suggestedChangeText;

        const descP = document.createElement('p');
        descP.className = 'budget-suggestion-desc';
        descP.textContent = s.explanation;

        const metrics = document.createElement('div');
        metrics.className = 'budget-suggestion-metrics';
        const m1 = document.createElement('div');
        m1.innerHTML = '<span>Current Est.</span>';
        const m1Val = document.createElement('strong');
        m1Val.textContent = `${formatCurrency(s.currentMonthlyCost)}/mo`;
        m1.append(m1Val);

        const m2 = document.createElement('div');
        m2.innerHTML = '<span>Revised Est.</span>';
        const m2Val = document.createElement('strong');
        m2Val.textContent = `${formatCurrency(s.estimatedRevisedMonthlyCost)}/mo`;
        m2.append(m2Val);

        const m3 = document.createElement('div');
        m3.innerHTML = '<span>Est. Savings</span>';
        const m3Val = document.createElement('strong');
        m3Val.className = 'budget-savings-pill';
        m3Val.textContent = `${formatCurrency(s.potentialMonthlySavings)}/mo`;
        m3.append(m3Val);
        metrics.append(m1, m2, m3);

        const footer = document.createElement('div');
        footer.className = 'budget-suggestion-footer';
        const disclaimer = document.createElement('span');
        disclaimer.className = 'hint';
        disclaimer.textContent = `Saves ~${formatKwh(s.potentialMonthlyKwhSaved)}/mo (not applied)`;

        const actionBtn = document.createElement('button');
        actionBtn.type = 'button';
        actionBtn.className = 'secondary-btn';
        if (s.ruleId === 'SMART_SCHEDULING') {
          actionBtn.textContent = 'Open Smart Scheduling';
          actionBtn.addEventListener('click', () => navigateTo('scheduling'));
        } else {
          actionBtn.textContent = 'Try in Simulator';
          actionBtn.addEventListener('click', () => {
            navigateTo('savings');
            const idx = state.appliances.findIndex((a) => a.applianceName === s.applianceName);
            if (idx >= 0) {
              simApplianceSelect.value = String(idx);
              simTargetHoursInput.value = String(s.suggestedHoursPerDay);
              updateSimulatorBaseline();
            }
          });
        }
        footer.append(disclaimer, actionBtn);

        card.append(head, changeP, descP, metrics, footer);
        budgetSuggestionsList.append(card);
      });
    }
  }

  function renderBudget() {
    if (!budgetAmountInput || !budgetMonthInput || !budgetModeSelect) return;

    budgetTariffDisplay.textContent = `${formatRate(state.tariffPerKwh)} / kWh`;
    if (!state.budgetConfig.budgetMonth) {
      state.budgetConfig.budgetMonth = getCurrentYearMonth();
    }
    budgetAmountInput.value = state.budgetConfig.monthlyBudget === '' ? '' : String(state.budgetConfig.monthlyBudget);
    budgetMonthInput.value = state.budgetConfig.budgetMonth;

    const days = getDaysInMonth(state.budgetConfig.budgetMonth);
    budgetMonthDaysHint.textContent = `${formatBudgetMonthLabel(state.budgetConfig.budgetMonth)} (${days} calendar days)`;

    const scheduleAvailable = hasValidScheduleForBudget();
    const scheduledOpt = Array.from(budgetModeSelect.options || []).find((o) => o.value === 'SCHEDULED');
    if (scheduledOpt) {
      scheduledOpt.disabled = !scheduleAvailable;
    }

    if (!scheduleAvailable && state.budgetConfig.calculationMode === 'SCHEDULED') {
      state.budgetConfig.calculationMode = 'HOUSEHOLD';
      persistBudgetConfig();
    }
    budgetModeSelect.value = state.budgetConfig.calculationMode;

    if (scheduleAvailable) {
      const sched = state.latestSchedule;
      budgetScheduleStatusHint.textContent = `Smart Schedule available (${sched.scheduledCount}/${sched.scheduledAppliances.length} scheduled, ${formatKwh(sched.totalScheduledDailyKwh)}/day)`;
    } else {
      budgetScheduleStatusHint.textContent = 'Scheduled Consumption Estimate unavailable: generate a valid schedule in Smart Scheduling first.';
    }

    if (state.appliances.length === 0) {
      budgetEmptyState.hidden = false;
      budgetResultsArea.hidden = true;
      setBanner(budgetStaleNotice, '');
    } else {
      budgetEmptyState.hidden = true;
      renderBudgetResults();
    }
  }

  budgetAmountInput.addEventListener('input', () => {
    const raw = budgetAmountInput.value.trim();
    state.budgetConfig.monthlyBudget = raw === '' ? '' : raw;
    persistBudgetConfig();
    invalidateBudgetResult('Monthly budget amount changed. Save & Analyze Budget to view updated results.');
  });

  budgetMonthInput.addEventListener('change', () => {
    const val = (budgetMonthInput.value || '').trim() || getCurrentYearMonth();
    state.budgetConfig.budgetMonth = val;
    const days = getDaysInMonth(val);
    budgetMonthDaysHint.textContent = `${formatBudgetMonthLabel(val)} (${days} calendar days)`;
    persistBudgetConfig();
    invalidateBudgetResult('Budget month changed. Save & Analyze Budget to recalculate calendar forecast.');
  });

  budgetModeSelect.addEventListener('change', () => {
    const selected = budgetModeSelect.value;
    if (selected === 'SCHEDULED' && !hasValidScheduleForBudget()) {
      budgetModeSelect.value = 'HOUSEHOLD';
      state.budgetConfig.calculationMode = 'HOUSEHOLD';
      persistBudgetConfig();
      setBanner(budgetServerError, 'Scheduled Consumption Estimate requires a valid, up-to-date schedule from Smart Scheduling.');
      return;
    }
    setBanner(budgetServerError, '');
    state.budgetConfig.calculationMode = VALID_BUDGET_MODES.has(selected) ? selected : 'HOUSEHOLD';
    persistBudgetConfig();
    invalidateBudgetResult('Calculation basis changed. Save & Analyze Budget to view updated results.');
  });

  attachValidation(budgetConfigForm);

  budgetResetBtn.addEventListener('click', () => {
    setBanner(budgetServerError, '');
    setBanner(budgetStaleNotice, '');
    resetFormValidation(budgetConfigForm);
    state.budgetConfig = {
      monthlyBudget: '',
      budgetMonth: getCurrentYearMonth(),
      calculationMode: 'HOUSEHOLD'
    };
    state.latestBudgetResult = null;
    clearSavedBudgetResult();
    persistBudgetConfig();
    renderBudget();
    flashGlobalStatus('Reset monthly budget configuration.');
  });

  budgetConfigForm.addEventListener('submit', async (event) => {
    event.preventDefault();
    setBanner(budgetServerError, '');
    setBanner(budgetStaleNotice, '');

    const rawBudget = budgetAmountInput.value.trim();
    const budgetVal = Number(rawBudget);
    if (!rawBudget || !Number.isFinite(budgetVal) || budgetVal <= 0 || budgetVal > 10000000) {
      state.latestBudgetResult = null;
      clearSavedBudgetResult();
      renderBudgetResults();
      budgetAmountInput.classList.add('user-invalid-fallback');
      budgetAmountInput.setAttribute('aria-invalid', 'true');
      linkError(budgetAmountInput, true);
      setBanner(budgetServerError, 'Please enter a valid positive monthly budget greater than ₹0.');
      return;
    }
    budgetAmountInput.classList.remove('user-invalid-fallback');
    budgetAmountInput.setAttribute('aria-invalid', 'false');
    linkError(budgetAmountInput, false);

    const monthVal = (budgetMonthInput.value || '').trim();
    if (!/^\d{4}-\d{2}$/.test(monthVal)) {
      state.latestBudgetResult = null;
      clearSavedBudgetResult();
      renderBudgetResults();
      budgetMonthInput.classList.add('user-invalid-fallback');
      budgetMonthInput.setAttribute('aria-invalid', 'true');
      linkError(budgetMonthInput, true);
      setBanner(budgetServerError, 'Please select a valid budget month (YYYY-MM).');
      return;
    }
    budgetMonthInput.classList.remove('user-invalid-fallback');
    budgetMonthInput.setAttribute('aria-invalid', 'false');
    linkError(budgetMonthInput, false);

    const mode = budgetModeSelect.value === 'SCHEDULED' ? 'SCHEDULED' : 'HOUSEHOLD';
    if (mode === 'SCHEDULED' && !hasValidScheduleForBudget()) {
      state.latestBudgetResult = null;
      clearSavedBudgetResult();
      renderBudgetResults();
      setBanner(budgetServerError, 'No valid generated schedule is available. Generate a schedule in Smart Scheduling or select Normal Household Estimate.');
      return;
    }

    state.budgetConfig = {
      monthlyBudget: budgetVal,
      budgetMonth: monthVal,
      calculationMode: mode
    };
    persistBudgetConfig();

    if (state.appliances.length === 0) {
      state.latestBudgetResult = null;
      clearSavedBudgetResult();
      renderBudget();
      flashGlobalStatus('Monthly budget saved. Add appliances to run full budget analysis.');
      return;
    }

    const payload = {
      monthlyBudget: budgetVal,
      tariffPerKwh: Number(state.tariffPerKwh),
      budgetMonth: monthVal,
      calculationMode: mode,
      appliances: buildBudgetAppliancesPayload(mode)
    };

    budgetAnalyzeBtn.disabled = true;
    budgetAnalyzeBtn.textContent = 'Analyzing...';

    try {
      const response = await fetch('/api/budget/analyze', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });
      const data = await response.json();
      if (!response.ok) {
        state.latestBudgetResult = null;
        clearSavedBudgetResult();
        renderBudgetResults();
        setBanner(budgetServerError, data.error || 'Unable to analyze energy budget.');
        return;
      }
      state.latestBudgetResult = data;
      persistBudgetResult(data);
      renderBudgetResults();
      recordActivity(`Analyzed ${data.budgetMonthLabel} budget (${formatCurrency(data.monthlyBudget)}, ${formatPct(data.utilizationPercent)} used)`);
      flashGlobalStatus(`Budget analyzed for ${data.budgetMonthLabel} (${data.alert.title}).`);
    } catch {
      state.latestBudgetResult = null;
      clearSavedBudgetResult();
      renderBudgetResults();
      setBanner(budgetServerError, 'Network error while contacting the WattWise budget service.');
    } finally {
      budgetAnalyzeBtn.disabled = false;
      budgetAnalyzeBtn.textContent = 'Save & Analyze Budget';
    }
  });

  // --- View 5: Reports (CSV Export + Print-to-PDF) ---
  const reportsExportCsvBtn = document.getElementById('reports-export-csv-btn');
  const reportsPrintPdfBtn = document.getElementById('reports-print-pdf-btn');
  const reportsError = document.getElementById('reports-error');
  const reportSummaryCards = document.getElementById('report-summary-cards');
  const reportDateValue = document.getElementById('report-date-value');
  const reportTariffValue = document.getElementById('report-tariff-value');
  const reportApplianceCount = document.getElementById('report-appliance-count');
  const reportEmptyState = document.getElementById('report-empty-state');
  const reportContentWrap = document.getElementById('report-content-wrap');
  const reportAppliancesBody = document.getElementById('report-appliances-tbody');
  const reportTotalDailyKwh = document.getElementById('report-total-daily-kwh');
  const reportTotalMonthlyKwh = document.getElementById('report-total-monthly-kwh');
  const reportTotalYearlyKwh = document.getElementById('report-total-yearly-kwh');
  const reportTotalDailyCost = document.getElementById('report-total-daily-cost');
  const reportTotalMonthlyCost = document.getElementById('report-total-monthly-cost');
  const reportTotalYearlyCost = document.getElementById('report-total-yearly-cost');
  const reportPrintDailyKwh = document.getElementById('report-print-daily-kwh');
  const reportPrintMonthlyKwh = document.getElementById('report-print-monthly-kwh');
  const reportPrintYearlyKwh = document.getElementById('report-print-yearly-kwh');
  const reportPrintDailyCost = document.getElementById('report-print-daily-cost');
  const reportPrintMonthlyCost = document.getElementById('report-print-monthly-cost');
  const reportPrintYearlyCost = document.getElementById('report-print-yearly-cost');
  const reportHistoryContainer = document.getElementById('report-history-container');

  const renderReportHistory = () => {
    reportHistoryContainer.textContent = '';
    if (state.downloads.length === 0) {
      reportHistoryContainer.append(createEmptyNotice('No CSV downloads or print exports recorded in this browser yet.'));
      return;
    }

    const wrap = document.createElement('div');
    wrap.className = 'table-wrap';
    const table = document.createElement('table');
    const thead = document.createElement('thead');
    const htr = document.createElement('tr');
    ['Report Filename', 'Format', 'Export Date & Time', 'Appliances', 'Tariff', 'Status'].forEach((h) => {
      htr.append(createCell(h));
    });
    thead.append(htr);

    const tbody = document.createElement('tbody');
    state.downloads.forEach((d) => {
      const tr = document.createElement('tr');
      const formatLabel = d.format || (d.type === 'CSV Report' ? 'CSV' : d.type === 'Print / PDF' ? 'PDF' : d.type || 'CSV');
      const filenameLabel = d.filename || (formatLabel === 'CSV' ? 'wattwise-household-report.csv' : 'wattwise-household-report.pdf');
      const statusLabel = d.status || 'Recorded';

      const formatTd = document.createElement('td');
      const formatBadge = document.createElement('span');
      formatBadge.className = `badge ${formatLabel === 'CSV' ? 'badge-blue' : 'badge-purple'}`;
      formatBadge.textContent = formatLabel;
      formatTd.append(formatBadge);

      const statusTd = document.createElement('td');
      const statusBadge = document.createElement('span');
      statusBadge.className = `badge ${statusLabel === 'Downloaded' ? 'badge-emerald' : 'badge-neutral'}`;
      statusBadge.textContent = statusLabel;
      statusTd.append(statusBadge);

      tr.append(
        createCell(filenameLabel),
        formatTd,
        createCell(d.timestamp),
        createCell(String(d.count), 'num'),
        createCell(`${formatRate(d.tariff)}/kWh`, 'num'),
        statusTd
      );
      tbody.append(tr);
    });

    table.append(thead, tbody);
    wrap.append(table);
    reportHistoryContainer.append(wrap);
  };

  const renderReports = () => {
    reportDateValue.textContent = new Date().toISOString().slice(0, 10);
    reportTariffValue.textContent = `${formatRate(state.tariffPerKwh)} / kWh`;

    const a = state.analysis;
    if (!a || a.appliances.length === 0) {
      reportApplianceCount.textContent = '0';
      reportSummaryCards.hidden = true;
      reportEmptyState.hidden = false;
      reportContentWrap.hidden = true;
      renderReportHistory();
      return;
    }

    reportApplianceCount.textContent = String(a.appliances.length);
    reportSummaryCards.hidden = false;
    reportEmptyState.hidden = true;
    reportContentWrap.hidden = false;
    reportAppliancesBody.textContent = '';

    a.appliances.forEach((item, idx) => {
      const cat = state.appliances[idx]?.category || 'Other';
      const catTd = document.createElement('td');
      const catBadge = document.createElement('span');
      catBadge.className = `badge ${categoryBadgeClass(cat)}`;
      catBadge.textContent = cat;
      catTd.append(catBadge);

      const tr = document.createElement('tr');
      tr.append(
        createCell(item.applianceName),
        catTd,
        createCell(String(item.powerWatts), 'num'),
        createCell(String(item.hoursPerDay), 'num'),
        createCell(kwhFormatter.format(item.dailyKwh), 'num'),
        createCell(kwhFormatter.format(item.monthlyKwh), 'num'),
        createCell(kwhFormatter.format(item.yearlyKwh), 'num'),
        createCell(formatCurrency(item.dailyCost), 'num'),
        createCell(formatCurrency(item.monthlyCost), 'num'),
        createCell(formatCurrency(item.yearlyCost), 'num')
      );
      reportAppliancesBody.append(tr);
    });

    reportTotalDailyKwh.textContent = formatKwh(a.totalDailyKwh);
    reportTotalMonthlyKwh.textContent = formatKwh(a.totalMonthlyKwh);
    reportTotalYearlyKwh.textContent = formatKwh(a.totalYearlyKwh);
    reportTotalDailyCost.textContent = formatCurrency(a.totalDailyCost);
    reportTotalMonthlyCost.textContent = formatCurrency(a.totalMonthlyCost);
    reportTotalYearlyCost.textContent = formatCurrency(a.totalYearlyCost);

    reportPrintDailyKwh.textContent = formatKwh(a.totalDailyKwh);
    reportPrintMonthlyKwh.textContent = formatKwh(a.totalMonthlyKwh);
    reportPrintYearlyKwh.textContent = formatKwh(a.totalYearlyKwh);
    reportPrintDailyCost.textContent = formatCurrency(a.totalDailyCost);
    reportPrintMonthlyCost.textContent = formatCurrency(a.totalMonthlyCost);
    reportPrintYearlyCost.textContent = formatCurrency(a.totalYearlyCost);
    renderReportHistory();
  };

  const extractDownloadFilename = (disposition) => {
    if (!disposition) return 'wattwise-household-report.csv';
    const match = disposition.match(/filename="([^"]+)"/i);
    return match ? match[1] : 'wattwise-household-report.csv';
  };

  const reportsExportCsvLabel = reportsExportCsvBtn.querySelector('span');

  reportsExportCsvBtn.addEventListener('click', async () => {
    setBanner(reportsError, '');
    if (state.appliances.length === 0) {
      setBanner(reportsError, 'Add at least one appliance before exporting a CSV report.');
      return;
    }

    reportsExportCsvBtn.disabled = true;
    if (reportsExportCsvLabel) reportsExportCsvLabel.textContent = 'Exporting...';

    try {
      const response = await fetch('/api/export-csv', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          tariffPerKwh: Number(state.tariffPerKwh),
          appliances: state.appliances.map((item) => ({
            applianceName: item.applianceName,
            powerWatts: Number(item.powerWatts),
            hoursPerDay: Number(item.hoursPerDay)
          }))
        })
      });

      if (!response.ok) {
        const errData = await response.json().catch(() => null);
        setBanner(reportsError, errData?.error || 'Unable to export CSV report.');
        return;
      }

      const blob = await response.blob();
      const filename = extractDownloadFilename(response.headers.get('Content-Disposition'));
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = filename;
      document.body.append(link);
      link.click();
      link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);

      recordDownload({ filename, format: 'CSV', status: 'Downloaded' });
      recordActivity(`Exported ${filename}`);
      flashGlobalStatus(`Downloaded ${filename}.`);
    } catch {
      setBanner(reportsError, 'Network error while exporting CSV report.');
    } finally {
      reportsExportCsvBtn.disabled = false;
      if (reportsExportCsvLabel) reportsExportCsvLabel.textContent = 'Export Household CSV';
    }
  });

  reportsPrintPdfBtn.addEventListener('click', () => {
    setBanner(reportsError, '');
    if (state.appliances.length === 0) {
      setBanner(reportsError, 'Add at least one appliance before printing or saving as PDF.');
      return;
    }
    recordDownload({
      filename: `wattwise-household-report-${new Date().toISOString().slice(0, 10)}.pdf`,
      format: 'PDF',
      status: 'Print Dialog Opened'
    });
    recordActivity('Opened printable household report');
    window.print();
  });

  // --- View 6: Settings & Data Management ---
  const settingsTariffForm = document.getElementById('settings-tariff-form');
  const tariffInput = document.getElementById('hh-tariffPerKwh');
  const settingsCurrentTariffBadge = document.getElementById('settings-current-tariff-badge');
  const settingsSaveTariffBtn = document.getElementById('settings-save-tariff-btn');
  const settingsTariffError = document.getElementById('settings-tariff-error');
  const settingsDataMessage = document.getElementById('settings-data-message');
  const settingsDataError = document.getElementById('settings-data-error');
  const exportBackupSummary = document.getElementById('export-backup-summary');
  const exportJsonBtn = document.getElementById('export-json-btn');
  const restoreJsonInput = document.getElementById('restore-json-input');
  const restoreSelectedFile = document.getElementById('restore-selected-file');
  const confirmRestoreDialog = document.getElementById('confirm-restore-dialog');
  const restoreDialogMessage = document.getElementById('restore-dialog-message');
  const confirmRestoreYes = document.getElementById('confirm-restore-yes');
  const confirmRestoreNo = document.getElementById('confirm-restore-no');
  const clearDataBtn = document.getElementById('clear-data-btn');
  const confirmClearDialog = document.getElementById('confirm-clear-dialog');
  const confirmClearYes = document.getElementById('confirm-clear-yes');
  const confirmClearNo = document.getElementById('confirm-clear-no');

  let pendingRestore = null;

  const renderSettingsSummary = () => {
    settingsCurrentTariffBadge.textContent = `Current: ${formatRate(state.tariffPerKwh)} / kWh`;
    const count = state.appliances.length;
    exportBackupSummary.textContent = `${count} appliance${count === 1 ? '' : 's'} ready for export`;
  };

  attachValidation(settingsTariffForm);

  settingsTariffForm.addEventListener('submit', async (event) => {
    event.preventDefault();
    setBanner(settingsTariffError, '');
    if (!validateFormFields(settingsTariffForm)) return;

    const newTariff = Number(tariffInput.value);
    settingsSaveTariffBtn.disabled = true;
    settingsSaveTariffBtn.textContent = 'Saving...';

    try {
      if (state.appliances.length === 0) {
        state.tariffPerKwh = newTariff;
        persistHousehold();
        renderAllViews();
      } else {
        const res = await syncHouseholdAndRecommendations(state.appliances, newTariff);
        if (!res.ok) {
          setBanner(settingsTariffError, res.error);
          return;
        }
      }
      recordActivity(`Updated electricity tariff to ${formatRate(newTariff)}/kWh`);
      flashGlobalStatus(`Electricity rate saved (${formatRate(newTariff)}/kWh).`);
    } catch {
      setBanner(settingsTariffError, 'Network error while recalculating with new tariff.');
    } finally {
      settingsSaveTariffBtn.disabled = false;
      settingsSaveTariffBtn.textContent = 'Save Tariff & Recalculate';
    }
  });

  exportJsonBtn.addEventListener('click', () => {
    setBanner(settingsDataError, '');
    setBanner(settingsDataMessage, '');
    const backup = {
      app: 'WattWise',
      version: 1,
      exportedAt: new Date().toISOString(),
      tariffPerKwh: state.tariffPerKwh,
      appliances: state.appliances
    };
    const blob = new Blob([JSON.stringify(backup, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `wattwise-backup-${new Date().toISOString().slice(0, 10)}.json`;
      document.body.append(link);
      link.click();
      link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);

    setBanner(settingsDataMessage, 'Household JSON backup downloaded.');
    recordActivity('Exported household JSON backup');
  });

  const validateRestoredPayload = (parsed) => {
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      return 'Backup file must contain a JSON object.';
    }
    const tariff = Number(parsed.tariffPerKwh);
    if (!Number.isFinite(tariff) || tariff < 0 || tariff > 100) {
      return 'Backup tariffPerKwh must be a number between 0 and 100.';
    }
    if (!Array.isArray(parsed.appliances)) {
      return 'Backup must contain an appliances array.';
    }
    if (parsed.appliances.length > 100) {
      return 'Backup cannot contain more than 100 appliances.';
    }
    for (let i = 0; i < parsed.appliances.length; i++) {
      const item = parsed.appliances[i];
      if (!item || typeof item !== 'object') {
        return `Appliance #${i + 1} is invalid.`;
      }
      const name = typeof item.applianceName === 'string' ? item.applianceName.trim() : '';
      const watts = Number(item.powerWatts);
      const hours = Number(item.hoursPerDay);
      if (!name || name.length > 80) {
        return `Appliance #${i + 1} has an invalid name.`;
      }
      if (!Number.isFinite(watts) || watts <= 0 || watts > 100000) {
        return `Appliance #${i + 1} powerWatts must be between 1 and 100,000.`;
      }
      if (!Number.isFinite(hours) || hours < 0 || hours > 24) {
        return `Appliance #${i + 1} hoursPerDay must be between 0 and 24.`;
      }
    }
    return null;
  };

  const applyRestoredBackup = async ({ normalizedAppliances, tariff, filename }) => {
    const res = await syncHouseholdAndRecommendations(normalizedAppliances, tariff);
    if (!res.ok) {
      setBanner(settingsDataError, res.error);
      return;
    }
    tariffInput.value = String(state.tariffPerKwh);
    resetFormValidation(settingsTariffForm);
    setBanner(settingsDataMessage, `Restored ${state.appliances.length} appliance(s) from ${filename}.`);
    recordActivity(`Restored ${state.appliances.length} appliance(s) from ${filename}`);
    flashGlobalStatus(`Restored ${state.appliances.length} appliance(s) from backup.`);
  };

  restoreJsonInput.addEventListener('change', async (event) => {
    setBanner(settingsDataError, '');
    setBanner(settingsDataMessage, '');
    const file = event.target.files?.[0];
    restoreJsonInput.value = '';
    if (!file) return;

    restoreSelectedFile.textContent = file.name;

    try {
      const text = await file.text();
      const parsed = JSON.parse(text);
      const validationError = validateRestoredPayload(parsed);
      if (validationError) {
        setBanner(settingsDataError, validationError);
        return;
      }

      const normalizedAppliances = parsed.appliances.map((item) => ({
        applianceName: item.applianceName.trim(),
        category: VALID_CATEGORIES.has(item.category) ? item.category : 'Other',
        powerWatts: Number(item.powerWatts),
        hoursPerDay: Number(item.hoursPerDay)
      }));
      const restoredTariff = Number(parsed.tariffPerKwh);

      if (state.appliances.length > 0) {
        pendingRestore = { normalizedAppliances, tariff: restoredTariff, filename: file.name };
        restoreDialogMessage.textContent =
          `Restoring "${file.name}" (${normalizedAppliances.length} appliance(s) at ${formatRate(restoredTariff)}/kWh) will overwrite your current ${state.appliances.length} saved appliance(s).`;
        if (typeof confirmRestoreDialog.showModal === 'function') {
          confirmRestoreDialog.showModal();
        } else if (window.confirm(restoreDialogMessage.textContent)) {
          await applyRestoredBackup(pendingRestore);
          pendingRestore = null;
        }
        return;
      }

      await applyRestoredBackup({ normalizedAppliances, tariff: restoredTariff, filename: file.name });
    } catch {
      setBanner(settingsDataError, 'Invalid JSON backup file. Please select a valid WattWise backup.');
    }
  });

  confirmRestoreNo.addEventListener('click', () => {
    pendingRestore = null;
    confirmRestoreDialog.close();
  });

  confirmRestoreYes.addEventListener('click', async () => {
    const payload = pendingRestore;
    pendingRestore = null;
    confirmRestoreDialog.close();
    if (!payload) return;
    try {
      await applyRestoredBackup(payload);
    } catch {
      setBanner(settingsDataError, 'Network error while restoring household backup.');
    }
  });

  clearDataBtn.addEventListener('click', () => {
    if (typeof confirmClearDialog.showModal === 'function') {
      confirmClearDialog.showModal();
    } else if (window.confirm('Clear all saved household appliances, activity, and export history?')) {
      confirmClearYes.click();
    }
  });

  confirmClearNo.addEventListener('click', () => confirmClearDialog.close());

  confirmClearYes.addEventListener('click', () => {
    confirmClearDialog.close();
    exitEditMode();
    state.appliances = [];
    state.analysis = null;
    state.advancedAnalysis = null;
    state.recommendations = null;
    state.latestSimulation = null;
    state.schedulePrefs = {};
    state.exclusiveScheduling = false;
    state.latestSchedule = null;
    state.budgetConfig = {
      monthlyBudget: '',
      budgetMonth: getCurrentYearMonth(),
      calculationMode: 'HOUSEHOLD'
    };
    state.latestBudgetResult = null;
    state.activity = [];
    state.downloads = [];
    try {
      localStorage.removeItem(STORAGE_KEYS.HOUSEHOLD);
      localStorage.removeItem(STORAGE_KEYS.ACTIVITY);
      localStorage.removeItem(STORAGE_KEYS.DOWNLOADS);
      localStorage.removeItem(STORAGE_KEYS.SCHEDULE_PREFS);
      localStorage.removeItem(STORAGE_KEYS.SCHEDULE_RESULT);
      localStorage.removeItem(STORAGE_KEYS.BUDGET_CONFIG);
      localStorage.removeItem(STORAGE_KEYS.BUDGET_RESULT);
    } catch {
      // Ignore storage errors
    }
    setBanner(schedStaleNotice, '');
    setBanner(budgetStaleNotice, '');
    renderAllViews();
    restoreSelectedFile.textContent = 'No file selected';
    setBanner(settingsDataError, '');
    setBanner(settingsDataMessage, 'All locally stored household data has been cleared.');
    flashGlobalStatus('Cleared all household data from this browser.');
  });

  // --- Global Render Orchestrator ---
  function renderAllViews() {
    renderDashboard();
    renderAppliancesTable();
    renderAnalytics();
    refreshSimulatorOptions();
    renderRecommendations();
    renderScheduling();
    renderBudget();
    renderReports();
    renderSettingsSummary();
  }

  // --- Initial Bootstrapping ---
  const bootstrap = async () => {
    applyTheme(getCurrentTheme(), false);

    const savedHousehold = readJsonStorage(STORAGE_KEYS.HOUSEHOLD, null);
    const savedActivity = readJsonStorage(STORAGE_KEYS.ACTIVITY, []);
    const savedDownloads = readJsonStorage(STORAGE_KEYS.DOWNLOADS, []);
    const savedSchedulePrefs = readJsonStorage(STORAGE_KEYS.SCHEDULE_PREFS, null);
    const savedBudgetConfig = readJsonStorage(STORAGE_KEYS.BUDGET_CONFIG, null);

    if (Array.isArray(savedActivity)) state.activity = savedActivity;
    if (Array.isArray(savedDownloads)) state.downloads = savedDownloads;
    if (savedSchedulePrefs && typeof savedSchedulePrefs === 'object') {
      if (savedSchedulePrefs.schemaVersion === 2) {
        if (typeof savedSchedulePrefs.exclusiveScheduling === 'boolean') {
          state.exclusiveScheduling = savedSchedulePrefs.exclusiveScheduling;
        }
        if (savedSchedulePrefs.prefs && typeof savedSchedulePrefs.prefs === 'object') {
          state.schedulePrefs = savedSchedulePrefs.prefs;
        }
      } else {
        state.exclusiveScheduling = false;
        state.schedulePrefs = {};
      }
    }

    if (savedBudgetConfig && typeof savedBudgetConfig === 'object' && savedBudgetConfig.schemaVersion === 2) {
      const rawBudget = savedBudgetConfig.monthlyBudget;
      const validBudget = rawBudget === '' || (Number.isFinite(Number(rawBudget)) && Number(rawBudget) > 0 && Number(rawBudget) <= 10000000);
      const validMonth = typeof savedBudgetConfig.budgetMonth === 'string' && /^\d{4}-\d{2}$/.test(savedBudgetConfig.budgetMonth);
      const validMode = VALID_BUDGET_MODES.has(savedBudgetConfig.calculationMode);
      state.budgetConfig = {
        monthlyBudget: validBudget ? rawBudget : '',
        budgetMonth: validMonth ? savedBudgetConfig.budgetMonth : getCurrentYearMonth(),
        calculationMode: validMode ? savedBudgetConfig.calculationMode : 'HOUSEHOLD'
      };
    } else {
      try {
        localStorage.removeItem(STORAGE_KEYS.BUDGET_CONFIG);
      } catch {
        // Ignore storage errors
      }
    }

    try {
      const savedView = localStorage.getItem(STORAGE_KEYS.VIEW);
      if (savedView && VIEW_META[savedView]) {
        navigateTo(savedView);
      } else {
        navigateTo('dashboard');
      }
    } catch {
      navigateTo('dashboard');
    }

    if (savedHousehold && validateRestoredPayload(savedHousehold) === null) {
      state.tariffPerKwh = Number(savedHousehold.tariffPerKwh);
      tariffInput.value = String(state.tariffPerKwh);
      const restored = savedHousehold.appliances.map((item) => ({
        applianceName: item.applianceName.trim(),
        category: VALID_CATEGORIES.has(item.category) ? item.category : 'Other',
        powerWatts: Number(item.powerWatts),
        hoursPerDay: Number(item.hoursPerDay)
      }));

      if (restored.length > 0) {
        try {
          const res = await syncHouseholdAndRecommendations(restored, state.tariffPerKwh, {
            preserveMatchingSchedule: true
          });
          if (res.ok) {
            return;
          }
          setBanner(hhServerError, res.error);
        } catch {
          setBanner(hhServerError, 'Unable to reach the Java backend to recalculate saved appliances.');
        }
      }
    }

    clearSavedScheduleResult();
    clearSavedBudgetResult();
    renderAllViews();
  };

  bootstrap();
})();
