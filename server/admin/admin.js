(() => {
  'use strict';

  const TOKEN_KEY = 'gongmu.admin.session.v1';
  const PAGE_SIZE = 20;
  const SECTION_TITLES = {
    overview: '概览',
    projects: '项目审核',
    reports: '举报处理',
    moderation: '内容审核队列',
    operations: '运营配置',
    users: '用户管理',
    audit: '管理员审计',
  };
  const REVIEW_LABELS = {
    pending: '待审核',
    approved: '已通过',
    rejected: '未通过',
    unpublished: '已下架',
  };
  const PROJECT_STATUS_LABELS = {
    crowdfunding: '众筹中',
    production: '制作中',
    released: '已完结',
  };
  const REPORT_LABELS = { pending: '待处理', resolved: '已处理', dismissed: '已忽略' };
  const MODERATION_LABELS = { pending: '待复核', approved: '已记录通过', rejected: '已记录拒绝' };
  const ROLE_LABELS = { user: '普通用户', admin: '管理员' };
  const USER_STATUS_LABELS = { active: '启用', disabled: '已停用', deleted: '已注销' };
  const CONTENT_TYPE_LABELS = {
    comment: '项目留言',
    reply: '留言回复',
    project_update: '项目动态',
    shipping_notice: '发货提醒',
  };

  const state = {
    token: null,
    user: null,
    section: 'overview',
    loadSeq: 0,
    adminConfigured: null,
    projectFilter: 'pending',
    projectPage: 1,
    reportFilter: 'pending',
    reportPage: 1,
    moderationFilter: 'pending',
    moderationPage: 1,
    auditPage: 1,
    auditLimit: 50,
    usersPage: 1,
    userQuery: '',
    userStatusFilter: '',
  };

  let dom = null;
  let activeModal = null;
  let otpTimer = null;
  let otpCountdownEnds = 0;
  let currentOtpPhone = '';

  class ApiError extends Error {
    constructor(message, code, status, details) {
      super(message);
      this.name = 'ApiError';
      this.code = code;
      this.status = status;
      this.details = details;
    }
  }

  // ------------------------------------------------------------------
  // DOM and formatting helpers (all user text goes through textContent)
  // ------------------------------------------------------------------

  function byId(id) {
    const node = document.getElementById(id);
    if (!node) throw new Error(`Missing admin console element: ${id}`);
    return node;
  }

  function appendChildren(node, children) {
    for (const child of children.flat(Infinity)) {
      if (child === null || child === undefined || child === false || child === true) continue;
      node.append(child instanceof Node ? child : document.createTextNode(String(child)));
    }
  }

  function h(tag, props = {}, ...children) {
    const node = document.createElement(tag);
    for (const [key, value] of Object.entries(props || {})) {
      if (value === undefined || value === null || value === false) continue;
      if (key === 'class') node.className = String(value);
      else if (key === 'text') node.textContent = String(value);
      else if (key === 'dataset') {
        for (const [dataKey, dataValue] of Object.entries(value)) {
          node.dataset[dataKey] = String(dataValue);
        }
      } else if (key === 'value') node.value = String(value);
      else if (
        key === 'disabled' ||
        key === 'hidden' ||
        key === 'required' ||
        key === 'checked' ||
        key === 'selected' ||
        key === 'readOnly' ||
        key === 'multiple'
      ) {
        node[key] = Boolean(value);
      } else if (
        key === 'rows' ||
        key === 'maxLength' ||
        key === 'minLength' ||
        key === 'colSpan' ||
        key === 'tabIndex' ||
        key === 'size'
      ) {
        node[key] = value;
      } else {
        node.setAttribute(key, value === true ? '' : String(value));
      }
    }
    appendChildren(node, children);
    return node;
  }

  function setChildren(node, ...children) {
    node.replaceChildren();
    appendChildren(node, children);
  }

  function clearNode(node) {
    node.replaceChildren();
  }

  function actionButton(label, className, onClick, extra = {}) {
    const button = h('button', { ...extra, type: 'button', class: className, text: label });
    if (typeof onClick === 'function') button.addEventListener('click', onClick);
    return button;
  }

  function badge(text, variant = 'neutral') {
    return h('span', { class: `badge badge--${variant}`, text: String(text) });
  }

  function meta(label, value) {
    return h(
      'div',
      { class: 'meta-item' },
      h('dt', { class: 'meta-label', text: label }),
      h('dd', { class: 'meta-value', text: value === null || value === undefined || value === '' ? '—' : String(value) }),
    );
  }

  function formatNumber(value) {
    const number = Number(value);
    return Number.isFinite(number) ? number.toLocaleString('zh-CN') : '0';
  }

  function formatMoney(value) {
    return `¥${formatNumber(value)}`;
  }

  function formatDateTime(value) {
    if (!value) return '—';
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return String(value);
    try {
      return new Intl.DateTimeFormat('zh-CN', {
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
        hour12: false,
      }).format(date);
    } catch {
      return date.toISOString().replace('T', ' ').slice(0, 16);
    }
  }

  function creatorLabel(creator) {
    if (!creator) return '未知创作者';
    return creator.nickname || '未命名创作者';
  }

  function initialOf(name) {
    return Array.from(String(name || '管'))[0] || '管';
  }

  function reviewLabel(value) {
    return REVIEW_LABELS[value] || String(value || '未知');
  }

  function projectStatusLabel(value) {
    return PROJECT_STATUS_LABELS[value] || String(value || '未知');
  }

  function reviewBadge(value) {
    return badge(reviewLabel(value), REVIEW_LABELS[value] ? value : 'neutral');
  }

  function projectStatusBadge(value) {
    return badge(projectStatusLabel(value), PROJECT_STATUS_LABELS[value] ? value : 'neutral');
  }

  function option(value, label) {
    return h('option', { value, text: label });
  }

  function toast(message, kind = 'info', ttl = 4200) {
    if (!message) return;
    const node = h('div', {
      class: `toast toast--${kind}`,
      role: kind === 'error' ? 'alert' : 'status',
      text: message,
    });
    dom.toastRegion.append(node);
    window.setTimeout(() => {
      if (node.isConnected) node.remove();
    }, ttl);
  }

  // ------------------------------------------------------------------
  // API and session
  // ------------------------------------------------------------------

  async function requestJson(url, options = {}) {
    const { method = 'GET', body, token } = options;
    const headers = { Accept: 'application/json' };
    if (token) headers.Authorization = `Bearer ${token}`;
    const init = { method, headers };
    if (body !== undefined) {
      headers['Content-Type'] = 'application/json';
      init.body = JSON.stringify(body);
    }
    let response;
    try {
      response = await fetch(url, init);
    } catch {
      throw new ApiError('无法连接服务器，请检查网络后重试。', 'NETWORK_ERROR', 0);
    }
    let rawText = '';
    try {
      rawText = await response.text();
    } catch {
      throw new ApiError('读取服务器响应失败，请重试。', 'NETWORK_ERROR', 0);
    }
    let payload = null;
    if (rawText) {
      try {
        payload = JSON.parse(rawText);
      } catch {
        payload = null;
      }
    }
    if (!response.ok || !payload || payload.ok !== true) {
      const error = payload && payload.error ? payload.error : null;
      throw new ApiError(
        error && typeof error.message === 'string'
          ? error.message
          : `请求失败（HTTP ${response.status}）`,
        error && typeof error.code === 'string' ? error.code : 'HTTP_ERROR',
        response.status,
        error ? error.details : undefined,
      );
    }
    return payload.data;
  }

  function storedToken() {
    try {
      return sessionStorage.getItem(TOKEN_KEY);
    } catch {
      return null;
    }
  }

  function saveToken(token) {
    try {
      sessionStorage.setItem(TOKEN_KEY, token);
    } catch {
      // Private-mode storage failures should not prevent an in-memory session.
    }
  }

  function clearSession() {
    state.token = null;
    state.user = null;
    try {
      sessionStorage.removeItem(TOKEN_KEY);
    } catch {
      // Ignore storage availability errors.
    }
  }

  async function adminRequest(url, options = {}) {
    try {
      return await requestJson(url, { ...options, token: state.token });
    } catch (error) {
      if (error instanceof ApiError && error.status === 401 && state.token) {
        expireSession('登录已过期，请重新登录。');
      }
      throw error;
    }
  }

  function setLoginMessage(text, kind = 'error') {
    dom.loginMessage.className = `notice notice--${kind}`;
    dom.loginMessage.textContent = text;
    dom.loginMessage.hidden = !text;
  }

  function hideLoginMessage() {
    dom.loginMessage.hidden = true;
    dom.loginMessage.textContent = '';
  }

  function stopOtpTimer() {
    if (otpTimer !== null) {
      window.clearInterval(otpTimer);
      otpTimer = null;
    }
  }

  function updateResendButton() {
    const remaining = Math.max(0, Math.ceil((otpCountdownEnds - Date.now()) / 1000));
    if (remaining > 0) {
      dom.otpResend.disabled = true;
      dom.otpResend.textContent = `重新发送验证码（${remaining}s）`;
      return true;
    }
    dom.otpResend.disabled = false;
    dom.otpResend.textContent = '重新发送验证码';
    return false;
  }

  function startOtpCountdown(seconds) {
    stopOtpTimer();
    otpCountdownEnds = Date.now() + Math.max(0, Number(seconds) || 0) * 1000;
    if (updateResendButton()) {
      otpTimer = window.setInterval(() => {
        if (!updateResendButton()) stopOtpTimer();
      }, 500);
    }
  }

  function resetOtpStep({ clearPhone = false } = {}) {
    stopOtpTimer();
    otpCountdownEnds = 0;
    currentOtpPhone = '';
    dom.otpForm.hidden = true;
    dom.phoneForm.hidden = false;
    dom.devCodeHint.hidden = true;
    dom.devCodeText.textContent = '';
    dom.otpInput.value = '';
    dom.phoneSubmit.disabled = false;
    dom.phoneSubmit.textContent = '发送验证码';
    dom.otpSubmit.disabled = false;
    dom.otpSubmit.textContent = '验证并进入';
    dom.otpResend.disabled = false;
    dom.otpResend.textContent = '重新发送验证码';
    if (clearPhone) dom.phoneForm.reset();
    hideLoginMessage();
  }

  function resetConsoleFilters() {
    state.projectFilter = 'pending';
    state.projectPage = 1;
    state.reportFilter = 'pending';
    state.reportPage = 1;
    state.moderationFilter = 'pending';
    state.moderationPage = 1;
    state.auditPage = 1;
    state.auditLimit = 50;
    state.usersPage = 1;
    state.userQuery = '';
    state.userStatusFilter = '';
  }

  function showLogin(message, kind = 'info') {
    state.loadSeq += 1;
    clearSession();
    closeModal(false);
    closeSidebar();
    dom.consoleView.hidden = true;
    dom.loginView.hidden = false;
    dom.sectionLoading.hidden = true;
    dom.sectionError.hidden = true;
    dom.sectionContent.hidden = true;
    clearNode(dom.sectionContent);
    clearNode(dom.modalRoot);
    document.body.classList.remove('modal-open');
    resetOtpStep({ clearPhone: true });
    hideLoginMessage();
    if (message) setLoginMessage(message, kind);
    document.title = '共幕 · 本地管理后台';
  }

  function expireSession(message = '登录已过期，请重新登录。') {
    if (!state.token && dom.consoleView.hidden) return;
    showLogin(message, 'info');
  }

  function enterConsole() {
    stopOtpTimer();
    hideLoginMessage();
    dom.loginView.hidden = true;
    dom.consoleView.hidden = false;
    const nickname = state.user && state.user.nickname ? state.user.nickname : '管理员';
    dom.operatorName.textContent = nickname;
    dom.operatorAvatar.textContent = initialOf(nickname);
    resetConsoleFilters();
    selectSection('overview');
  }

  function renderAdminConfigNotice() {
    if (state.adminConfigured === true) {
      dom.adminConfigNotice.hidden = true;
      return;
    }
    dom.adminConfigNotice.hidden = false;
    dom.adminConfigNotice.className = 'notice notice--warning';
    dom.adminConfigNotice.textContent =
      state.adminConfigured === false
        ? '服务器尚未设置 ADMIN_PHONE：新的管理员引导不可用。请先在 server/.env 配置 ADMIN_PHONE，再用该手机号完成 OTP 验证。若已存在其他管理员账号，仍可用其绑定手机号登录。'
        : '无法确认服务器是否已设置 ADMIN_PHONE。若无法登录，请检查服务器配置与网络。';
  }

  async function loadAdminStatus() {
    try {
      const data = await requestJson('/api/v1/auth/admin-status');
      state.adminConfigured = Boolean(data && data.adminConfigured);
    } catch {
      state.adminConfigured = null;
    }
    renderAdminConfigNotice();
  }

  async function requestOtp(phone, { resend = false } = {}) {
    const button = resend ? dom.otpResend : dom.phoneSubmit;
    const previousText = button.textContent;
    hideLoginMessage();
    button.disabled = true;
    button.textContent = '发送中…';
    try {
      const data = await requestJson('/api/v1/auth/otp/request', {
        method: 'POST',
        body: { phone },
      });
      currentOtpPhone = phone;
      dom.otpPhoneDisplay.textContent = phone;
      dom.phoneForm.hidden = true;
      dom.otpForm.hidden = false;
      dom.devCodeHint.hidden = true;
      dom.devCodeText.textContent = '';
      if (data && data.devCode) {
        dom.devCodeText.textContent = `开发环境 mock 验证码：${String(data.devCode)}（仅非生产 mock 模式由服务器返回）`;
        dom.devCodeHint.hidden = false;
      }
      if (!resend) dom.otpInput.value = '';
      setLoginMessage('验证码已发送，请输入收到的 6 位验证码。', 'info');
      startOtpCountdown(Number(data && data.resendAfterSeconds) || 0);
      dom.otpInput.focus();
    } catch (error) {
      const waitSeconds =
        error instanceof ApiError && error.details
          ? Number(error.details.retryAfterSeconds) || 0
          : 0;
      if (waitSeconds > 0) {
        if (!resend) {
          // A recent code may still be usable after a page reload; reveal the
          // OTP step and show the server-provided retry window.
          currentOtpPhone = phone;
          dom.otpPhoneDisplay.textContent = phone;
          dom.phoneForm.hidden = true;
          dom.otpForm.hidden = false;
          dom.otpInput.focus();
        }
        startOtpCountdown(waitSeconds);
      }
      setLoginMessage(error.message || '发送验证码失败，请稍后重试。', 'error');
    } finally {
      if (!resend) {
        dom.phoneSubmit.disabled = false;
        dom.phoneSubmit.textContent = previousText;
      } else if (otpTimer === null) {
        dom.otpResend.disabled = false;
        dom.otpResend.textContent = previousText === '发送中…' ? '重新发送验证码' : previousText;
      }
    }
  }

  async function handlePhoneSubmit(event) {
    event.preventDefault();
    if (dom.phoneSubmit.disabled) return;
    const phone = dom.phoneInput.value.trim();
    if (!/^1[3-9]\d{9}$/.test(phone)) {
      setLoginMessage('请输入正确的 11 位中国大陆手机号。', 'error');
      dom.phoneInput.focus();
      return;
    }
    await requestOtp(phone);
  }

  async function handleOtpSubmit(event) {
    event.preventDefault();
    if (dom.otpSubmit.disabled) return;
    const code = dom.otpInput.value.trim();
    if (!currentOtpPhone) {
      resetOtpStep();
      setLoginMessage('验证码状态已失效，请重新发送验证码。', 'error');
      return;
    }
    if (!/^\d{6}$/.test(code)) {
      setLoginMessage('请输入 6 位数字验证码。', 'error');
      dom.otpInput.focus();
      return;
    }
    hideLoginMessage();
    dom.otpSubmit.disabled = true;
    dom.otpSubmit.textContent = '验证中…';
    try {
      const data = await requestJson('/api/v1/auth/otp/verify', {
        method: 'POST',
        body: { phone: currentOtpPhone, code },
      });
      if (!data || !data.token || !data.user) {
        throw new ApiError('服务器响应缺少登录信息，请重试。', 'INVALID_RESPONSE', 0);
      }
      if (data.user.role !== 'admin') {
        try {
          await requestJson('/api/v1/auth/logout', { method: 'POST', token: data.token });
        } catch {
          // The non-admin token is never retained even if revocation fails.
        }
        resetOtpStep({ clearPhone: true });
        setLoginMessage(
          '无管理员权限：该手机号账号不是管理员，无法进入控制台。请确认服务器 ADMIN_PHONE 已设置为你的手机号，并使用该号码完成 OTP 验证。',
          'error',
        );
        return;
      }
      state.token = data.token;
      state.user = data.user;
      saveToken(data.token);
      resetOtpStep({ clearPhone: true });
      enterConsole();
    } catch (error) {
      setLoginMessage(error.message || '验证码验证失败，请重试。', 'error');
    } finally {
      if (!dom.otpForm.hidden) {
        dom.otpSubmit.disabled = false;
        dom.otpSubmit.textContent = '验证并进入';
      }
    }
  }

  async function handleOtpBack() {
    resetOtpStep();
    dom.phoneInput.focus();
  }

  async function handleOtpResend() {
    if (dom.otpResend.disabled || !currentOtpPhone) return;
    await requestOtp(currentOtpPhone, { resend: true });
  }

  async function restoreSession() {
    const saved = storedToken();
    if (!saved) return;
    try {
      const data = await requestJson('/api/v1/me', { token: saved });
      if (storedToken() !== saved || state.token) return;
      if (data && data.user && data.user.role === 'admin') {
        state.token = saved;
        state.user = data.user;
        enterConsole();
        return;
      }
      try {
        await requestJson('/api/v1/auth/logout', { method: 'POST', token: saved });
      } catch {
        // Never retain a non-admin session in this console.
      }
      clearSession();
      setLoginMessage('无管理员权限：当前登录账号不是管理员。', 'error');
    } catch (error) {
      if (storedToken() !== saved || state.token) return;
      clearSession();
      if (error instanceof ApiError && error.status === 401) {
        setLoginMessage('登录已过期，请重新登录。', 'info');
      } else {
        setLoginMessage(`无法恢复登录状态：${error.message || '未知错误'}`, 'error');
      }
    }
  }

  async function handleLogout() {
    if (dom.logoutButton.disabled) return;
    const token = state.token;
    dom.logoutButton.disabled = true;
    let failure = null;
    try {
      if (token) await requestJson('/api/v1/auth/logout', { method: 'POST', token });
    } catch (error) {
      failure = error;
    } finally {
      dom.logoutButton.disabled = false;
      showLogin(
        failure
          ? `已清除本地登录信息，但服务器注销请求未成功：${failure.message || '网络错误'}`
          : '已退出登录。',
        failure ? 'error' : 'info',
      );
    }
  }

  // ------------------------------------------------------------------
  // Shell, nav, modal and shared section helpers
  // ------------------------------------------------------------------

  function openSidebar() {
    dom.consoleView.classList.add('sidebar-open');
    dom.sidebarBackdrop.hidden = false;
    dom.menuToggle.setAttribute('aria-expanded', 'true');
  }

  function closeSidebar() {
    dom.consoleView.classList.remove('sidebar-open');
    dom.sidebarBackdrop.hidden = true;
    dom.menuToggle.setAttribute('aria-expanded', 'false');
  }

  function selectSection(name) {
    if (!state.token || !state.user) return;
    const next = Object.prototype.hasOwnProperty.call(SECTION_TITLES, name) ? name : 'overview';
    state.section = next;
    closeSidebar();
    closeModal(false);
    dom.sectionTitle.textContent = SECTION_TITLES[next];
    document.title = `共幕 · ${SECTION_TITLES[next]} · 管理后台`;
    for (const button of Array.from(document.querySelectorAll('.nav-item'))) {
      const active = button.dataset.section === next;
      button.classList.toggle('is-active', active);
      if (active) button.setAttribute('aria-current', 'page');
      else button.removeAttribute('aria-current');
    }
    void loadSectionData();
  }

  function showLoading() {
    dom.sectionLoading.hidden = false;
    dom.sectionError.hidden = true;
    dom.sectionContent.hidden = true;
    clearNode(dom.sectionContent);
  }

  function renderSection(...nodes) {
    setChildren(dom.sectionContent, ...nodes);
    dom.sectionLoading.hidden = true;
    dom.sectionError.hidden = true;
    dom.sectionContent.hidden = false;
  }

  function showSectionError(error) {
    dom.sectionLoading.hidden = true;
    dom.sectionContent.hidden = true;
    clearNode(dom.sectionContent);
    dom.sectionErrorMessage.textContent = `加载失败：${error && error.message ? error.message : '未知错误'}`;
    dom.sectionError.hidden = false;
  }

  async function loadSectionData() {
    if (!state.token || !state.user) return;
    const seq = ++state.loadSeq;
    showLoading();
    try {
      if (state.section === 'overview') await loadOverview(seq);
      else if (state.section === 'projects') await loadProjects(seq);
      else if (state.section === 'reports') await loadReports(seq);
      else if (state.section === 'moderation') await loadModeration(seq);
      else if (state.section === 'operations') await loadOperations(seq);
      else if (state.section === 'users') await loadUsers(seq);
      else if (state.section === 'audit') await loadAudit(seq);
      else await loadOverview(seq);
    } catch (error) {
      if (seq !== state.loadSeq) return;
      if (error instanceof ApiError && error.status === 401) return;
      showSectionError(error);
    }
  }

  async function performAction(button, task, options = {}) {
    const { success = '', reload = true } = options;
    if (button) button.disabled = true;
    try {
      await task();
      if (success) toast(success, 'success');
      if (reload) await loadSectionData();
      return true;
    } catch (error) {
      if (!(error instanceof ApiError && error.status === 401)) {
        toast(error.message || '操作失败，请稍后重试。', 'error');
      }
      return false;
    } finally {
      if (button && button.isConnected) button.disabled = false;
    }
  }

  function sectionIntro(title, description) {
    return h(
      'header',
      { class: 'section-intro' },
      h(
        'div',
        {},
        h('p', { class: 'eyebrow', text: 'GONGMU ADMIN' }),
        h('h2', { class: 'section-heading', text: title }),
        h('p', { class: 'section-sub', text: description }),
      ),
    );
  }

  function emptyState(iconText, title, text) {
    return h(
      'div',
      { class: 'empty-state' },
      h('span', { class: 'empty-icon', 'aria-hidden': 'true', text: iconText }),
      h('h3', { class: 'empty-title', text: title }),
      h('p', { class: 'empty-text', text }),
    );
  }

  function filterTabs(options, current, onSelect, ariaLabel) {
    return h(
      'div',
      { class: 'filter-tabs', role: 'group', 'aria-label': ariaLabel },
      options.map(([value, label]) =>
        actionButton(
          label,
          `filter-tab${value === current ? ' is-active' : ''}`,
          () => onSelect(value),
          { 'aria-pressed': value === current ? 'true' : 'false' },
        ),
      ),
    );
  }

  function paginationControls(pagination, onPage) {
    const page = pagination ? Number(pagination.page) || 1 : 1;
    const totalPages = pagination ? Number(pagination.totalPages) || 0 : 0;
    const total = pagination ? Number(pagination.total) || 0 : 0;
    if (total === 0) {
      return h('div', { class: 'pager' }, h('span', { class: 'pager-info', text: '共 0 条' }));
    }
    const previous = actionButton('上一页', 'btn btn--ghost btn--sm', () => onPage(page - 1), {
      disabled: page <= 1,
    });
    const next = actionButton('下一页', 'btn btn--ghost btn--sm', () => onPage(page + 1), {
      disabled: page >= totalPages,
    });
    return h(
      'nav',
      { class: 'pager', 'aria-label': '分页' },
      h('span', {
        class: 'pager-info',
        text: `第 ${page} / ${totalPages} 页 · 共 ${formatNumber(total)} 条`,
      }),
      h('div', { class: 'pager-buttons' }, previous, next),
    );
  }

  function closeModal(restoreFocus = true) {
    if (!activeModal) return;
    const modal = activeModal;
    activeModal = null;
    clearNode(dom.modalRoot);
    document.body.classList.remove('modal-open');
    if (
      restoreFocus &&
      modal.previouslyFocused &&
      modal.previouslyFocused.isConnected &&
      typeof modal.previouslyFocused.focus === 'function'
    ) {
      modal.previouslyFocused.focus();
    }
  }

  function openModal(title, initialBody) {
    if (activeModal) closeModal(false);
    const previouslyFocused = document.activeElement;
    const titleEl = h('h2', { class: 'modal-title', id: 'active-modal-title', text: title });
    const closeButton = actionButton('关闭', 'modal-close', () => closeModal(), {
      'aria-label': '关闭弹窗',
    });
    const bodyEl = h('div', { class: 'modal-body' });
    appendChildren(bodyEl, [initialBody]);
    const footerEl = h('div', { class: 'modal-footer' });
    const dialog = h(
      'section',
      {
        class: 'modal',
        role: 'dialog',
        'aria-modal': 'true',
        'aria-labelledby': 'active-modal-title',
      },
      h('header', { class: 'modal-head' }, titleEl, closeButton),
      bodyEl,
      footerEl,
    );
    const backdrop = h('div', { class: 'modal-backdrop' }, dialog);
    backdrop.addEventListener('mousedown', (event) => {
      if (event.target === backdrop) closeModal();
    });
    dom.modalRoot.replaceChildren(backdrop);
    document.body.classList.add('modal-open');
    activeModal = {
      previouslyFocused,
      titleEl,
      bodyEl,
      footerEl,
      dialog,
      backdrop,
      errorEl: null,
    };
    closeButton.focus();
    return activeModal;
  }

  // ------------------------------------------------------------------
  // Overview
  // ------------------------------------------------------------------

  function statCard(label, value, sub, tone = '') {
    return h(
      'article',
      { class: `stat-card${tone ? ` stat-card--${tone}` : ''}` },
      h('p', { class: 'stat-label', text: label }),
      h('p', { class: 'stat-value', text: value }),
      h('p', { class: 'stat-sub', text: sub }),
    );
  }

  function kvList(entries) {
    return h(
      'dl',
      { class: 'kv-list' },
      entries.map(([label, value]) =>
        h(
          'div',
          { class: 'kv-row' },
          h('dt', { class: 'kv-key', text: label }),
          h('dd', { class: 'kv-value', text: value }),
        ),
      ),
    );
  }

  function quickCard(label, count, hint, section, go) {
    const button = actionButton(
      '前往处理',
      'btn btn--primary btn--sm',
      () => {
        go();
        selectSection(section);
      },
      { disabled: Number(count) === 0 },
    );
    return h(
      'div',
      { class: 'quick-card' },
      h('span', { class: 'quick-count', text: formatNumber(count) }),
      h('div', { class: 'quick-copy' }, h('strong', { text: label }), h('span', { class: 'muted', text: hint })),
      button,
    );
  }

  async function loadOverview(seq) {
    const data = await adminRequest('/api/v1/admin/overview');
    if (seq !== state.loadSeq) return;
    const users = data.users || {};
    const projects = data.projects || {};
    const orders = data.orders || {};
    const engagement = data.engagement || {};
    renderSection(
      sectionIntro('运营总览', '用户、项目、资金与内容治理的即时数据。所有操作都会留下管理员审计记录。'),
      h(
        'div',
        { class: 'stats-grid' },
        statCard('用户总数', formatNumber(users.total), `启用 ${formatNumber(users.active)} · 管理员 ${formatNumber(users.admins)} · 近 7 天新增 ${formatNumber(users.newLast7Days)}`),
        statCard('项目总数', formatNumber(projects.total), `众筹中 ${formatNumber(projects.crowdfunding)} · 制作中 ${formatNumber(projects.production)} · 已完结 ${formatNumber(projects.released)}`),
        statCard('待审核项目', formatNumber(projects.pending), '需要管理员给出通过或拒绝结论', projects.pending > 0 ? 'warn' : ''),
        statCard('已通过项目', formatNumber(projects.approved), `未通过 ${formatNumber(projects.rejected)} · 已下架 ${formatNumber(projects.unpublished)}`, 'good'),
        statCard('已支付订单', formatNumber(orders.paid), `累计支持金额 ${formatMoney(orders.raised)}${orders.total !== orders.paid ? ` · 全部订单 ${formatNumber(orders.total)}` : ''}`),
        statCard('待处理举报', formatNumber(engagement.pendingReports), '用户提交、尚未由管理员处理的举报', engagement.pendingReports > 0 ? 'warn' : ''),
        statCard('待复核内容', formatNumber(engagement.pendingModeration), '本地关键词审核拦截后进入人工队列', engagement.pendingModeration > 0 ? 'warn' : ''),
        statCard('互动内容', formatNumber(engagement.comments), `评论 ${formatNumber(engagement.comments)} · 收藏 ${formatNumber(engagement.favorites)} · 通知 ${formatNumber(engagement.notifications)}`),
      ),
      h(
        'section',
        { class: 'panel-card' },
        h('div', { class: 'panel-head' }, h('h3', { class: 'panel-title', text: '待办队列' }), h('p', { class: 'panel-desc', text: '只展示当前仍有待处理项的分区入口' })),
        h(
          'div',
          { class: 'quick-grid' },
          quickCard('项目审核', projects.pending, '待审核项目', 'projects', () => {
            state.projectFilter = 'pending';
            state.projectPage = 1;
          }),
          quickCard('举报处理', engagement.pendingReports, '待处理举报', 'reports', () => {
            state.reportFilter = 'pending';
            state.reportPage = 1;
          }),
          quickCard('内容审核队列', engagement.pendingModeration, '待人工复核内容', 'moderation', () => {
            state.moderationFilter = 'pending';
            state.moderationPage = 1;
          }),
        ),
      ),
      h(
        'div',
        { class: 'two-col' },
        h(
          'section',
          { class: 'panel-card' },
          h('div', { class: 'panel-head' }, h('h3', { class: 'panel-title', text: '项目审核分布' })),
          kvList([
            ['待审核', formatNumber(projects.pending)],
            ['已通过', formatNumber(projects.approved)],
            ['未通过', formatNumber(projects.rejected)],
            ['已下架', formatNumber(projects.unpublished)],
            ['众筹中', formatNumber(projects.crowdfunding)],
            ['制作中', formatNumber(projects.production)],
            ['已完结', formatNumber(projects.released)],
          ]),
        ),
        h(
          'section',
          { class: 'panel-card' },
          h('div', { class: 'panel-head' }, h('h3', { class: 'panel-title', text: '互动与社区' })),
          kvList([
            ['公开评论', formatNumber(engagement.comments)],
            ['收藏关系', formatNumber(engagement.favorites)],
            ['关注创作者', formatNumber(engagement.follows)],
            ['追更项目', formatNumber(engagement.seriesFollows)],
            ['通知记录', formatNumber(engagement.notifications)],
          ]),
        ),
      ),
      h('p', { class: 'section-foot', text: `数据生成时间：${formatDateTime(data.generatedAt)}` }),
    );
  }

  // ------------------------------------------------------------------
  // Projects
  // ------------------------------------------------------------------

  async function loadProjects(seq) {
    const params = new URLSearchParams({
      page: String(state.projectPage),
      limit: String(PAGE_SIZE),
      sort: 'latest',
    });
    if (state.projectFilter) params.set('reviewStatus', state.projectFilter);
    const data = await adminRequest(`/api/v1/admin/projects?${params.toString()}`);
    if (seq !== state.loadSeq) return;
    renderProjects(data);
  }

  function projectCard(project) {
    const openButton = actionButton(
      project.reviewStatus === 'pending' ? '查看摘要并审核' : '查看摘要',
      'btn btn--primary btn--sm',
      () => {
        void openProjectModal(project.slug);
      },
    );
    return h(
      'article',
      { class: 'item-card' },
      h(
        'div',
        { class: 'item-head' },
        h(
          'div',
          { class: 'item-main' },
          h('p', { class: 'item-eyebrow', text: `${project.id} · ${project.slug}` }),
          h('h3', { class: 'item-title', text: project.title }),
          h('p', {
            class: 'item-subtitle',
            text: `创作者：${creatorLabel(project.creator)}${project.creator && project.creator.handle ? `（${project.creator.handle}）` : ''}`,
          }),
        ),
        h('div', { class: 'badges' }, reviewBadge(project.reviewStatus), projectStatusBadge(project.status)),
      ),
      h('p', { class: 'item-desc', text: project.tagline || '（未填写项目标语）' }),
      h(
        'dl',
        { class: 'meta-grid' },
        meta('众筹目标', formatMoney(project.goal)),
        meta('已筹 / 支持者', `${formatMoney(project.raised)} · ${formatNumber(project.supporters)} 人`),
        meta('创建时间', formatDateTime(project.createdAt)),
        meta('截止时间', formatDateTime(project.endAt)),
        meta('发布时间', formatDateTime(project.publishedAt)),
        meta('最近更新', formatDateTime(project.updatedAt)),
        meta('审核备注', project.reviewNote || '—'),
        meta('内容规格', `${formatNumber(project.episodeCount)} 集 · ${project.duration || '—'}`),
      ),
      h('div', { class: 'item-actions' }, openButton),
    );
  }

  function renderProjects(data) {
    const options = [
      ['pending', '待审核'],
      ['', '全部'],
      ['approved', '已通过'],
      ['rejected', '未通过'],
      ['unpublished', '已下架'],
    ];
    const nodes = [
      sectionIntro('项目审核', '在摘要中查看目标、档位与里程碑，再给出通过、拒绝、下架或恢复结论。'),
      h(
        'div',
        { class: 'toolbar' },
        filterTabs(
          options,
          state.projectFilter,
          (value) => {
            state.projectFilter = value;
            state.projectPage = 1;
            void loadSectionData();
          },
          '按审核状态筛选项目',
        ),
        h('span', { class: 'toolbar-info', text: `共 ${formatNumber(data.pagination && data.pagination.total)} 个项目` }),
      ),
    ];
    if (!data.items || data.items.length === 0) {
      nodes.push(
        emptyState(
          '∅',
          state.projectFilter === 'pending' ? '当前没有待审核项目' : '没有符合条件的项目',
          state.projectFilter === 'pending'
            ? '新的项目提交后会出现在这里。可以切换到“全部”查看其他审核状态。'
            : '请更换筛选条件后再试。',
        ),
      );
    } else {
      nodes.push(h('div', { class: 'item-list' }, data.items.map(projectCard)));
    }
    nodes.push(
      paginationControls(data.pagination, (page) => {
        state.projectPage = page;
        void loadSectionData();
      }),
    );
    renderSection(...nodes);
  }

  function renderProjectDetail(modal, project) {
    const tiers = Array.isArray(project.tiers) ? project.tiers : [];
    const milestones = Array.isArray(project.milestones) ? project.milestones : [];
    const updates = Array.isArray(project.updates) ? project.updates : [];
    const tools = Array.isArray(project.tools) ? project.tools : [];
    const genres = Array.isArray(project.genres) ? project.genres : [];

    const tierNodes = tiers.length
      ? h(
          'div',
          { class: 'tier-list' },
          tiers.map((tier) => {
            const limitText = tier.limitCount === null || tier.limitCount === undefined
              ? '不限'
              : formatNumber(tier.limitCount);
            return h(
              'article',
              { class: 'tier-card' },
              h(
                'div',
                { class: 'tier-head' },
                h('h4', { class: 'tier-title', text: tier.title }),
                h('span', { class: 'tier-price', text: formatMoney(tier.price) }),
              ),
              h('p', {
                class: 'tier-meta',
                text: `已认领 ${formatNumber(tier.claimed)} / ${limitText}${tier.popular ? ' · 热门档位' : ''} · 预计交付 ${tier.estimatedDelivery || '—'}`,
              }),
              h('p', { class: 'tier-desc', text: tier.description || '（无档位说明）' }),
              Array.isArray(tier.perks) && tier.perks.length
                ? h('p', { class: 'tier-meta', text: `权益：${tier.perks.join('、')}` })
                : null,
            );
          }),
        )
      : h('p', { class: 'muted', text: '暂无支持档位。' });

    const milestoneNodes = milestones.length
      ? h(
          'ul',
          { class: 'plain-list' },
          milestones.map((milestone) =>
            h(
              'li',
              {},
              badge(milestone.done ? '已完成' : '未完成', milestone.done ? 'approved' : 'unpublished'),
              h('strong', { text: milestone.title || '未命名里程碑' }),
              ` · ${milestone.description || '无说明'} `,
              h('time', { text: `目标 ${formatDateTime(milestone.targetDate)}` }),
            ),
          ),
        )
      : h('p', { class: 'muted', text: '暂无里程碑。' });

    const updateNodes = updates.length
      ? h(
          'ul',
          { class: 'plain-list' },
          updates.slice().reverse().slice(0, 5).map((update) =>
            h(
              'li',
              {},
              h('strong', { text: update.title || '未命名动态' }),
              ` · ${formatDateTime(update.createdAt)}${update.pinned ? ' · 置顶' : ''}`,
            ),
          ),
        )
      : h('p', { class: 'muted', text: '暂无项目动态。' });

    setChildren(
      modal.bodyEl,
      h(
        'div',
        { class: 'detail-top' },
        h('div', { class: 'badges' }, reviewBadge(project.reviewStatus), projectStatusBadge(project.status)),
        h('p', { class: 'detail-slug', text: `${project.slug} · ${project.id}` }),
        h('p', { class: 'detail-tagline', text: project.tagline || '（未填写项目标语）' }),
        h('p', { class: 'detail-synopsis', text: project.synopsis || '（未填写项目简介）' }),
      ),
      h(
        'dl',
        { class: 'meta-grid meta-grid--modal' },
        meta('创作者', `${creatorLabel(project.creator)}${project.creator && project.creator.id ? ` · ${project.creator.id}` : ''}`),
        meta('众筹目标', formatMoney(project.goal)),
        meta('已筹金额', formatMoney(project.raised)),
        meta('支持者', `${formatNumber(project.supporters)} 人`),
        meta('审核状态', reviewLabel(project.reviewStatus)),
        meta('项目阶段', projectStatusLabel(project.status)),
        meta('创建时间', formatDateTime(project.createdAt)),
        meta('最近更新', formatDateTime(project.updatedAt)),
        meta('截止时间', formatDateTime(project.endAt)),
        meta('发布时间', formatDateTime(project.publishedAt)),
        meta('审核备注', project.reviewNote || '—'),
        meta('集数 / 时长', `${formatNumber(project.episodeCount)} 集 · ${project.duration || '—'}`),
        meta('类型', genres.length ? genres.join(' / ') : project.genre || '—'),
        meta('制作工具', tools.length ? tools.join('、') : '—'),
      ),
      h('section', { class: 'detail-section' }, h('h3', { class: 'detail-heading', text: `支持档位（${tiers.length}）` }), tierNodes),
      h(
        'section',
        { class: 'detail-section' },
        h('h3', { class: 'detail-heading', text: `里程碑（${milestones.filter((item) => item.done).length}/${milestones.length}）` }),
        milestoneNodes,
      ),
      h('section', { class: 'detail-section' }, h('h3', { class: 'detail-heading', text: `最近制作动态（${updates.length}）` }), updateNodes),
    );

    clearNode(modal.footerEl);
    const canReview = project.reviewStatus === 'pending';
    const canUnpublish = project.reviewStatus === 'approved';
    const canRestore = project.reviewStatus === 'unpublished';
    if (!canReview && !canUnpublish && !canRestore) {
      modal.footerEl.hidden = true;
      return;
    }
    modal.footerEl.hidden = false;
    let noteInput = null;
    if (canReview || canUnpublish) {
      noteInput = h('textarea', {
        class: 'input',
        id: 'project-action-note',
        rows: 2,
        maxLength: 200,
        placeholder: canReview ? '审核备注（可选，最多 200 字）' : '下架说明（可选，最多 200 字）',
      });
      noteInput.setAttribute('aria-label', canReview ? '审核备注' : '下架说明');
    }
    const errorEl = h('p', { class: 'form-error', role: 'alert', hidden: true });
    const buttons = [];

    async function submitAction(endpoint, bodyBuilder, confirmText, successMessage) {
      if (confirmText && !window.confirm(confirmText)) return;
      const note = noteInput ? noteInput.value.trim() : '';
      errorEl.hidden = true;
      errorEl.textContent = '';
      buttons.forEach((button) => {
        button.disabled = true;
      });
      if (noteInput) noteInput.disabled = true;
      try {
        await adminRequest(`/api/v1/admin/projects/${encodeURIComponent(project.id)}/${endpoint}`, {
          method: 'POST',
          body: bodyBuilder(note),
        });
        closeModal();
        toast(successMessage, 'success');
        await loadSectionData();
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) return;
        if (activeModal === modal) {
          errorEl.textContent = error.message || '操作失败，请稍后重试。';
          errorEl.hidden = false;
          if (noteInput) noteInput.disabled = false;
          buttons.forEach((button) => {
            button.disabled = false;
          });
        }
      }
    }

    const actionRow = h('div', { class: 'modal-actions' });
    if (canReview) {
      const approve = actionButton('通过审核', 'btn btn--primary btn--sm', () => {
        void submitAction('review', (note) => (note ? { approve: true, note } : { approve: true }), '', '项目已通过审核');
      });
      const reject = actionButton('拒绝', 'btn btn--danger btn--sm', () => {
        void submitAction(
          'review',
          (note) => (note ? { approve: false, note } : { approve: false }),
          `确认拒绝《${project.title}》？拒绝后须由创作者修改并重新提交。`,
          '项目已标记为未通过',
        );
      });
      buttons.push(approve, reject);
      actionRow.append(approve, reject);
    } else if (canUnpublish) {
      const unpublish = actionButton('下架项目', 'btn btn--danger btn--sm', () => {
        void submitAction(
          'unpublish',
          (note) => (note ? { note } : {}),
          `确认下架《${project.title}》？项目将从公开列表与详情中隐藏，精选指针会被清除。`,
          '项目已下架',
        );
      });
      buttons.push(unpublish);
      actionRow.append(unpublish);
    } else if (canRestore) {
      const restore = actionButton('恢复展示', 'btn btn--primary btn--sm', () => {
        void submitAction('restore', () => ({}), '', '项目已恢复公开展示');
      });
      buttons.push(restore);
      actionRow.append(restore);
    }
    appendChildren(modal.footerEl, [
      noteInput
        ? h(
            'div',
            { class: 'field modal-note' },
            h('label', {
              for: 'project-action-note',
              text: canReview ? '审核备注（可选，最多 200 字）' : '下架说明（可选，最多 200 字）',
            }),
            noteInput,
          )
        : null,
      errorEl,
      actionRow,
    ]);
  }

  async function openProjectModal(slug) {
    const modal = openModal('项目详情', h('p', { class: 'muted', text: '正在加载项目摘要…' }));
    modal.footerEl.hidden = true;
    let project;
    try {
      const data = await adminRequest(`/api/v1/projects/${encodeURIComponent(slug)}`);
      project = data && data.project;
      if (!project) {
        throw new ApiError('服务器响应缺少项目摘要。', 'INVALID_RESPONSE', 0);
      }
    } catch (error) {
      if (activeModal !== modal) return;
      setChildren(modal.bodyEl, h('p', { class: 'form-error', role: 'alert', text: error.message || '加载项目摘要失败。' }));
      return;
    }
    if (activeModal !== modal) return;
    modal.titleEl.textContent = project.title || '项目详情';
    renderProjectDetail(modal, project);
  }

  // ------------------------------------------------------------------
  // Reports
  // ------------------------------------------------------------------

  async function loadReports(seq) {
    const params = new URLSearchParams({ page: String(state.reportPage), limit: String(PAGE_SIZE) });
    if (state.reportFilter) params.set('status', state.reportFilter);
    const data = await adminRequest(`/api/v1/admin/reports?${params.toString()}`);
    if (seq !== state.loadSeq) return;
    renderReports(data);
  }

  function reportCard(report) {
    const status = report.status || 'pending';
    const projectTitle = report.project && report.project.title ? report.project.title : '（项目已不存在）';
    const reporterName = report.reporter && report.reporter.nickname ? report.reporter.nickname : '（举报人已注销或未记录）';
    const metaEntries = [
      meta('举报项目', projectTitle),
      meta('举报人', reporterName),
      meta('提交时间', formatDateTime(report.createdAt)),
    ];
    if (report.handler) metaEntries.push(meta('处理人', report.handler.nickname || report.handler.id));
    if (report.handledAt) metaEntries.push(meta('处理时间', formatDateTime(report.handledAt)));
    const actions = h('div', { class: 'item-actions' });
    if (status === 'pending') {
      const resolveButton = actionButton('标记已处理', 'btn btn--primary btn--sm', () => {
        void performAction(
          resolveButton,
          async () => {
            await adminRequest(`/api/v1/admin/reports/${encodeURIComponent(report.id)}/resolve`, {
              method: 'POST',
              body: { dismissed: false },
            });
          },
          { success: '举报已标记为已处理' },
        );
      });
      const dismissButton = actionButton('忽略举报', 'btn btn--ghost btn--sm', () => {
        void performAction(
          dismissButton,
          async () => {
            await adminRequest(`/api/v1/admin/reports/${encodeURIComponent(report.id)}/resolve`, {
              method: 'POST',
              body: { dismissed: true },
            });
          },
          { success: '举报已标记为已忽略' },
        );
      });
      actions.append(resolveButton, dismissButton);
    }
    return h(
      'article',
      { class: 'item-card' },
      h(
        'div',
        { class: 'item-head' },
        h(
          'div',
          { class: 'item-main' },
          h('p', { class: 'item-eyebrow', text: `${report.id} · ${formatDateTime(report.createdAt)}` }),
          h('h3', { class: 'item-title', text: report.reason || '未填写举报原因' }),
        ),
        badge(REPORT_LABELS[status] || String(status), status === 'pending' ? 'pending' : status === 'resolved' ? 'resolved' : 'dismissed'),
      ),
      h('p', { class: 'item-desc', text: report.detail || '（举报人未填写补充说明）' }),
      h('dl', { class: 'meta-grid' }, metaEntries),
      status === 'pending' ? actions : null,
    );
  }

  function renderReports(data) {
    const options = [
      ['pending', '待处理'],
      ['', '全部'],
      ['resolved', '已处理'],
      ['dismissed', '已忽略'],
    ];
    const nodes = [
      sectionIntro('举报处理', '查看举报原因、补充说明与举报对象。处理结论应基于事实，并会写入管理员审计记录。'),
      h(
        'div',
        { class: 'toolbar' },
        filterTabs(
          options,
          state.reportFilter,
          (value) => {
            state.reportFilter = value;
            state.reportPage = 1;
            void loadSectionData();
          },
          '按举报状态筛选',
        ),
        h('span', { class: 'toolbar-info', text: `共 ${formatNumber(data.pagination && data.pagination.total)} 条举报` }),
      ),
    ];
    if (!data.items || data.items.length === 0) {
      nodes.push(
        emptyState(
          '✓',
          state.reportFilter === 'pending' ? '当前没有待处理举报' : '没有符合条件的举报',
          state.reportFilter === 'pending' ? '所有已提交举报都已经得到处理。可以切换到“全部”查看历史。' : '请更换筛选条件后再试。',
        ),
      );
    } else {
      nodes.push(h('div', { class: 'item-list' }, data.items.map(reportCard)));
    }
    nodes.push(
      paginationControls(data.pagination, (page) => {
        state.reportPage = page;
        void loadSectionData();
      }),
    );
    renderSection(...nodes);
  }

  // ------------------------------------------------------------------
  // Moderation queue
  // ------------------------------------------------------------------

  async function loadModeration(seq) {
    const params = new URLSearchParams({
      status: state.moderationFilter || 'pending',
      page: String(state.moderationPage),
      limit: String(PAGE_SIZE),
    });
    const data = await adminRequest(`/api/v1/admin/moderation?${params.toString()}`);
    if (seq !== state.loadSeq) return;
    renderModeration(data);
  }

  function moderationCard(item) {
    const status = item.status || 'pending';
    const typeLabel = CONTENT_TYPE_LABELS[item.contentType] || item.contentType || '未知内容类型';
    const actions = h('div', { class: 'item-actions' });
    if (status === 'pending') {
      const approveButton = actionButton('记录为通过', 'btn btn--primary btn--sm', () => {
        void performAction(
          approveButton,
          async () => {
            await adminRequest(`/api/v1/admin/moderation/${encodeURIComponent(item.id)}/resolve`, {
              method: 'POST',
              body: { approve: true },
            });
          },
          { success: '审核队列已记录为通过；被拦截内容不会被自动发布' },
        );
      });
      const rejectButton = actionButton('记录为拒绝', 'btn btn--danger btn--sm', () => {
        void performAction(
          rejectButton,
          async () => {
            await adminRequest(`/api/v1/admin/moderation/${encodeURIComponent(item.id)}/resolve`, {
              method: 'POST',
              body: { approve: false },
            });
          },
          { success: '审核队列已记录为拒绝' },
        );
      });
      actions.append(approveButton, rejectButton);
    }
    return h(
      'article',
      { class: 'item-card' },
      h(
        'div',
        { class: 'item-head' },
        h(
          'div',
          { class: 'item-main' },
          h('p', { class: 'item-eyebrow', text: `${item.id} · ${formatDateTime(item.createdAt)}` }),
          h('h3', { class: 'item-title', text: typeLabel }),
        ),
        badge(MODERATION_LABELS[status] || String(status), MODERATION_STATUS_VARIANT[status] || 'neutral'),
      ),
      h('p', { class: 'item-desc', text: `“${item.content || ''}”` }),
      h(
        'dl',
        { class: 'meta-grid' },
        meta('命中词', item.matchedTerm || '—'),
        meta('内容类型', typeLabel),
        meta('提交用户', item.userId || '—'),
        meta('所属项目', item.projectId || '—'),
        meta('处理人 ID', item.resolvedBy || '—'),
        meta('处理时间', formatDateTime(item.resolvedAt)),
      ),
      actions,
    );
  }

  const MODERATION_STATUS_VARIANT = { pending: 'pending', approved: 'approved', rejected: 'rejected' };

  function renderModeration(data) {
    const options = [
      ['pending', '待复核'],
      ['approved', '已记录通过'],
      ['rejected', '已记录拒绝'],
    ];
    const nodes = [
      sectionIntro('内容审核队列', '本地关键词审核拦截的内容会保留在这里供人工查看；这不是自动发布或内容安全合规的替代品。'),
      h('p', { class: 'info-strip', text: '“记录为通过”只保存队列审核结果，不会自动发布被拦截内容。创作者仍需自行修改文案后重新提交。' }),
      h(
        'div',
        { class: 'toolbar' },
        filterTabs(
          options,
          state.moderationFilter,
          (value) => {
            state.moderationFilter = value;
            state.moderationPage = 1;
            void loadSectionData();
          },
          '按审核队列状态筛选',
        ),
        h('span', { class: 'toolbar-info', text: `共 ${formatNumber(data.pagination && data.pagination.total)} 条记录` }),
      ),
    ];
    if (!data.items || data.items.length === 0) {
      nodes.push(emptyState('✓', '此状态下没有审核队列记录', '当本地关键词审核拦截到内容时会自动进入待复核队列。'));
    } else {
      nodes.push(h('div', { class: 'item-list' }, data.items.map(moderationCard)));
    }
    nodes.push(
      paginationControls(data.pagination, (page) => {
        state.moderationPage = page;
        void loadSectionData();
      }),
    );
    renderSection(...nodes);
  }

  // ------------------------------------------------------------------
  // Operations
  // ------------------------------------------------------------------

  async function loadFeaturedCandidates() {
    const byId = new Map();
    let total = 0;
    let capped = false;
    for (let page = 1; page <= 20; page += 1) {
      const params = new URLSearchParams({
        reviewStatus: 'approved',
        status: 'crowdfunding',
        sort: 'latest',
        page: String(page),
        limit: '50',
      });
      const data = await adminRequest(`/api/v1/admin/projects?${params.toString()}`);
      total = Number(data.pagination && data.pagination.total) || 0;
      for (const item of data.items || []) byId.set(item.id, item);
      if (!data.pagination || !data.pagination.hasMore) {
        capped = false;
        break;
      }
      if (page === 20) capped = true;
    }
    return { items: Array.from(byId.values()), total, capped };
  }

  async function loadOperations(seq) {
    const [ops, candidates] = await Promise.all([
      requestJson('/api/v1/ops/public'),
      loadFeaturedCandidates(),
    ]);
    if (seq !== state.loadSeq) return;
    renderOperations(ops || {}, candidates);
  }

  function renderOperations(ops, candidates) {
    const announcement = typeof ops.announcement === 'string' ? ops.announcement : '';
    const announcementInput = h('textarea', {
      class: 'input',
      id: 'announcement-input',
      rows: 3,
      maxLength: 80,
      placeholder: '最多 80 个字符；留空可清除公告',
    });
    announcementInput.value = announcement;
    const counter = h('span', { class: 'char-count', text: `${announcementInput.value.length}/80` });
    const saveAnnouncement = h('button', { type: 'submit', class: 'btn btn--primary' }, '保存公告');
    const announcementForm = h(
      'form',
      { class: 'form-stack' },
      h(
        'div',
        { class: 'field' },
        h('div', { class: 'field-label-row' }, h('label', { for: 'announcement-input', text: '首页公告' }), counter),
        announcementInput,
        h('p', { class: 'field-hint', text: '上限 80 字符；留空保存可清除公告。保存动作会写入审计日志。' }),
      ),
      h('div', { class: 'form-actions' }, saveAnnouncement),
    );
    announcementInput.addEventListener('input', () => {
      counter.textContent = `${announcementInput.value.length}/80`;
    });
    announcementForm.addEventListener('submit', (event) => {
      event.preventDefault();
      if (saveAnnouncement.disabled) return;
      void performAction(
        saveAnnouncement,
        async () => {
          await adminRequest('/api/v1/admin/ops/announcement', {
            method: 'PUT',
            body: { announcement: announcementInput.value.trim() },
          });
        },
        { success: '公告已保存' },
      );
    });

    const byId = new Map(candidates.items.map((item) => [item.id, item]));
    if (ops.featuredProject && !byId.has(ops.featuredProject.id)) {
      byId.set(ops.featuredProject.id, ops.featuredProject);
    }
    const featuredSelect = h('select', { class: 'input', id: 'featured-project-select' });
    featuredSelect.append(option('', '不设置精选（清除）'));
    for (const item of byId.values()) {
      featuredSelect.append(
        option(item.id, `${item.title} · ${creatorLabel(item.creator)} · ${item.id}`),
      );
    }
    featuredSelect.value = ops.featuredProjectId || '';
    const saveFeatured = h('button', { type: 'button', class: 'btn btn--primary' }, '保存精选配置');
    saveFeatured.addEventListener('click', () => {
      if (saveFeatured.disabled) return;
      const projectId = featuredSelect.value || null;
      void performAction(
        saveFeatured,
        async () => {
          await adminRequest('/api/v1/admin/ops/featured', {
            method: 'PUT',
            body: { projectId },
          });
        },
        { success: projectId ? '精选项目已更新' : '已清除精选项目' },
      );
    });
    const featuredHintParts = ['仅列出已通过审核且处于众筹中的项目；保存前会由服务器再次校验。'];
    if (candidates.total > candidates.items.length) {
      featuredHintParts.push(`候选项目共 ${formatNumber(candidates.total)} 个，此处载入 ${formatNumber(candidates.items.length)} 个。`);
    }
    if (candidates.capped) {
      featuredHintParts.push('候选项目较多，仅载入前 1000 个；如目标项目未出现，请先调整项目状态。');
    }
    const currentFeatured = ops.featuredProject
      ? `当前公开精选：${ops.featuredProject.title}（${ops.featuredProject.id}）`
      : '当前公开页面没有有效的精选项目。';

    renderSection(
      sectionIntro('运营配置', '编辑公告并选择精选项目。这里保存后立即影响公开 API 的 ops/public 输出。'),
      h(
        'div',
        { class: 'ops-grid' },
        h(
          'section',
          { class: 'panel-card' },
          h(
            'div',
            { class: 'panel-head' },
            h('h3', { class: 'panel-title', text: '首页公告' }),
            h('p', { class: 'panel-desc', text: '公开接口实时读取' }),
          ),
          announcementForm,
          h('p', {
            class: 'panel-preview',
            text: announcement ? `当前公开公告：${announcement}` : '当前公开公告为空。',
          }),
        ),
        h(
          'section',
          { class: 'panel-card' },
          h(
            'div',
            { class: 'panel-head' },
            h('h3', { class: 'panel-title', text: '精选项目' }),
            h('p', { class: 'panel-desc', text: '精选位最多一个项目' }),
          ),
          h(
            'div',
            { class: 'form-stack' },
            h(
              'div',
              { class: 'field' },
              h('label', { for: 'featured-project-select', text: '精选项目' }),
              featuredSelect,
              h('p', { class: 'field-hint', text: featuredHintParts.join(' ') }),
            ),
            h('div', { class: 'form-actions' }, saveFeatured),
          ),
          h('p', { class: 'panel-preview', text: currentFeatured }),
        ),
      ),
      h('p', { class: 'section-foot', text: `运营配置最近更新时间：${formatDateTime(ops.updatedAt)}` }),
    );
  }

  // ------------------------------------------------------------------
  // Audit logs
  // ------------------------------------------------------------------

  function dataTable(headers, rows) {
    return h(
      'div',
      { class: 'table-wrap' },
      h(
        'table',
        { class: 'data-table' },
        h('thead', {}, h('tr', {}, headers.map((label) => h('th', { scope: 'col', text: label })))),
        h(
          'tbody',
          {},
          rows.map((cells) =>
            h(
              'tr',
              {},
              cells.map((cell) => h('td', {}, cell === null || cell === undefined ? '—' : cell)),
            ),
          ),
        ),
      ),
    );
  }

  async function loadAudit(seq) {
    const params = new URLSearchParams({
      page: String(state.auditPage),
      limit: String(state.auditLimit),
    });
    const data = await adminRequest(`/api/v1/admin/audit-logs?${params.toString()}`);
    if (seq !== state.loadSeq) return;
    renderAudit(data);
  }

  function renderAudit(data) {
    const limitSelect = h(
      'select',
      { class: 'input select-input', 'aria-label': '每页审计记录数量' },
      [25, 50, 100, 200].map((value) => option(String(value), `每页 ${value} 条`)),
    );
    limitSelect.value = String(state.auditLimit);
    limitSelect.addEventListener('change', () => {
      state.auditLimit = Number(limitSelect.value);
      state.auditPage = 1;
      void loadSectionData();
    });
    const rows = (data.items || []).map((item) => [
      h('span', { class: 'nowrap', text: formatDateTime(item.createdAt) }),
      h('div', {}, h('strong', { text: item.actorName || (item.actorId ? item.actorId : '系统 / 已删除用户') }), item.actorId ? h('span', { class: 'cell-sub', text: item.actorId }) : null),
      h('code', { class: 'audit-action', text: item.action || '—' }),
      h('span', { text: `${item.entityType || '—'}${item.entityId ? ` · ${item.entityId}` : ''}` }),
      h('code', { class: 'audit-detail', text: JSON.stringify(item.detail === undefined ? {} : item.detail) }),
    ]);
    const nodes = [
      sectionIntro('管理员审计', '查看管理员在项目、举报、运营配置和用户状态上的操作记录。记录只追加，不提供删除入口。'),
      h(
        'div',
        { class: 'toolbar' },
        h('span', { class: 'toolbar-info', text: `共 ${formatNumber(data.pagination && data.pagination.total)} 条审计记录` }),
        h('label', { class: 'toolbar-label' }, '显示条数', limitSelect),
      ),
    ];
    if (!rows.length) {
      nodes.push(emptyState('▤', '暂无审计记录', '管理员执行审核、下架、举报处理、运营配置或用户状态操作后会出现在这里。'));
    } else {
      nodes.push(dataTable(['时间', '操作人', '动作', '对象', '详情（JSON）'], rows));
    }
    nodes.push(
      paginationControls(data.pagination, (page) => {
        state.auditPage = page;
        void loadSectionData();
      }),
    );
    renderSection(...nodes);
  }

  // ------------------------------------------------------------------
  // Users (ordinary users only can be suspended/activated)
  // ------------------------------------------------------------------

  async function loadUsers(seq) {
    const params = new URLSearchParams({
      page: String(state.usersPage),
      limit: String(PAGE_SIZE),
    });
    if (state.userQuery) params.set('q', state.userQuery);
    if (state.userStatusFilter) params.set('status', state.userStatusFilter);
    const data = await adminRequest(`/api/v1/admin/users?${params.toString()}`);
    if (seq !== state.loadSeq) return;
    renderUsers(data);
  }

  function userIdentityCell(user) {
    return h(
      'div',
      { class: 'user-cell' },
      h('span', { class: 'operator-avatar operator-avatar--sm', 'aria-hidden': 'true', text: initialOf(user.nickname) }),
      h('div', {}, h('strong', { text: user.nickname || '未命名用户' }), h('span', { class: 'cell-sub', text: `${user.handle || '未设置共幕号'} · ${user.id}` })),
    );
  }

  function renderUsers(data) {
    const searchInput = h('input', {
      type: 'search',
      class: 'input',
      placeholder: '昵称、共幕号或手机号',
      'aria-label': '搜索用户',
      maxLength: 40,
      value: state.userQuery,
    });
    const statusSelect = h(
      'select',
      { class: 'input select-input', 'aria-label': '用户状态筛选' },
      option('', '全部状态'),
      option('active', '仅启用'),
      option('disabled', '仅停用'),
      option('deleted', '仅已注销'),
    );
    statusSelect.value = state.userStatusFilter;
    const searchButton = h('button', { type: 'submit', class: 'btn btn--primary btn--sm' }, '搜索');
    const clearButton = actionButton('清除筛选', 'btn btn--ghost btn--sm', () => {
      state.userQuery = '';
      state.userStatusFilter = '';
      state.usersPage = 1;
      void loadSectionData();
    });
    const searchForm = h(
      'form',
      { class: 'search-form', role: 'search' },
      searchInput,
      statusSelect,
      searchButton,
      clearButton,
    );
    searchForm.addEventListener('submit', (event) => {
      event.preventDefault();
      state.userQuery = searchInput.value.trim();
      state.usersPage = 1;
      void loadSectionData();
    });
    statusSelect.addEventListener('change', () => {
      state.userStatusFilter = statusSelect.value;
      state.usersPage = 1;
      void loadSectionData();
    });

    const rows = (data.items || []).map((user) => {
      let action;
      if (user.role !== 'user') {
        action = h('span', { class: 'cell-sub', text: '受保护（管理员）' });
      } else if (user.status === 'deleted') {
        action = h('span', { class: 'cell-sub', text: '已注销账号（不可恢复）' });
      } else {
        const nextStatus = user.status === 'active' ? 'disabled' : 'active';
        const label = nextStatus === 'disabled' ? '停用用户' : '启用用户';
        const button = actionButton(
          label,
          nextStatus === 'disabled' ? 'btn btn--danger btn--sm' : 'btn btn--primary btn--sm',
          () => {
            if (
              nextStatus === 'disabled' &&
              !window.confirm(`确认停用「${user.nickname}」？该用户的现有会话会立即失效。`)
            ) {
              return;
            }
            void performAction(
              button,
              async () => {
                await adminRequest(`/api/v1/admin/users/${encodeURIComponent(user.id)}/status`, {
                  method: 'POST',
                  body: { status: nextStatus },
                });
              },
              { success: nextStatus === 'disabled' ? '用户已停用，会话已撤销' : '用户已重新启用' },
            );
          },
          { 'aria-label': `${label}：${user.nickname || user.id}` },
        );
        action = button;
      }
      return [
        userIdentityCell(user),
        h(
          'div',
          {},
          h('span', { text: user.phone || '未绑定手机号' }),
          h('span', { class: 'cell-sub', text: `活跃会话 ${formatNumber(user.activeSessionCount || 0)}` }),
        ),
        badge(ROLE_LABELS[user.role] || user.role || '—', user.role === 'admin' ? 'admin' : 'neutral'),
        badge(USER_STATUS_LABELS[user.status] || user.status || '—', user.status === 'active' ? 'active' : 'disabled'),
        h('span', { class: 'nowrap', text: formatDateTime(user.createdAt) }),
        action,
      ];
    });

    const nodes = [
      sectionIntro('用户管理', '查看用户角色与启用状态；对普通用户可执行安全的停用或重新启用操作。'),
      h('p', { class: 'info-strip', text: '安全限制：只能停用或启用普通用户；管理员账号（包括当前账号）受保护。停用后会立即撤销该用户的所有会话。本控制台不提供账号删除。' }),
      searchForm,
      h('div', { class: 'toolbar' }, h('span', { class: 'toolbar-info', text: `找到 ${formatNumber(data.pagination && data.pagination.total)} 个用户` })),
    ];
    if (!rows.length) {
      nodes.push(emptyState('∅', '没有符合条件的用户', '请调整搜索词或状态筛选后再试。'));
    } else {
      nodes.push(dataTable(['用户', '手机号 / 会话', '角色', '状态', '注册时间', '操作'], rows));
    }
    nodes.push(
      paginationControls(data.pagination, (page) => {
        state.usersPage = page;
        void loadSectionData();
      }),
    );
    renderSection(...nodes);
  }

  // ------------------------------------------------------------------
  // Init
  // ------------------------------------------------------------------

  function init() {
    dom = {
      loginView: byId('login-view'),
      adminConfigNotice: byId('admin-config-notice'),
      phoneForm: byId('phone-form'),
      phoneInput: byId('phone-input'),
      phoneSubmit: byId('phone-submit'),
      otpForm: byId('otp-form'),
      otpPhoneDisplay: byId('otp-phone-display'),
      otpInput: byId('otp-input'),
      otpSubmit: byId('otp-submit'),
      otpBack: byId('otp-back'),
      otpResend: byId('otp-resend'),
      devCodeHint: byId('dev-code-hint'),
      devCodeText: byId('dev-code-text'),
      loginMessage: byId('login-message'),
      consoleView: byId('console-view'),
      sidebarBackdrop: byId('sidebar-backdrop'),
      menuToggle: byId('menu-toggle'),
      sectionTitle: byId('section-title'),
      refreshButton: byId('refresh-button'),
      sectionLoading: byId('section-loading'),
      sectionError: byId('section-error'),
      sectionErrorMessage: byId('section-error-message'),
      retryButton: byId('retry-button'),
      sectionContent: byId('section-content'),
      operatorAvatar: byId('operator-avatar'),
      operatorName: byId('operator-name'),
      logoutButton: byId('logout-button'),
      modalRoot: byId('modal-root'),
      toastRegion: byId('toast-region'),
    };

    dom.phoneForm.addEventListener('submit', handlePhoneSubmit);
    dom.otpForm.addEventListener('submit', handleOtpSubmit);
    dom.otpBack.addEventListener('click', () => {
      void handleOtpBack();
    });
    dom.otpResend.addEventListener('click', () => {
      void handleOtpResend();
    });
    dom.phoneInput.addEventListener('input', () => {
      dom.phoneInput.value = dom.phoneInput.value.replace(/\D+/g, '').slice(0, 11);
    });
    dom.otpInput.addEventListener('input', () => {
      dom.otpInput.value = dom.otpInput.value.replace(/\D+/g, '').slice(0, 6);
    });
    dom.menuToggle.addEventListener('click', () => {
      if (dom.consoleView.classList.contains('sidebar-open')) closeSidebar();
      else openSidebar();
    });
    dom.sidebarBackdrop.addEventListener('click', closeSidebar);
    dom.refreshButton.addEventListener('click', () => {
      void loadSectionData();
    });
    dom.retryButton.addEventListener('click', () => {
      void loadSectionData();
    });
    dom.logoutButton.addEventListener('click', () => {
      void handleLogout();
    });
    for (const button of Array.from(document.querySelectorAll('.nav-item'))) {
      button.addEventListener('click', () => selectSection(button.dataset.section || 'overview'));
    }
    window.addEventListener('keydown', (event) => {
      if (event.key !== 'Escape') return;
      if (activeModal) closeModal();
      else if (dom.consoleView.classList.contains('sidebar-open')) closeSidebar();
    });

    void loadAdminStatus();
    void restoreSession();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init, { once: true });
  } else {
    init();
  }
})();
