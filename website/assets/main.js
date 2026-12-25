/* 喵记官网交互脚本（原生 JS，无依赖） */
(() => {
  'use strict';
  const root = document.documentElement;
  const $ = (s, el = document) => el.querySelector(s);
  const $$ = (s, el = document) => Array.from(el.querySelectorAll(s));
  const mqReduce = matchMedia('(prefers-reduced-motion: reduce)');
  const mqDark = matchMedia('(prefers-color-scheme: dark)');
  const reduced = () => mqReduce.matches;
  // 动效时长与缓动从 CSS 令牌读取，不在脚本里写死
  const token = name => getComputedStyle(root).getPropertyValue(name).trim();
  const ms = name => { const v = token(name); return v.endsWith('ms') ? parseFloat(v) : parseFloat(v) * 1000 || 0; };

  /* ---------- 平台识别：安卓直接下载，电脑显示扫码，iOS 给出说明 ---------- */
  const ua = navigator.userAgent || '';
  const isAndroid = /Android/i.test(ua);
  const isIOS = /iPhone|iPad|iPod/i.test(ua) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  if (!isAndroid && !isIOS && !matchMedia('(pointer: coarse)').matches) root.classList.add('is-desktop');
  if (isIOS) $$('[data-ios-note]').forEach(n => { n.hidden = false; });
  if (isAndroid || isIOS) $$('.qq-open').forEach(n => { n.hidden = false; });

  /* ---------- 主题：跟随系统 / 浅色 / 深色 ---------- */
  const THEME_KEY = 'mj-theme';
  const btn = $('#theme-btn');
  const getPref = () => { try { return localStorage.getItem(THEME_KEY) || 'system'; } catch (e) { return 'system'; } };
  const resolved = p => (p === 'system' ? (mqDark.matches ? 'dark' : 'light') : p);
  const metaTheme = $('meta[name="theme-color"]:not([media])');
  function paint(pref) {
    root.dataset.theme = resolved(pref);
    // 手动选择主题时，按主题区分的截图跟随（默认按系统媒体查询）
    $$('picture[data-themed] source[data-dark]').forEach(s => {
      s.media = pref === 'system' ? '(prefers-color-scheme: dark)' : (resolved(pref) === 'dark' ? 'all' : 'not all');
    });
    if (metaTheme) metaTheme.content = token('--md-sys-color-surface');
    if (btn) {
      const dark = resolved(pref) === 'dark';
      btn.setAttribute('aria-pressed', dark);
      btn.title = dark ? '切换为浅色' : '切换为深色';
      $('use', btn).setAttribute('href', dark ? '#i-sun' : '#i-moon');
    }
  }
  paint(getPref());
  mqDark.addEventListener('change', () => { if (getPref() === 'system') paint('system'); });

  function switchTheme() {
    const next = root.dataset.theme === 'dark' ? 'light' : 'dark';
    try { localStorage.setItem(THEME_KEY, next); } catch (err) { /* 隐私模式下忽略 */ }
    const changes = resolved(next) !== root.dataset.theme;
    if (!changes || reduced()) { paint(next); return; }
    if (document.startViewTransition) {
      const r = btn.getBoundingClientRect();
      const x = r.left + r.width / 2, y = r.top + r.height / 2;
      const end = Math.hypot(Math.max(x, innerWidth - x), Math.max(y, innerHeight - y));
      const vt = document.startViewTransition(() => paint(next));
      vt.ready.then(() => {
        root.animate({ clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${end}px at ${x}px ${y}px)`] },
          { duration: ms('--md-sys-motion-duration-long2'), easing: token('--md-sys-motion-easing-emphasized-decelerate'), pseudoElement: '::view-transition-new(root)' });
      }).catch(() => {});
    } else {
      root.classList.add('theming');
      paint(next);
      setTimeout(() => root.classList.remove('theming'), ms('--md-sys-motion-duration-medium4'));
    }
  }
  if (btn) btn.addEventListener('click', switchTheme);

  /* ---------- 窄屏导航菜单 ---------- */
  const topbar = $('.topbar');
  const menuBtn = $('#menu-btn');
  const setMenu = open => {
    topbar.classList.toggle('menu-open', open);
    menuBtn.setAttribute('aria-expanded', open);
    menuBtn.setAttribute('aria-label', open ? '关闭导航菜单' : '打开导航菜单');
    $('use', menuBtn).setAttribute('href', open ? '#i-close' : '#i-menu');
  };
  if (menuBtn) {
    menuBtn.addEventListener('click', () => setMenu(!topbar.classList.contains('menu-open')));
    $$('.nav a').forEach(a => a.addEventListener('click', () => setMenu(false)));
    document.addEventListener('keydown', e => { if (e.key === 'Escape' && topbar.classList.contains('menu-open')) { setMenu(false); menuBtn.focus(); } });
    document.addEventListener('click', e => { if (topbar.classList.contains('menu-open') && !topbar.contains(e.target)) setMenu(false); });
  }

  /* ---------- 顶部栏：滚动描边、首屏主按钮离开视口后显示下载 ---------- */
  const onScroll = () => topbar.classList.toggle('is-scrolled', scrollY > 8);
  addEventListener('scroll', onScroll, { passive: true }); onScroll();
  const heroCta = $('#hero-dl');
  if ('IntersectionObserver' in window && heroCta) {
    new IntersectionObserver(([en]) => topbar.classList.toggle('show-cta', !en.isIntersecting && en.boundingClientRect.top < 0))
      .observe(heroCta);
    // 导航高亮当前分区
    const links = new Map($$('.nav a').map(a => [a.getAttribute('href').slice(1), a]));
    const io = new IntersectionObserver(ens => {
      ens.forEach(en => {
        const a = links.get(en.target.id); if (!a) return;
        if (en.isIntersecting) { links.forEach(l => l.removeAttribute('aria-current')); a.setAttribute('aria-current', 'true'); }
      });
    }, { rootMargin: '-45% 0px -50% 0px' });
    links.forEach((_, id) => { const s = document.getElementById(id); if (s) io.observe(s); });
    // 回到首屏时清除高亮
    new IntersectionObserver(([en]) => { if (en.isIntersecting) links.forEach(l => l.removeAttribute('aria-current')); }).observe($('#top'));
  }

  /* ---------- 功能展示：标签页 ---------- */
  const tablist = $('[role="tablist"]');
  if (tablist) {
    const tabs = $$('[role="tab"]', tablist);
    const pics = $$('.show-stage picture');
    const panel = $('#show-panel');
    const desc = $('.show-desc');
    const blob = $('.show-stage .blob');
    let cur = 0;
    const select = (i, focus) => {
      tabs.forEach((t, k) => { t.setAttribute('aria-selected', k === i); t.tabIndex = k === i ? 0 : -1; });
      // 共享轴过渡：前进时旧图左出新图右入，后退相反
      pics.forEach((p, k) => { p.classList.toggle('on', k === i); p.classList.toggle('out', i > cur ? k < i : k > i); });
      cur = i;
      const img = pics[i] && $('img', pics[i]);
      if (img && img.loading === 'lazy') img.loading = 'eager';
      if (panel) panel.setAttribute('aria-labelledby', tabs[i].id);
      if (desc) desc.textContent = $('.tab-desc', tabs[i]).textContent;
      if (blob) blob.style.rotate = (i * 51) + 'deg';
      if (focus) tabs[i].focus();
    };
    tabs.forEach((t, i) => t.addEventListener('click', () => select(i)));
    tablist.addEventListener('keydown', e => {
      const i = tabs.indexOf(document.activeElement); if (i < 0) return;
      const k = { ArrowDown: 1, ArrowRight: 1, ArrowUp: -1, ArrowLeft: -1 }[e.key];
      if (k) { e.preventDefault(); select((i + k + tabs.length) % tabs.length, true); }
      else if (e.key === 'Home') { e.preventDefault(); select(0, true); }
      else if (e.key === 'End') { e.preventDefault(); select(tabs.length - 1, true); }
    });
    // 进入视口前预取其余截图，切换时无等待
    if ('IntersectionObserver' in window) {
      const po = new IntersectionObserver(([en]) => { if (en.isIntersecting) { pics.forEach(p => { $('img', p).loading = 'eager'; }); po.disconnect(); } }, { rootMargin: '400px' });
      po.observe(tablist);
    }
  }

  /* ---------- 进场动效：进入视口时上移淡入，每块只播放一次 ---------- */
  const reveals = $$('.section-head, .show, .duo, .feats > li, .oss, .grid-cells, .log > :last-child, .faq, .dev, .fact, .mj-head, .mj-points > li, .rail-item, .tile, .footer-cta');
  const term = $('#term');
  if ('IntersectionObserver' in window && !reduced()) {
    reveals.forEach(n => n.classList.add('reveal'));
    root.classList.add('reveal-on');
    const ro = new IntersectionObserver(ens => ens.forEach(en => {
      if (en.isIntersecting) { en.target.classList.add('in'); ro.unobserve(en.target); }
    }), { rootMargin: '0px 0px -10% 0px' });
    reveals.forEach(n => ro.observe(n));
    // 快速滑动时观察回调可能被跳过：滚动停下后补齐已进入或已越过视口的块
    let sweepTimer;
    const sweep = () => reveals.forEach(n => { if (!n.classList.contains('in') && n.getBoundingClientRect().top < innerHeight) { n.classList.add('in'); ro.unobserve(n); } });
    addEventListener('scroll', () => { clearTimeout(sweepTimer); sweepTimer = setTimeout(sweep, 120); }, { passive: true });
    if (term) new IntersectionObserver(([en], o) => { if (en.isIntersecting) { term.classList.add('in'); o.disconnect(); } }, { threshold: .6 }).observe(term);
  } else if (term) term.classList.remove('typing');

  /* ---------- 对话框：扫码下载 ---------- */
  $$('[data-dialog]').forEach(b => b.addEventListener('click', () => {
    const d = document.getElementById(b.dataset.dialog);
    if (d && d.showModal) d.showModal();
  }));
  $$('dialog').forEach(d => {
    $$('[data-close]', d).forEach(c => c.addEventListener('click', () => d.close()));
    $$('[data-close-after]', d).forEach(c => c.addEventListener('click', () => setTimeout(() => d.close(), 120)));
    d.addEventListener('click', e => { if (e.target === d) d.close(); });
  });

  /* ---------- 分体按钮菜单 ---------- */
  const more = $('#oss-more'), menu = $('#oss-menu');
  if (more && menu) {
    const items = $$('[role="menuitem"]', menu);
    const setOpen = open => {
      menu.classList.toggle('open', open); more.setAttribute('aria-expanded', open);
      if (open) items[0].focus();
    };
    more.addEventListener('click', e => { e.stopPropagation(); setOpen(!menu.classList.contains('open')); });
    items.forEach(it => it.addEventListener('click', () => setOpen(false)));
    menu.addEventListener('keydown', e => {
      const i = items.indexOf(document.activeElement);
      const k = { ArrowDown: 1, ArrowUp: -1 }[e.key];
      if (k) { e.preventDefault(); items[(i + k + items.length) % items.length].focus(); }
      if (e.key === 'Escape') { setOpen(false); more.focus(); }
    });
    document.addEventListener('click', e => { if (!menu.contains(e.target)) setOpen(false); });
  }

  /* ---------- GitHub 仓库数据：有星标或分叉时才显示 ---------- */
  const stats = $('#oss-stats');
  if (stats) {
    // 结果缓存 6 小时，避免频繁请求 GitHub 接口
    const KEY = 'mj-repo', TTL = 6 * 3600e3;
    const cached = (() => { try { const c = JSON.parse(localStorage.getItem(KEY)); return c && Date.now() - c.t < TTL ? c : null; } catch (e) { return null; } })();
    (cached ? Promise.resolve(cached.d) : fetch('https://api.github.com/repos/tomato-loan/Meow-Note', { headers: { Accept: 'application/vnd.github+json' } })
      .then(r => r.ok ? r.json() : null).then(d => {
        const keep = d && { stargazers_count: d.stargazers_count, forks_count: d.forks_count, license: d.license };
        try { localStorage.setItem(KEY, JSON.stringify({ t: Date.now(), d: keep })); } catch (e) { /* 隐私模式 */ }
        return keep;
      })).then(d => {
        if (!d) return;
        const chips = [['star', d.stargazers_count, '星标'], ['fork', d.forks_count, '分叉']].filter(c => c[1] > 0);
        if (d.license && d.license.spdx_id && d.license.spdx_id !== 'NOASSERTION') chips.push(['open', d.license.spdx_id, '许可证']);
        if (!chips.length) return;
        chips.forEach(([i, v, t]) => {
          const c = el('span', 'chip'); c.innerHTML = `<svg class="i" aria-hidden="true"><use href="#i-${i}"/></svg>`;
          c.append(`${t} ${v}`); stats.append(c);
        });
        stats.hidden = false;
      }).catch(() => {});
  }

  /* ---------- 长列表展开（窄屏） ---------- */
  const bindMore = b => b.addEventListener('click', () => {
    const list = document.getElementById(b.getAttribute('aria-controls'));
    list.classList.add('is-open'); b.setAttribute('aria-expanded', 'true');
    const first = $('.is-extra', list); if (first) { first.setAttribute('tabindex', '-1'); first.focus({ preventScroll: true }); }
  });
  $$('.more-btn').forEach(bindMore);

  /* ---------- 提示条与复制 ---------- */
  const bar = $('#snackbar'); let barTimer;
  const toast = msg => { bar.textContent = msg; bar.classList.add('on'); clearTimeout(barTimer); barTimer = setTimeout(() => bar.classList.remove('on'), 2600); };
  $$('[data-copy]').forEach(b => b.addEventListener('click', async () => {
    const text = b.dataset.copy;
    try { await navigator.clipboard.writeText(text); toast(b.dataset.done || '已复制'); }
    catch (e) {
      const ta = document.createElement('textarea'); ta.value = text; ta.setAttribute('readonly', ''); ta.style.position = 'fixed'; ta.style.opacity = '0';
      document.body.appendChild(ta); ta.select();
      let ok = false; try { ok = document.execCommand('copy'); } catch (err) { ok = false; }
      ta.remove(); toast(ok ? (b.dataset.done || '已复制') : `复制失败，请手动记下：${text}`);
    }
  }));

  /* ---------- 版本信息：动态读取 /update.json（下载按钮、更新日志） ---------- */
  const LIST_VISIBLE = 5; // 窄屏更新内容默认显示条数
  const fmtDate = t => { const m = /^(\d{4})-(\d{1,2})-(\d{1,2})/.exec(t || ''); return m ? `${m[1]} 年 ${+m[2]} 月 ${+m[3]} 日` : ''; };
  const apkUrl = name => {
    if (!name) return '';
    if (/^https?:\/\//i.test(name)) return name;
    return '/apk/' + encodeURIComponent(name.replace(/^\/?apk\//, '').trim());
  };
  const el = (tag, cls, text) => { const n = document.createElement(tag); if (cls) n.className = cls; if (text != null) n.textContent = text; return n; };
  const list = items => { const ul = el('ul', 'changes'); (items || []).forEach(t => ul.appendChild(el('li', null, String(t)))); return ul; };
  const dlLinks = $$('[data-dl]');
  /* ---------- 下载方式选择：网盘优先，在线下载其次；窄屏为可下拉关闭的底部面板 ---------- */
  const dlDialog = $('#dl-dialog'), dlDirect = $('#dl-direct'), dlDirectSub = $('#dl-direct-sub'), dlVer = $('#dl-ver');
  const openChooser = e => {
    if (!dlDialog || !dlDialog.showModal || e.ctrlKey || e.metaKey || e.shiftKey || e.button > 0) return;
    e.preventDefault();
    if (typeof setMenu === 'function' && topbar && topbar.classList.contains('menu-open')) setMenu(false);
    dlDialog.showModal();
  };
  document.addEventListener('click', e => { const a = e.target.closest && e.target.closest('[data-dl]'); if (a) openChooser(e); });
  if (dlDialog) {
    // 电脑上才提供“手机扫码”
    if (root.classList.contains('is-desktop')) $$('[data-desktop-only]', dlDialog).forEach(n => { n.hidden = false; });
    // 弹窗内两页：选择方式 / 扫码
    const views = $$('.dl-view', dlDialog);
    const showView = name => views.forEach(v => { v.hidden = v.dataset.view !== name; });
    $$('[data-view-to]', dlDialog).forEach(b => b.addEventListener('click', () => {
      const to = b.dataset.viewTo;
      showView(to);
      // 进入扫码页聚焦返回键，返回后聚焦“手机扫码”
      const target = to === 'qr' ? $('.dl-view[data-view="qr"] [data-view-to]', dlDialog) : $('.dl-view[data-view="choose"] [data-view-to]', dlDialog);
      if (target) target.focus();
    }));
    dlDialog.addEventListener('close', () => { showView('choose'); dlDialog.style.translate = ''; });

    // 窄屏下拉关闭：拖动条和头部可拖，超过面板高度的 --sheet-dismiss-ratio 或快速下甩即关闭，否则弹回
    const mqSheet = matchMedia('(max-width: 599px)');
    const FLING = 0.5; // 下甩速度阈值，像素每毫秒
    let drag = null;
    const startDrag = e => {
      if (!mqSheet.matches || !dlDialog.open || drag || (e.pointerType === 'mouse' && e.button !== 0)) return;
      if (e.target.closest('button, a')) return;
      drag = { id: e.pointerId, y0: e.clientY, dy: 0, lastY: e.clientY, lastT: e.timeStamp, v: 0 };
      dlDialog.classList.add('is-dragging');
      e.currentTarget.setPointerCapture(e.pointerId);
    };
    const moveDrag = e => {
      if (!drag || e.pointerId !== drag.id) return;
      const dt = e.timeStamp - drag.lastT;
      if (dt > 0) drag.v = (e.clientY - drag.lastY) / dt;
      drag.lastY = e.clientY; drag.lastT = e.timeStamp;
      drag.dy = Math.max(0, e.clientY - drag.y0);
      dlDialog.style.translate = `0 ${drag.dy}px`;
    };
    const endDrag = e => {
      if (!drag || e.pointerId !== drag.id) return;
      const { dy, v } = drag;
      drag = null;
      dlDialog.classList.remove('is-dragging');
      const ratio = parseFloat(token('--sheet-dismiss-ratio')) || 0.3;
      dlDialog.style.translate = '';
      if (e.type !== 'pointercancel' && (dy > dlDialog.offsetHeight * ratio || (v > FLING && dy > 0))) dlDialog.close();
    };
    $$('.dl-handle, .dl-head', dlDialog).forEach(area => {
      area.addEventListener('pointerdown', startDrag);
      area.addEventListener('pointermove', moveDrag);
      area.addEventListener('pointerup', endDrag);
      area.addEventListener('pointercancel', endDrag);
    });
    mqSheet.addEventListener('change', () => { dlDialog.classList.remove('is-dragging'); dlDialog.style.translate = ''; drag = null; });
  }
  const logBox = $('#log-box');

  function renderRelease(d, size) {
    const href = apkUrl(d.apk);
    const ver = String(d.versionName || '');
    dlLinks.forEach(a => { if (href) { a.href = href; a.setAttribute('download', d.apk.replace(/^.*\//, '')); } });
    if (dlDirect && href) { dlDirect.href = href; dlDirect.setAttribute('download', d.apk.replace(/^.*\//, '')); }
    if (dlVer && ver) dlVer.textContent = ver;
    if (dlDirectSub) dlDirectSub.textContent = `官网安装包 ${ver}` + (size ? `，${size}` : '');
    if (!logBox) return;
    const wasOpen = !!$('#latest-changes.is-open');
    logBox.textContent = '';
    const head = el('header', 'release-head');
    const date = fmtDate(d.time);
    head.append(el('h3', 'release-ver num', ver));
    if (date) head.append(el('p', 'release-date', `${date}发布`));
    const changes = list(d.content);
    changes.id = 'latest-changes';
    const actions = el('div', 'release-actions');
    const items = $$('li', changes);
    if (items.length > LIST_VISIBLE + 1) {
      changes.classList.add('collapsible');
      if (wasOpen) changes.classList.add('is-open');
      items.slice(LIST_VISIBLE).forEach(li => li.classList.add('is-extra'));
    }
    const a = el('a', 'btn btn--tonal'); a.href = href || '/apk/'; if (href) a.setAttribute('download', ''); a.dataset.dl = '';
    a.innerHTML = '<svg class="i" aria-hidden="true"><use href="#i-download"/></svg>'; a.append(`下载 ${ver}` + (size ? `（${size}）` : ''));
    actions.append(a);
    const article = el('article', 'release');
    article.append(head, changes);
    if (changes.classList.contains('collapsible')) {
      const more = el('button', 'btn btn--text more-btn', `显示全部 ${items.length} 条`);
      more.type = 'button'; more.setAttribute('aria-controls', 'latest-changes'); more.setAttribute('aria-expanded', 'false');
      bindMore(more); article.append(more);
    }
    article.append(actions);
    logBox.append(article);
    const hist = Array.isArray(d.history) ? d.history : [];
    if (hist.length) {
      const wrap = el('div', 'history');
      wrap.append(el('h3', 'history-title', '历史版本'));
      hist.forEach(h => {
        const det = el('details', 'fold');
        const sum = el('summary');
        sum.append(el('span', 'q num', String(h.versionName || '')), el('span', 'meta', fmtDate(h.time)));
        const chev = el('span', 'chev'); chev.innerHTML = '<svg class="i" aria-hidden="true"><use href="#i-chev"/></svg>'; sum.append(chev);
        const body = el('div', 'fold-body'); body.append(list(h.content));
        det.append(sum, body); wrap.append(det);
      });
      logBox.append(wrap);
    }
  }
  function renderError() {
    if (!logBox) return;
    logBox.textContent = '';
    const box = el('div', 'log-error');
    box.setAttribute('role', 'status');
    box.append(el('p', null, '更新日志暂时无法读取，安装包仍可下载。'));
    const retry = el('button', 'btn btn--tonal'); retry.type = 'button';
    retry.innerHTML = '<svg class="i" aria-hidden="true"><use href="#i-retry"/></svg>'; retry.append('重新读取');
    retry.addEventListener('click', load);
    box.append(retry); logBox.append(box);
  }
  async function apkSize(href) {
    try {
      const r = await fetch(href, { method: 'HEAD', cache: 'no-store' });
      const n = +r.headers.get('content-length');
      return r.ok && n > 0 ? (n / 1048576).toFixed(1) + ' MB' : '';
    } catch (e) { return ''; }
  }
  async function load() {
    if (logBox) { logBox.innerHTML = '<div class="loader" role="progressbar" aria-label="正在读取更新日志"><i></i></div>'; logBox.setAttribute('aria-busy', 'true'); }
    const ctl = 'AbortController' in window ? new AbortController() : null;
    const timer = ctl && setTimeout(() => ctl.abort(), 8000);
    try {
      const r = await fetch('/update.json?t=' + Date.now(), { cache: 'no-store', signal: ctl && ctl.signal });
      if (!r.ok) throw new Error('HTTP ' + r.status);
      const d = await r.json();
      if (!d || !d.versionName || !d.apk) throw new Error('字段不完整');
      renderRelease(d, '');
      const size = await apkSize(apkUrl(d.apk));
      if (size) renderRelease(d, size);
    } catch (e) {
      renderError();
    } finally {
      if (timer) clearTimeout(timer);
      if (logBox) logBox.removeAttribute('aria-busy');
    }
  }
  load();
})();
