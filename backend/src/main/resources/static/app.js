(() => {
  const AVATAR_COLORS = ['#0284C7', '#059669', '#D97706', '#7C3AED', '#E11D48'];

  const I18N = {
    uz: {
      subtitle: "Bulut studiyasi va Admin panel",
      pageSub: "Server holati, foydalanuvchilar va bulut firmware build telemetriyasi",
      navOverview: "Umumiy & Admin",
      navBuilds: "Bulut Yig'ish",
      navCatalog: "Platalar & Kutubxonalar",
      navProfile: "Hisob & Profil",
      navApi: "API Explorer",
      signInCta: "Kirish",
      kpiHealth: "Server holati",
      kpiUsers: "Foydalanuvchilar",
      kpiUsersMeta: "PBKDF2-SHA256 + JWT",
      kpiBuilds: "Bulut buildlar",
      kpiCatalog: "Platalar / Kutubxonalar",
      usersTableTitle: "Ro'yxatdan o'tgan foydalanuvchilar",
      buildsTableTitle: "Oxirgi bulut buildlar",
      refresh: "Yangilash",
      colUser: "Dasturchi",
      colEmail: "Email",
      colRoles: "Rol",
      colBoard: "Plata FQBN",
      colStatus: "Holat",
      signInAdminHint: "Server foydalanuvchilarini ko'rish uchun Admin sifatida kiring.",
      noBuildsYet: "Hozircha buildlar yo'q.",
      newBuildTitle: "Yangi bulut firmware build",
      sourceRefLabel: "Sketch manzili",
      startBuildBtn: "▶ Bulut buildni boshlash",
      myBuildsTitle: "Mening buildlarim",
      buildLogsTitle: "Kompilyator loglari",
      downloadFirmware: "⬇ Firmware yuklash",
      boardsHeading: "Qo'llab-quvvatlanadigan platalar",
      librariesHeading: "Kutubxonalar katalogi",
      authSignIn: "Kirish",
      authSignUp: "Ro'yxatdan o'tish",
      fullNameLabel: "To'liq ism",
      usernameLabel: "Foydalanuvchi nomi (@handle)",
      emailOrUserLabel: "Email yoki username",
      passwordLabel: "Parol (kamida 8 belgi)",
      signOut: "Chiqish",
      roleLabel: "Mutaxassislik / Rol",
      orgLabel: "Tashkilot / Lab",
      saveProfile: "Bulut profilini saqlash",
      deleteAccount: "Hisobni butunlay o'chirish",
      deleteConfirm: "Bulut hisobingiz va ma'lumotlaringiz butunlay o'chiriladi. Davom etasizmi?",
      securityTitle: "Xavfsizlik arxitekturasi",
      secItem1: "Parollar PBKDF2-HMAC-SHA256 (210 000 iteratsiya + noyob 128-bit tuz) bilan shifrlanadi.",
      secItem2: "Qisqa muddatli JWT access tokenlar va PostgreSQL'da saqlanuvchi bir martalik refresh tokenlar.",
      secItem3: "Yangi serverda birinchi ro'yxatdan o'tgan foydalanuvchi avtomatik ADMIN huquqini oladi.",
      secItem4: "Eski dev /auth/token endpointi productionda yopiq (HTTP 403).",
      apiExplorerTitle: "MicroIDE REST API v1 (OpenAPI)",
      openApiTitle: "OpenAPI v1 spetsifikatsiyasi",
      healthy: "TAYYOR (UP)",
      offline: "OFFLINE",
      adminNeeded: "Admin panelini ko'rish uchun Hisob & Profil bo'limidan kiring (yangi serverda 1-ro'yxatdan o'tgan foydalanuvchi avtomatik ADMIN bo'ladi).",
      userOnlyNotice: "Siz USER roli bilan kirgansiz. Bulut buildlar, platalar, kutubxonalar va profil siz uchun faol.",
    },
    ru: {
      subtitle: "Облачная студия и Админ-панель",
      pageSub: "Мониторинг сервера, пользователей и облачных сборок прошивок",
      navOverview: "Обзор и Админ",
      navBuilds: "Облачные сборки",
      navCatalog: "Платы и Библиотеки",
      navProfile: "Аккаунт и Профиль",
      navApi: "API Explorer",
      signInCta: "Войти",
      kpiHealth: "Состояние сервера",
      kpiUsers: "Пользователи",
      kpiUsersMeta: "PBKDF2-SHA256 + JWT",
      kpiBuilds: "Облачные сборки",
      kpiCatalog: "Платы / Библиотеки",
      usersTableTitle: "Зарегистрированные пользователи",
      buildsTableTitle: "Последние облачные сборки",
      refresh: "Обновить",
      colUser: "Разработчик",
      colEmail: "Email",
      colRoles: "Роль",
      colBoard: "Плата FQBN",
      colStatus: "Статус",
      signInAdminHint: "Войдите как Admin, чтобы видеть список пользователей.",
      noBuildsYet: "Сборок пока нет.",
      newBuildTitle: "Запуск облачной сборки прошивки",
      sourceRefLabel: "Путь к скетчу",
      startBuildBtn: "▶ Запустить сборку",
      myBuildsTitle: "Мои сборки",
      buildLogsTitle: "Логи компилятора",
      downloadFirmware: "⬇ Скачать прошивку",
      boardsHeading: "Поддерживаемые платы",
      librariesHeading: "Каталог библиотек",
      authSignIn: "Вход",
      authSignUp: "Регистрация",
      fullNameLabel: "Полное имя",
      usernameLabel: "Имя пользователя (@handle)",
      emailOrUserLabel: "Email или логин",
      passwordLabel: "Пароль (мин. 8 символов)",
      signOut: "Выйти",
      roleLabel: "Специализация / Роль",
      orgLabel: "Организация / Лаборатория",
      saveProfile: "Сохранить профиль",
      deleteAccount: "Удалить аккаунт навсегда",
      deleteConfirm: "Ваш облачный аккаунт и данные будут удалены безвозвратно. Продолжить?",
      securityTitle: "Архитектура безопасности",
      secItem1: "Пароли хешируются PBKDF2-HMAC-SHA256 (210 000 итераций + уникальная 128-бит соль).",
      secItem2: "Короткоживущие JWT access токены и одноразовые refresh токены в PostgreSQL.",
      secItem3: "Первый зарегистрированный пользователь на чистом сервере получает роль ADMIN.",
      secItem4: "Тестовый endpoint /auth/token отключён в production (HTTP 403).",
      apiExplorerTitle: "MicroIDE REST API v1 (OpenAPI)",
      openApiTitle: "Спецификация OpenAPI v1",
      healthy: "РАБОТАЕТ (UP)",
      offline: "ОФЛАЙН",
      adminNeeded: "Войдите во вкладке «Аккаунт и Профиль» (первый пользователь на новом сервере автоматически становится ADMIN).",
      userOnlyNotice: "Вы вошли с ролью USER. Облачные сборки, каталог и профиль полностью доступны.",
    },
    en: {
      subtitle: "Cloud Studio & Admin Console",
      pageSub: "Real-time backend health, users, and firmware build telemetry",
      navOverview: "Overview & Admin",
      navBuilds: "Cloud Builds",
      navCatalog: "Boards & Libraries",
      navProfile: "Account & Profile",
      navApi: "API Explorer",
      signInCta: "Sign In",
      kpiHealth: "Backend Readiness",
      kpiUsers: "Registered Users",
      kpiUsersMeta: "PBKDF2-SHA256 + JWT",
      kpiBuilds: "Cloud Builds",
      kpiCatalog: "Boards / Libraries",
      usersTableTitle: "Registered Users",
      buildsTableTitle: "Recent Cloud Builds",
      refresh: "Refresh",
      colUser: "Developer",
      colEmail: "Email",
      colRoles: "Role",
      colBoard: "Board FQBN",
      colStatus: "Status",
      signInAdminHint: "Sign in as Admin to view server users.",
      noBuildsYet: "No builds yet.",
      newBuildTitle: "Trigger Cloud Firmware Build",
      sourceRefLabel: "Source Sketch Path",
      startBuildBtn: "▶ Start Cloud Build",
      myBuildsTitle: "My Cloud Builds",
      buildLogsTitle: "Compiler Log Output",
      downloadFirmware: "⬇ Download Firmware",
      boardsHeading: "Supported Boards",
      librariesHeading: "Curated Libraries",
      authSignIn: "Sign In",
      authSignUp: "Create Account",
      fullNameLabel: "Full Name",
      usernameLabel: "Username (@handle)",
      emailOrUserLabel: "Email / Username",
      passwordLabel: "Password (min 8 chars)",
      signOut: "Sign Out",
      roleLabel: "Role / Specialty",
      orgLabel: "Organization / Lab",
      saveProfile: "Save Cloud Profile",
      deleteAccount: "Delete Account Permanently",
      deleteConfirm: "Your cloud account and data will be permanently deleted. Continue?",
      securityTitle: "Security Architecture",
      secItem1: "Passwords hashed with PBKDF2-HMAC-SHA256 (210,000 iterations + unique 128-bit salt).",
      secItem2: "Short-lived JWT access tokens + single-use rotating refresh tokens persisted in PostgreSQL.",
      secItem3: "First registered user on a fresh server receives initial ADMIN role; subsequent users get USER only.",
      secItem4: "Legacy dev /auth/token endpoint is permanently disabled in production (HTTP 403).",
      apiExplorerTitle: "MicroIDE REST API v1 (OpenAPI)",
      openApiTitle: "OpenAPI v1 Specification",
      healthy: "READY (UP)",
      offline: "OFFLINE",
      adminNeeded: "Sign in from Account & Profile to unlock Admin telemetry (the first user registered on a fresh server automatically gets ADMIN role).",
      userOnlyNotice: "Signed in with USER role. Cloud Builds, Boards/Libraries catalog, and Cloud Profile are active.",
    },
  };

  const state = {
    lang: localStorage.getItem('microide.lang') || 'uz',
    theme: localStorage.getItem('microide.theme') || 'dark',
    accessToken: localStorage.getItem('microide.accessToken') || '',
    refreshToken: localStorage.getItem('microide.refreshToken') || '',
    profile: JSON.parse(localStorage.getItem('microide.profile') || 'null'),
    authMode: 'login',
    selectedColor: 0,
    boards: [],
    libraries: [],
    activeBuildId: null,
  };

  const $ = (id) => document.getElementById(id);
  const t = (key) => (I18N[state.lang] && I18N[state.lang][key]) || I18N.en[key] || key;

  function toast(msg) {
    const el = $('toast');
    el.textContent = msg;
    el.classList.remove('hidden');
    clearTimeout(toast._timer);
    toast._timer = setTimeout(() => el.classList.add('hidden'), 3200);
  }

  function initials(name) {
    const parts = (name || 'ED').trim().split(/\s+/).filter(Boolean);
    if (!parts.length) return 'ED';
    if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
    return (parts[0][0] + parts[1][0]).toUpperCase();
  }

  function applyTheme(theme) {
    state.theme = theme;
    localStorage.setItem('microide.theme', theme);
    document.documentElement.setAttribute('data-theme', theme);
    $('themeToggle').textContent = theme === 'dark' ? '☀' : '☾';
  }

  function applyLang(lang) {
    state.lang = lang;
    localStorage.setItem('microide.lang', lang);
    document.documentElement.lang = lang;
    document.querySelectorAll('[data-lang]').forEach((b) => b.classList.toggle('active', b.dataset.lang === lang));
    document.querySelectorAll('[data-i18n]').forEach((el) => {
      const k = el.dataset.i18n;
      if (I18N[lang][k]) el.textContent = I18N[lang][k];
    });
    updateHeaderForActiveTab();
    renderAuthAndProfile();
  }

  function switchTab(tabId) {
    document.querySelectorAll('.nav-item').forEach((b) => b.classList.toggle('active', b.dataset.tab === tabId));
    document.querySelectorAll('.tab-panel').forEach((p) => p.classList.toggle('active', p.id === `tab-${tabId}`));
    updateHeaderForActiveTab();
    if (tabId === 'overview') loadAdminOverview();
    if (tabId === 'builds') loadMyBuilds();
    if (tabId === 'api') loadOpenApi();
  }

  function updateHeaderForActiveTab() {
    const active = document.querySelector('.nav-item.active');
    const tab = active ? active.dataset.tab : 'overview';
    const map = { overview: 'navOverview', builds: 'navBuilds', catalog: 'navCatalog', profile: 'navProfile', api: 'navApi' };
    $('pageTitle').textContent = t(map[tab] || 'navOverview');
  }

  async function apiFetch(url, opts = {}) {
    const headers = Object.assign({ 'Content-Type': 'application/json' }, opts.headers || {});
    if (state.accessToken) headers['Authorization'] = `Bearer ${state.accessToken}`;
    const res = await fetch(url, Object.assign({}, opts, { headers }));
    return res;
  }

  async function loadSystemHealth() {
    try {
      const [hRes, iRes] = await Promise.all([fetch('/actuator/health/readiness'), fetch('/api/v1/system/info')]);
      const ok = hRes.ok;
      const badge = $('healthBadge');
      badge.classList.toggle('up', ok);
      badge.classList.toggle('down', !ok);
      $('healthText').textContent = ok ? t('healthy') : t('offline');
      $('kpiHealthVal').textContent = ok ? 'UP' : 'DOWN';
      if (iRes.ok) {
        const info = await iRes.json();
        $('serviceVersion').textContent = `v${info.version} · ${info.apiVersion}`;
      }
    } catch {
      $('healthBadge').classList.add('down');
      $('healthText').textContent = t('offline');
      $('kpiHealthVal').textContent = 'OFFLINE';
    }
  }

  async function loadCatalog() {
    try {
      const [bRes, lRes] = await Promise.all([fetch('/api/v1/boards?size=50'), fetch('/api/v1/libraries?size=50')]);
      if (bRes.ok) {
        const data = await bRes.json();
        state.boards = data.items || data || [];
      }
      if (lRes.ok) {
        const data = await lRes.json();
        state.libraries = data.items || data || [];
      }
      $('kpiCatalogVal').textContent = `${state.boards.length} / ${state.libraries.length}`;
      renderCatalog();
      renderBoardSelect();
    } catch (e) {
      console.warn('Catalog load failed', e);
    }
  }

  function renderBoardSelect() {
    const sel = $('buildBoardSelect');
    sel.innerHTML = '';
    const list = state.boards.length ? state.boards : [
      { fqbn: 'esp32:esp32:esp32s3', name: 'ESP32-S3 DevKitC-1' },
      { fqbn: 'arduino:avr:uno', name: 'Arduino Uno R3' },
    ];
    list.forEach((b) => {
      const opt = document.createElement('option');
      opt.value = b.fqbn;
      opt.textContent = `${b.name} (${b.fqbn})`;
      sel.appendChild(opt);
    });
  }

  function renderCatalog() {
    const bq = ($('boardSearch').value || '').toLowerCase();
    const lq = ($('libSearch').value || '').toLowerCase();
    const boardsEl = $('boardsList');
    boardsEl.innerHTML = '';
    state.boards
      .filter((b) => !bq || (b.name + b.fqbn).toLowerCase().includes(bq))
      .forEach((b) => {
        const row = document.createElement('div');
        row.className = 'item-row';
        row.innerHTML = `<div><div class="item-title">${esc(b.name)}</div><div class="item-sub">${esc(b.fqbn)}</div></div>
          <span class="pill">${esc(b.architecture || 'MCU')}</span>`;
        boardsEl.appendChild(row);
      });

    const libsEl = $('librariesList');
    libsEl.innerHTML = '';
    state.libraries
      .filter((l) => !lq || (l.name + (l.summary || '')).toLowerCase().includes(lq))
      .forEach((l) => {
        const row = document.createElement('div');
        row.className = 'item-row';
        row.innerHTML = `<div><div class="item-title">${esc(l.name)}</div><div class="item-sub">${esc(l.summary || l.id)}</div></div>
          <span class="pill ok">v${esc(l.latestVersion || '1.0')}</span>`;
        libsEl.appendChild(row);
      });
  }

  async function loadAdminOverview() {
    const notice = $('adminNotice');
    if (!state.accessToken) {
      notice.textContent = t('adminNeeded');
      notice.classList.remove('hidden');
      return;
    }
    const res = await apiFetch('/api/v1/admin/overview');
    if (res.status === 403) {
      notice.textContent = t('userOnlyNotice');
      notice.classList.remove('hidden');
      return;
    }
    if (!res.ok) {
      notice.textContent = t('adminNeeded');
      notice.classList.remove('hidden');
      return;
    }
    notice.classList.add('hidden');
    const data = await res.json();
    $('kpiUsersVal').textContent = String(data.totalUsers);
    $('kpiBuildsVal').textContent = String(data.recentBuildCount);
    $('kpiCatalogVal').textContent = `${data.boardCount} / ${data.libraryCount}`;
    $('kpiInfraMeta').textContent = `${data.databaseBackend} · ${data.storageBackend}`;
    $('kpiCompilerMeta').textContent = data.workerEnabled ? `${data.compilerMode} (active)` : `${data.compilerMode} (idle)`;
    $('workerModePill').textContent = data.workerEnabled ? 'WORKER ON' : 'WORKER OFF';

    const uBody = $('adminUsersBody');
    uBody.innerHTML = data.recentUsers.length
      ? data.recentUsers.map((u) => `<tr>
          <td><strong>${esc(u.displayName)}</strong><div class="item-sub">@${esc(u.username)}</div></td>
          <td class="mono">${esc(u.email)}</td>
          <td>${(u.roles || []).map((r) => `<span class="pill ${r === 'ADMIN' ? 'ok' : ''}">${esc(r)}</span>`).join(' ')}</td>
        </tr>`).join('')
      : `<tr><td colspan="3" class="muted">—</td></tr>`;

    const bBody = $('adminBuildsBody');
    bBody.innerHTML = data.recentBuilds.length
      ? data.recentBuilds.map((b) => `<tr>
          <td class="mono">${esc(b.id.slice(0, 8))}</td>
          <td class="mono">${esc(b.boardFqbn)}</td>
          <td><span class="pill ${statusClass(b.status)}">${esc(b.status)}</span></td>
        </tr>`).join('')
      : `<tr><td colspan="3" class="muted">${esc(t('noBuildsYet'))}</td></tr>`;
  }

  function statusClass(s) {
    if (s === 'SUCCEEDED') return 'ok';
    if (s === 'FAILED' || s === 'CANCELLED') return 'err';
    return 'warn';
  }

  async function loadMyBuilds() {
    const el = $('myBuildsList');
    if (!state.accessToken) {
      el.innerHTML = `<div class="muted">${esc(t('adminNeeded'))}</div>`;
      return;
    }
    const res = await apiFetch('/api/v1/builds');
    if (!res.ok) return;
    const builds = await res.json();
    if (!builds.length) {
      el.innerHTML = `<div class="muted">${esc(t('noBuildsYet'))}</div>`;
      return;
    }
    el.innerHTML = '';
    builds.forEach((b) => {
      const row = document.createElement('div');
      row.className = 'item-row';
      row.style.cursor = 'pointer';
      row.innerHTML = `<div><div class="item-title">${esc(b.boardFqbn)}</div>
        <div class="item-sub">${esc(b.sourceRef)} · ${esc(b.id.slice(0, 8))}</div></div>
        <span class="pill ${statusClass(b.status)}">${esc(b.status)}</span>`;
      row.addEventListener('click', () => inspectBuild(b.id, b.status));
      el.appendChild(row);
    });
  }

  async function inspectBuild(id, status) {
    state.activeBuildId = id;
    const res = await apiFetch(`/api/v1/builds/${id}/logs`);
    if (res.ok) {
      const logs = await res.json();
      $('buildLogsPre').textContent = logs.map((l) => `[${l.seq}] [${l.level}] ${l.message}`).join('\n') || '(no logs yet)';
    }
    $('downloadArtifactBtn').classList.toggle('hidden', status !== 'SUCCEEDED');
  }

  function renderAuthAndProfile() {
    const signedIn = Boolean(state.accessToken && state.profile);
    $('authCard').classList.toggle('hidden', signedIn);
    $('profileCard').classList.toggle('hidden', !signedIn);
    if (signedIn) {
      const p = state.profile;
      const col = AVATAR_COLORS[p.avatarColorIndex || 0] || AVATAR_COLORS[0];
      $('topAvatar').textContent = initials(p.displayName);
      $('topAvatar').style.background = col;
      $('topUserName').textContent = p.displayName;
      $('profileAvatar').textContent = initials(p.displayName);
      $('profileAvatar').style.background = col;
      $('profileDisplayName').textContent = p.displayName;
      $('profileHandle').textContent = `@${p.username}`;
      $('profileEmail').textContent = p.email;
      $('editDisplayName').value = p.displayName || '';
      $('editUsername').value = p.username || '';
      $('editRoleTitle').value = p.roleTitle || '';
      $('editOrganization').value = p.organization || '';
      state.selectedColor = p.avatarColorIndex || 0;
      renderSwatches();
    } else {
      $('topAvatar').textContent = '?';
      $('topAvatar').style.background = '#475569';
      $('topUserName').textContent = t('signInCta');
    }
  }

  function renderSwatches() {
    const wrap = $('avatarColorPicker');
    wrap.innerHTML = '';
    AVATAR_COLORS.forEach((c, idx) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = `swatch ${state.selectedColor === idx ? 'selected' : ''}`;
      b.style.background = c;
      b.addEventListener('click', () => {
        state.selectedColor = idx;
        renderSwatches();
      });
      wrap.appendChild(b);
    });
  }

  async function loadOpenApi() {
    const pre = $('openApiPre');
    if (pre.dataset.loaded) return;
    const res = await fetch('/api/v1/system/openapi');
    if (res.ok) {
      pre.textContent = await res.text();
      pre.dataset.loaded = '1';
    }
  }

  function esc(str) {
    return String(str ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  }

  // Event listeners
  document.querySelectorAll('.nav-item').forEach((b) => b.addEventListener('click', () => switchTab(b.dataset.tab)));
  document.querySelectorAll('[data-lang]').forEach((b) => b.addEventListener('click', () => applyLang(b.dataset.lang)));
  $('themeToggle').addEventListener('click', () => applyTheme(state.theme === 'dark' ? 'light' : 'dark'));
  $('userPill').addEventListener('click', () => switchTab('profile'));
  $('boardSearch').addEventListener('input', renderCatalog);
  $('libSearch').addEventListener('input', renderCatalog);
  $('refreshAdminBtn').addEventListener('click', loadAdminOverview);
  $('refreshBuildsBtn').addEventListener('click', loadMyBuilds);

  $('authModeLogin').addEventListener('click', () => {
    state.authMode = 'login';
    $('authModeLogin').classList.add('active');
    $('authModeRegister').classList.remove('active');
    $('registerOnlyFields').classList.add('hidden');
    $('authEmailLabel').textContent = t('emailOrUserLabel');
    $('authSubmitBtn').textContent = t('authSignIn');
  });
  $('authModeRegister').addEventListener('click', () => {
    state.authMode = 'register';
    $('authModeRegister').classList.add('active');
    $('authModeLogin').classList.remove('active');
    $('registerOnlyFields').classList.remove('hidden');
    $('authEmailLabel').textContent = t('colEmail');
    $('authSubmitBtn').textContent = t('authSignUp');
  });

  $('authForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const errEl = $('authError');
    errEl.classList.add('hidden');
    const url = state.authMode === 'register' ? '/api/v1/auth/register' : '/api/v1/auth/login';
    const payload = state.authMode === 'register'
      ? {
          email: $('authEmail').value.trim(),
          password: $('authPassword').value,
          displayName: $('authDisplayName').value.trim(),
          username: $('authUsername').value.trim(),
        }
      : { emailOrUsername: $('authEmail').value.trim(), password: $('authPassword').value };

    const res = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
    const body = await res.json().catch(() => ({}));
    if (!res.ok) {
      errEl.textContent = body.detail || `Error ${res.status}`;
      errEl.classList.remove('hidden');
      return;
    }
    state.accessToken = body.accessToken;
    state.refreshToken = body.refreshToken;
    state.profile = body.profile;
    localStorage.setItem('microide.accessToken', state.accessToken);
    localStorage.setItem('microide.refreshToken', state.refreshToken);
    localStorage.setItem('microide.profile', JSON.stringify(state.profile));
    $('authPassword').value = '';
    renderAuthAndProfile();
    loadAdminOverview();
    toast(`✓ ${state.profile.displayName}`);
  });

  $('signOutBtn').addEventListener('click', async () => {
    if (state.refreshToken) {
      fetch('/api/v1/auth/revoke', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: state.refreshToken }),
      }).catch(() => {});
    }
    clearSession();
  });

  $('deleteAccountBtn').addEventListener('click', async () => {
    if (!window.confirm(t('deleteConfirm'))) return;
    const res = await apiFetch('/api/v1/auth/account', { method: 'DELETE' });
    if (res.ok) {
      clearSession();
      toast('✓ Account deleted');
    } else {
      toast(`Delete failed (${res.status})`);
    }
  });

  function clearSession() {
    state.accessToken = '';
    state.refreshToken = '';
    state.profile = null;
    localStorage.removeItem('microide.accessToken');
    localStorage.removeItem('microide.refreshToken');
    localStorage.removeItem('microide.profile');
    renderAuthAndProfile();
    loadAdminOverview();
  }

  $('profileForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const res = await apiFetch('/api/v1/auth/profile', {
      method: 'PUT',
      body: JSON.stringify({
        displayName: $('editDisplayName').value.trim(),
        username: $('editUsername').value.trim(),
        roleTitle: $('editRoleTitle').value.trim(),
        organization: $('editOrganization').value.trim(),
        avatarColorIndex: state.selectedColor,
      }),
    });
    if (res.ok) {
      state.profile = await res.json();
      localStorage.setItem('microide.profile', JSON.stringify(state.profile));
      renderAuthAndProfile();
      toast('✓ Profile updated');
    } else {
      const err = await res.json().catch(() => ({}));
      toast(err.detail || `Error ${res.status}`);
    }
  });

  $('buildForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    if (!state.accessToken) {
      switchTab('profile');
      toast(t('signInCta'));
      return;
    }
    const res = await apiFetch('/api/v1/builds', {
      method: 'POST',
      headers: { 'Idempotency-Key': `web-${Date.now()}` },
      body: JSON.stringify({
        boardFqbn: $('buildBoardSelect').value,
        sourceRef: $('buildSourceRef').value.trim(),
      }),
    });
    if (res.ok) {
      const job = await res.json();
      toast(`Build queued: ${job.id.slice(0, 8)}`);
      await loadMyBuilds();
      await inspectBuild(job.id, job.status);
    } else {
      toast(`Build failed (${res.status})`);
    }
  });

  $('downloadArtifactBtn').addEventListener('click', async () => {
    if (!state.activeBuildId) return;
    const res = await apiFetch(`/api/v1/builds/${state.activeBuildId}/artifact/download`);
    if (!res.ok) return toast(`Download error (${res.status})`);
    const sha = res.headers.get('X-Checksum-Sha256') || '';
    const blob = await res.blob();
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `microide-fw-${state.activeBuildId.slice(0, 8)}.bin`;
    a.click();
    URL.revokeObjectURL(url);
    toast(`✓ SHA-256: ${sha.slice(0, 12)}…`);
  });

  $('pingHealthBtn').addEventListener('click', async () => {
    const r = await fetch('/actuator/health/readiness');
    $('apiResponsePre').textContent = `HTTP ${r.status}\n` + await r.text();
  });
  $('pingInfoBtn').addEventListener('click', async () => {
    const r = await fetch('/api/v1/system/info');
    $('apiResponsePre').textContent = `HTTP ${r.status}\n` + JSON.stringify(await r.json(), null, 2);
  });

  // Boot
  applyTheme(state.theme);
  applyLang(state.lang);
  loadSystemHealth();
  loadCatalog();
  loadAdminOverview();
})();
