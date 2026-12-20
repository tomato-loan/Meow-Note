/* 喵记管理后台前端：哈希路由，原生 DOM，所有文字用 textContent 写入，不拼接 HTML。 */
(() => {
  "use strict";

  if (window.top !== window.self) {
    document.body.textContent = "管理后台不能在框架中打开。";
    return;
  }

  const API = "/api/admin";
  const app = document.getElementById("app");
  const reducedMotion = matchMedia("(prefers-reduced-motion: reduce)");
  let pendingReports = 0;

  // ---------- 小工具 ----------
  const ICONS = {
    menu: "M4 7h16M4 12h16M4 17h16",
    overview: "M4 13h6V4H4zM14 20h6v-9h-6zM14 4v4h6V4zM4 20h6v-3H4z",
    users: "M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7ZM2.5 20a6.5 6.5 0 0 1 13 0M16 4.3a3.5 3.5 0 0 1 0 6.4M18.5 14.5A6.5 6.5 0 0 1 21.5 20",
    share: "M10 14a4.2 4.2 0 0 0 6 0l3-3a4.2 4.2 0 0 0-6-6l-1 1M14 10a4.2 4.2 0 0 0-6 0l-3 3a4.2 4.2 0 0 0 6 6l1-1",
    report: "M6 21V4.5M6 5h11.5l-2.2 4 2.2 4H6",
    cloud: "M7 18.5h10a4 4 0 0 0 .6-8 6 6 0 0 0-11.6 1.5A3.3 3.3 0 0 0 7 18.5Z",
    log: "M7 4h10a2 2 0 0 1 2 2v14l-3-2-2 2-2-2-2 2-2-2-3 2V6a2 2 0 0 1 2-2ZM9 9h6M9 13h6",
    logout: "M14 4h4a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-4M10 8l-4 4 4 4M6 12h10",
    search: "M10.5 17a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13ZM20 20l-4.8-4.8",
    back: "M20 12H5M11 5l-7 7 7 7",
    check: "M5 12.5l4.5 4.5L19 7.5",
    open: "M14 4h6v6M20 4l-9 9M18 14v4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4",
    lock: "M6.5 11h11v9h-11zM8.5 11V8a3.5 3.5 0 0 1 7 0v3",
    empty: "M4 13l2.5-7h11L20 13v5a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2zM4 13h5l1 2h4l1-2h5",
    refresh: "M20 11a8 8 0 1 0-2.3 5.7M20 5v6h-6",
  };

  function icon(name) {
    const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("viewBox", "0 0 24 24");
    svg.setAttribute("class", "i");
    svg.setAttribute("aria-hidden", "true");
    const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", ICONS[name]);
    svg.append(path);
    return svg;
  }

  // h("div.cls#id", {attrs}, ...children)；字符串子节点按文本写入
  function h(tag, attrs, ...kids) {
    const [name, ...rest] = (/^[.#]/.test(tag) ? "div" + tag : tag).split(/(?=[.#])/);
    const el = document.createElement(name || "div");
    for (const part of rest) {
      if (part[0] === ".") el.classList.add(part.slice(1));
      else el.id = part.slice(1);
    }
    if (attrs !== null && attrs !== undefined && (typeof attrs !== "object" || attrs instanceof Node || Array.isArray(attrs))) {
      kids.unshift(attrs);
      attrs = null;
    }
    for (const [k, v] of Object.entries(attrs || {})) {
      if (v === false || v === null || v === undefined) continue;
      if (k.startsWith("on")) el.addEventListener(k.slice(2), v);
      else if (k === "text") el.textContent = v;
      else el.setAttribute(k, v === true ? "" : String(v));
    }
    for (const kid of kids.flat()) {
      if (kid === null || kid === undefined || kid === false) continue;
      el.append(kid instanceof Node ? kid : document.createTextNode(String(kid)));
    }
    return el;
  }

  const pad = (n) => String(n).padStart(2, "0");
  function fmtTime(sec) {
    if (!sec) return "—";
    const d = new Date(sec * 1000);
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
  }
  const fmtMs = (ms) => fmtTime(Math.floor(ms / 1000));
  function fmtSize(n) {
    if (n < 1024) return `${n} B`;
    if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`;
    if (n < 1024 ** 3) return `${(n / 1024 / 1024).toFixed(1)} MB`;
    return `${(n / 1024 ** 3).toFixed(2)} GB`;
  }
  function banText(ban) {
    if (!ban) return "";
    return ban.until === 0 ? "永久封禁" : `封禁至 ${fmtTime(ban.until)}`;
  }
  const KIND = { note: "笔记", folder: "文件夹", todo: "待办" };
  const REPORT_ACTION = { dismiss: "已忽略", revoke: "已撤销分享", revoke_ban: "已撤销并封禁" };

  // ---------- 接口 ----------
  class ApiErr extends Error {
    constructor(status, code, message) {
      super(message);
      this.status = status;
      this.code = code;
    }
  }

  async function api(path, body) {
    const opts = { credentials: "same-origin", cache: "no-store", headers: { Accept: "application/json" } };
    if (body !== undefined) {
      opts.method = "POST";
      opts.headers["Content-Type"] = "application/json";
      opts.headers["X-Admin"] = "1";
      opts.body = JSON.stringify(body);
    }
    let res;
    try {
      res = await fetch(API + path, opts);
    } catch (_) {
      throw new ApiErr(0, "offline", navigator.onLine ? "连接服务器失败，请稍后再试" : "网络已断开");
    }
    const data = await res.json().catch(() => null);
    if (!data) throw new ApiErr(res.status, "bad_response", res.status >= 500 ? "服务暂时不可用" : "服务返回了无法识别的内容");
    if (!data.ok) {
      if (res.status === 401 && data.code === "admin_login" && shell) {
        shell = null;
        showLogin("登录已过期，请重新登录");
      }
      throw new ApiErr(res.status, data.code, data.message || "请求失败");
    }
    return data;
  }

  const qs = (obj) =>
    Object.entries(obj)
      .filter(([, v]) => v !== "" && v !== null && v !== undefined)
      .map(([k, v]) => `${k}=${encodeURIComponent(v)}`)
      .join("&");

  // ---------- 提示条 ----------
  const snackbar = document.getElementById("snackbar");
  let snackTimer = 0;
  function toast(text) {
    clearTimeout(snackTimer);
    document.getElementById("snackbar-text").textContent = text;
    snackbar.hidden = false;
    requestAnimationFrame(() => snackbar.classList.add("is-open"));
    snackTimer = setTimeout(() => {
      snackbar.classList.remove("is-open");
      snackTimer = setTimeout(() => (snackbar.hidden = true), 220);
    }, 4000);
  }

  // ---------- 对话框 ----------
  function openDialog(dialog, opener) {
    document.body.append(dialog);
    dialog.returnFocus = opener || document.activeElement;
    dialog.showModal();
    document.body.classList.add("is-locked");
    requestAnimationFrame(() => requestAnimationFrame(() => dialog.classList.add("is-open")));
    dialog.addEventListener("cancel", (e) => {
      e.preventDefault();
      if (!dialog.busy) closeDialog(dialog);
    });
    dialog.addEventListener("click", (e) => {
      if (e.target === dialog && !dialog.busy) closeDialog(dialog);
    });
  }

  function closeDialog(dialog) {
    if (!dialog.open || dialog.closing) return;
    dialog.closing = true;
    dialog.classList.remove("is-open");
    setTimeout(
      () => {
        dialog.close();
        dialog.remove();
        if (!document.querySelector("dialog[open]")) document.body.classList.remove("is-locked");
        const back = dialog.returnFocus;
        if (back && back.isConnected) back.focus({ preventScroll: true });
      },
      reducedMotion.matches ? 0 : 200,
    );
  }

  function busyButton(btn, on) {
    btn.disabled = on;
    btn.classList.toggle("is-loading", on);
    btn.toggleAttribute("aria-busy", on);
  }

  // 确认对话框：run 失败时对话框保持打开并显示原因
  function confirmAction({ title, text, confirm, danger, extra, run, opener }) {
    const err = h("p.form-error", { role: "alert", hidden: true });
    const ok = h(`button.btn.${danger ? "btn-danger" : "btn-filled"}`, { type: "submit" }, h("span", confirm), h("span.spinner", { "aria-hidden": "true" }));
    const cancel = h("button.btn.btn-text", { type: "button" }, "取消");
    const form = h("form.dialog-body", { method: "dialog" }, h("h2.dialog-title", title), text ? h("p.dialog-text", text) : null, extra || null, err, h(".dialog-actions", cancel, ok));
    const dialog = h("dialog.dialog", { "aria-label": title }, form);
    cancel.addEventListener("click", () => closeDialog(dialog));
    form.addEventListener("submit", async (e) => {
      e.preventDefault();
      if (dialog.busy) return;
      dialog.busy = true;
      busyButton(ok, true);
      err.hidden = true;
      try {
        await run();
        closeDialog(dialog);
      } catch (ex) {
        err.textContent = ex.message;
        err.hidden = false;
      } finally {
        dialog.busy = false;
        busyButton(ok, false);
      }
    });
    openDialog(dialog, opener);
    return dialog;
  }

  // ---------- 表单组件 ----------
  let fieldSeq = 0;
  function textField({ label, value = "", type = "text", max, multiline, autocomplete, required }) {
    const id = `f${++fieldSeq}`;
    const input = h(multiline ? "textarea" : "input", {
      id,
      type: multiline ? null : type,
      placeholder: " ",
      maxlength: max || null,
      autocomplete: autocomplete || "off",
      required: required || null,
      rows: multiline ? 3 : null,
    });
    input.value = value;
    const count = max ? h("span.count", `${value.length}/${max}`) : null;
    const help = h("span.help");
    const support = h("p.field-support", { id: `${id}-help` }, help, count);
    input.setAttribute("aria-describedby", `${id}-help`);
    const wrap = h(".field", input, h("label", { for: id }, label), support);
    input.addEventListener("input", () => {
      if (count) count.textContent = `${input.value.length}/${max}`;
      setInvalid(wrap, "");
    });
    wrap.input = input;
    return wrap;
  }

  function setInvalid(wrap, message) {
    wrap.classList.toggle("is-invalid", !!message);
    wrap.querySelector(".help").textContent = message;
    if (message) wrap.input.setAttribute("aria-invalid", "true");
    else wrap.input.removeAttribute("aria-invalid");
  }

  function chips(options, current, onPick, label) {
    const group = h(".chips", { role: "group", "aria-label": label });
    for (const [value, text] of options) {
      const chip = h("button.chip", { type: "button", "aria-pressed": String(value === current) }, icon("check"), text);
      chip.addEventListener("click", () => onPick(value));
      group.append(chip);
    }
    return group;
  }

  function segmented(options, current, label) {
    const group = h(".segmented", { role: "radiogroup", "aria-label": label });
    group.value = current;
    const buttons = options.map(([value, text]) => {
      const b = h("button.seg", { type: "button", role: "radio", "aria-checked": String(value === current), tabindex: value === current ? "0" : "-1" }, icon("check"), text);
      b.addEventListener("click", () => pick(value, b));
      group.append(b);
      return [value, b];
    });
    function pick(value, btn) {
      group.value = value;
      for (const [v, b] of buttons) {
        b.setAttribute("aria-checked", String(v === value));
        b.tabIndex = v === value ? 0 : -1;
      }
      btn.focus();
    }
    group.addEventListener("keydown", (e) => {
      const idx = buttons.findIndex(([v]) => v === group.value);
      const step = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 }[e.key];
      if (!step) return;
      e.preventDefault();
      const [v, b] = buttons[(idx + step + buttons.length) % buttons.length];
      pick(v, b);
    });
    return group;
  }

  function avatarOf(u, cls = "") {
    const name = (u.nickname || "喵").trim().slice(0, 1) || "喵";
    if (u.hasAvatar) {
      const img = h(`img.avatar${cls}`, { src: `${API}/user/avatar?id=${u.id}&v=${u.avatarVer}`, alt: "", loading: "lazy" });
      img.addEventListener("error", () => img.replaceWith(h(`span.avatar${cls}`, { "aria-hidden": "true" }, name)), { once: true });
      return img;
    }
    return h(`span.avatar${cls}`, { "aria-hidden": "true" }, name);
  }

  const loading = () => h(".loading-block", { role: "status", "aria-label": "加载中" }, h("span.spinner.spinner-lg", { "aria-hidden": "true" }));
  const empty = (text) => h(".empty", icon("empty"), h("p", text));
  function failed(message, retry) {
    return h(".error-block", { role: "alert" }, h("p", message), h("button.btn.btn-tonal", { type: "button", onclick: retry }, icon("refresh"), "重试"));
  }

  // 分页列表：每页 30 条，“加载更多”追加；同一列表的旧请求结果会被丢弃
  function pagedList({ fetchPage, renderRow, emptyText, container }) {
    const list = h("ul.list", { role: "list" });
    const foot = h(".list-foot");
    let page = 0;
    let token = 0;
    let loaded = 0;
    container.replaceChildren(loading());
    async function load(reset) {
      const my = ++token;
      if (reset) {
        page = 0;
        loaded = 0;
      }
      const more = foot.querySelector("button");
      if (more) busyButton(more, true);
      try {
        const data = await fetchPage(page);
        if (my !== token) return;
        const rows = data.rows;
        if (reset) list.replaceChildren();
        rows.forEach((r, i) => {
          if (loaded + i > 0) list.append(h("li.list-divider", { role: "presentation" }));
          list.append(h("li", renderRow(r)));
        });
        loaded += rows.length;
        foot.replaceChildren(h("span", `共 ${data.total} 条，已显示 ${loaded} 条`));
        if (loaded < data.total) {
          const btn = h("button.btn.btn-text", { type: "button" }, h("span", "加载更多"), h("span.spinner", { "aria-hidden": "true" }));
          btn.addEventListener("click", () => {
            page += 1;
            load(false);
          });
          foot.append(btn);
        }
        if (reset) container.replaceChildren(data.total ? h("div", list, foot) : empty(emptyText));
      } catch (e) {
        if (my !== token) return;
        if (e.code === "admin_login") return;
        if (reset) container.replaceChildren(failed(e.message, () => load(true)));
        else {
          toast(e.message);
          if (more) busyButton(more, false);
        }
      }
    }
    load(true);
    return { reload: () => load(true) };
  }

  // ---------- 登录 ----------
  function showLogin(message) {
    document.title = "登录 · 喵记管理后台";
    const user = textField({ label: "账号", autocomplete: "username", required: true });
    const pass = textField({ label: "密码", type: "password", autocomplete: "current-password", required: true });
    const err = h("p.form-error", { role: "alert", hidden: !message }, message || "");
    const submit = h("button.btn.btn-filled.btn-wide", { type: "submit" }, h("span", "登录"), h("span.spinner", { "aria-hidden": "true" }));
    const form = h(
      "form.login-card",
      { novalidate: true },
      h(".login-brand", h("img", { src: "/assets/img/icon-128.webp", alt: "", width: 48, height: 48 }), h("div", h("h1.login-title", "喵记管理后台"), h("p.login-sub", "仅限管理员使用"))),
      user,
      pass,
      err,
      submit,
    );
    form.addEventListener("submit", async (e) => {
      e.preventDefault();
      if (submit.disabled) return;
      let bad = false;
      if (!user.input.value.trim()) {
        setInvalid(user, "请输入账号");
        bad = true;
      }
      if (!pass.input.value) {
        setInvalid(pass, "请输入密码");
        bad = true;
      }
      if (bad) {
        form.querySelector("[aria-invalid]").focus();
        return;
      }
      busyButton(submit, true);
      err.hidden = true;
      try {
        await api("/login", { username: user.input.value.trim(), password: pass.input.value });
        pass.input.value = "";
        start();
      } catch (ex) {
        err.textContent = ex.message;
        err.hidden = false;
        pass.input.select();
      } finally {
        busyButton(submit, false);
      }
    });
    app.removeAttribute("aria-busy");
    app.replaceChildren(h("main.login", form));
    user.input.focus();
  }

  // ---------- 框架与路由 ----------
  const NAV = [
    ["overview", "概览", "overview"],
    ["users", "用户", "users"],
    ["shares", "分享", "share"],
    ["reports", "举报", "report"],
    ["items", "云数据", "cloud"],
    ["logs", "操作记录", "log"],
  ];
  let shell = null;

  function parseRoute() {
    const raw = location.hash.replace(/^#\/?/, "");
    const [path, query = ""] = raw.split("?");
    const parts = path.split("/").filter(Boolean);
    const params = Object.fromEntries(new URLSearchParams(query));
    return { name: NAV.some(([n]) => n === parts[0]) ? parts[0] : "overview", id: parts[1] || "", params };
  }

  function go(hash) {
    if (location.hash === hash) render();
    else location.hash = hash;
  }

  function buildShell() {
    const rail = h("nav.rail", { "aria-label": "主导航" }, h(".rail-brand", h("img", { src: "/assets/img/icon-128.webp", alt: "喵记", width: 40, height: 40 })));
    const navLinks = [];
    for (const [name, label, ic] of NAV) {
      const a = h("a.nav-item", { href: `#/${name}` }, h("span.nav-icon", icon(ic), name === "reports" ? h("span.nav-badge", { hidden: true }) : null), h("span", label));
      navLinks.push(a);
      rail.append(a);
    }
    const logout = h("button.icon-btn", { type: "button", "aria-label": "退出登录", title: "退出登录" }, icon("logout"));
    logout.addEventListener("click", doLogout);
    rail.append(h(".rail-foot", logout));

    const menu = h("button.icon-btn.menu-btn", { type: "button", "aria-label": "打开导航" }, icon("menu"));
    menu.addEventListener("click", () => openDrawer(menu));
    const title = h("h1.top-title");
    const topLogout = h("button.icon-btn.menu-btn", { type: "button", "aria-label": "退出登录" }, icon("logout"));
    topLogout.addEventListener("click", doLogout);
    const bar = h("header.top-bar", menu, title, topLogout);
    const content = h("main.content", { id: "content", tabindex: "-1" });
    const main = h(".main", bar, content);
    app.replaceChildren(h(".shell", rail, main));
    addEventListener("scroll", () => bar.classList.toggle("is-scrolled", scrollY > 4), { passive: true });
    return { navLinks, title, content };
  }

  function openDrawer(opener) {
    const { name } = parseRoute();
    const dialog = h("dialog.drawer", { "aria-label": "导航" }, h("p.drawer-title", "喵记管理后台"));
    for (const [n, label, ic] of NAV) {
      const a = h("a.drawer-item", { href: `#/${n}`, "aria-current": n === name ? "page" : null }, icon(ic), h("span", label), n === "reports" && pendingReports ? h("span.count", String(pendingReports)) : null);
      a.addEventListener("click", () => closeDialog(dialog));
      dialog.append(a);
    }
    openDialog(dialog, opener);
  }

  async function doLogout() {
    try {
      await api("/logout", {});
    } catch (_) {
      // 退出接口失败也回到登录页；会话 12 小时后自然失效
    }
    shell = null;
    showLogin("已退出登录");
  }

  function setBadge(n) {
    pendingReports = n;
    const badge = document.querySelector(".nav-badge");
    if (!badge) return;
    badge.hidden = !n;
    badge.textContent = n > 99 ? "99+" : String(n);
  }

  const VIEWS = {};
  let lastName = "";
  function render() {
    if (!shell) return;
    const route = parseRoute();
    const label = NAV.find(([n]) => n === route.name)[1];
    shell.title.textContent = label;
    document.title = `${label} · 喵记管理后台`;
    shell.navLinks.forEach((a, i) => (NAV[i][0] === route.name ? a.setAttribute("aria-current", "page") : a.removeAttribute("aria-current")));
    VIEWS[route.name](route);
    if (route.name !== lastName) {
      scrollTo(0, 0);
      lastName = route.name;
    }
  }

  async function start() {
    try {
      await api("/me");
    } catch (e) {
      app.removeAttribute("aria-busy");
      if (e.code === "admin_login") showLogin();
      else app.replaceChildren(failed(e.message, start));
      return;
    }
    app.removeAttribute("aria-busy");
    shell = buildShell();
    render();
    refreshBadge();
  }

  async function refreshBadge() {
    try {
      const s = await api("/stats");
      setBadge(s.pendingReports);
    } catch (_) {
      // 角标只是提醒，读取失败不打扰
    }
  }

  addEventListener("hashchange", render);

  // ---------- 概览 ----------
  VIEWS.overview = () => {
    // 内容写进本视图自己的容器：数据回来前已切到别的页面时，旧结果不会覆盖新页面
    const c = h("div");
    shell.content.replaceChildren(c);
    c.replaceChildren(loading());
    api("/stats")
      .then((s) => {
        setBadge(s.pendingReports);
        const stat = (label, value, note, href, alert) =>
          h(href ? "a.stat" : ".stat", { href: href || null, class: alert ? "stat is-alert" : "stat" }, h("span.stat-label", label), h("span.stat-value", value), note ? h("span.stat-note", note) : null);
        const max = Math.max(1, ...s.signups.map((d) => d.users));
        const bars = h(".bars", { role: "img", "aria-label": `近 14 天每日注册：${s.signups.map((d) => `${d.day} ${d.users} 人`).join("，")}` });
        for (const d of s.signups) {
          const fill = h(".bar-fill", { class: d.users ? "bar-fill" : "bar-fill is-zero" });
          fill.style.height = `${Math.max(3, (d.users / max) * 100)}%`;
          bars.append(h(".bar", h("span.bar-count", d.users ? String(d.users) : ""), fill, h("span.bar-label", d.day.slice(3))));
        }
        c.replaceChildren(
          h(".page-head", h(".grow", h("h2.headline", "运行概况"), h("p.supporting", `数据更新于 ${fmtTime(Math.floor(Date.now() / 1000))}`)), h("button.btn.btn-tonal", { type: "button", onclick: () => VIEWS.overview() }, icon("refresh"), "刷新")),
          h(
            ".stats",
            stat("注册用户", s.users, `近 7 天新增 ${s.newUsers7d}`, "#/users"),
            stat("登录中的用户", s.online, "有未过期登录的账号"),
            stat("封禁中", s.banned, null, "#/users?filter=banned"),
            stat("待处理举报", s.pendingReports, s.pendingReports ? "点击去处理" : "暂无", "#/reports", s.pendingReports > 0),
            stat("云端笔记", s.notes, `待办 ${s.todos}`, "#/items?kind=note"),
            stat("分享", s.shares, `有效 ${s.activeShares}`, "#/shares"),
            stat("附件与头像", fmtSize(s.storage)),
          ),
          h("h3.section-title", "近 14 天注册"),
          h(".card", bars),
        );
      })
      .catch((e) => e.code !== "admin_login" && c.replaceChildren(failed(e.message, () => VIEWS.overview())));
  };

  // ---------- 用户 ----------
  let usersState = { q: "", filter: "all" };
  VIEWS.users = (route) => {
    const c = shell.content;
    if (route.params.filter) usersState.filter = route.params.filter;
    const split = c.querySelector(".split.users") || buildUsersSplit(c);
    split.classList.toggle("has-detail", !!route.id);
    split.markCurrent(route.id);
    const pane = split.querySelector(".detail-pane");
    if (route.id) renderUserDetail(pane, route.id, split);
    else pane.replaceChildren(h(".detail-empty", h("p", "选择一位用户查看详情")));
  };

  function buildUsersSplit(c) {
    const search = h("input", { type: "search", placeholder: "搜索邮箱、昵称或用户编号", "aria-label": "搜索用户", enterkeyhint: "search" });
    search.value = usersState.q;
    const listBox = h("div");
    const filterBox = h("div");
    const split = h(".split.users", h(".list-pane", h(".toolbar", h("form.search", { role: "search" }, icon("search"), search), filterBox), listBox), h(".detail-pane"));
    let list = null;
    const reload = () => {
      filterBox.replaceChildren(chips([["all", "全部"], ["banned", "封禁中"]], usersState.filter, (v) => { usersState.filter = v; reload(); }, "用户筛选"));
      list = pagedList({
        container: listBox,
        emptyText: usersState.q ? "没有符合条件的用户" : "还没有用户",
        fetchPage: async (page) => {
          const d = await api(`/users?${qs({ q: usersState.q, filter: usersState.filter === "banned" ? "banned" : "", page })}`);
          return { rows: d.users, total: d.total };
        },
        renderRow: (u) =>
          h(
            "a.list-row",
            { href: `#/users/${u.id}`, "data-uid": u.id, "aria-current": String(parseRoute().id) === String(u.id) ? "true" : null },
            avatarOf(u),
            h(".row-main", h("span.row-title", u.nickname || "未设置昵称"), h("span.row-sub", `${u.email} · #${u.id}`, h("span.sm-meta", u.ban ? ` · ${banText(u.ban)}` : ""))),
            h(".row-meta", u.ban ? h("span.badge.badge-error", banText(u.ban)) : null, h("span.badge", `笔记 ${u.notes}`)),
          ),
      });
    };
    let timer = 0;
    search.addEventListener("input", () => {
      clearTimeout(timer);
      timer = setTimeout(() => {
        usersState.q = search.value.trim();
        reload();
      }, 300);
    });
    search.closest("form").addEventListener("submit", (e) => {
      e.preventDefault();
      clearTimeout(timer);
      usersState.q = search.value.trim();
      reload();
    });
    split.markCurrent = (id) => split.querySelectorAll(".list-row").forEach((r) => (r.dataset.uid === String(id) ? r.setAttribute("aria-current", "true") : r.removeAttribute("aria-current")));
    split.reloadList = () => list && list.reload();
    c.replaceChildren(split);
    reload();
    return split;
  }

  async function renderUserDetail(pane, id, split) {
    pane.replaceChildren(loading());
    let u;
    try {
      u = (await api(`/user?id=${encodeURIComponent(id)}`)).user;
    } catch (e) {
      if (e.code !== "admin_login") pane.replaceChildren(failed(e.message, () => renderUserDetail(pane, id, split)));
      return;
    }
    if (parseRoute().id !== String(id)) return;
    const refresh = (nu) => {
      u = nu;
      draw();
      split.reloadList();
    };
    function draw() {
      const back = h("a.btn.btn-text.back-btn", { href: "#/users" }, icon("back"), "返回列表");
      const head = h(
        ".profile",
        avatarOf(u, ".avatar-lg"),
        h(".profile-text", h("h2.profile-name", u.nickname || "未设置昵称"), h("p.profile-sub", `${u.email} · 编号 #${u.id}`), h("p.profile-sub", `注册于 ${fmtTime(u.created)}`)),
        u.ban ? h("span.badge.badge-error", banText(u.ban)) : h("span.badge.badge-primary", "正常"),
      );
      pane.replaceChildren(back, head, profileCard(), banCard(), dataCard(), deviceCard(), dangerCard());
    }

    function profileCard() {
      const nick = textField({ label: "昵称", value: u.nickname, max: 20 });
      const bio = textField({ label: "签名", value: u.bio, max: 60, multiline: true });
      const save = h("button.btn.btn-filled", { type: "submit", disabled: true }, h("span", "保存资料"), h("span.spinner", { "aria-hidden": "true" }));
      const dirty = () => (save.disabled = nick.input.value.trim() === u.nickname && bio.input.value.trim() === u.bio);
      nick.input.addEventListener("input", dirty);
      bio.input.addEventListener("input", dirty);
      const form = h("form.detail-card", { novalidate: true }, h("h3", "资料"), h("p.supporting", "修改后用户的 App 会在下次刷新资料时看到。"), nick, bio, h(".actions", save));
      form.addEventListener("submit", async (e) => {
        e.preventDefault();
        const n = nick.input.value.trim();
        if (!n) return setInvalid(nick, "昵称不能为空"), nick.input.focus();
        busyButton(save, true);
        try {
          const d = await api("/user/update", { id: u.id, nickname: n, bio: bio.input.value.trim() });
          toast("资料已保存");
          refresh(d.user);
        } catch (ex) {
          toast(ex.message);
          busyButton(save, false);
        }
      });

      const file = h("input", { type: "file", accept: "image/jpeg,image/png,image/webp", hidden: true });
      const change = h("button.btn.btn-tonal", { type: "button" }, h("span", "更换头像"), h("span.spinner", { "aria-hidden": "true" }));
      const remove = h("button.btn.btn-text", { type: "button", disabled: !u.hasAvatar }, "移除头像");
      change.addEventListener("click", () => file.click());
      file.addEventListener("change", async () => {
        const f = file.files[0];
        if (!f) return;
        if (f.size > 2 * 1024 * 1024) return toast("头像不能超过 2 MB");
        busyButton(change, true);
        try {
          const b64 = await new Promise((resolve, reject) => {
            const r = new FileReader();
            r.onload = () => resolve(String(r.result).split(",")[1]);
            r.onerror = () => reject(new Error("读取图片失败"));
            r.readAsDataURL(f);
          });
          const d = await api("/user/avatar", { id: u.id, image: b64 });
          toast("头像已更换");
          refresh(d.user);
        } catch (ex) {
          toast(ex.message);
          busyButton(change, false);
        }
      });
      remove.addEventListener("click", (e) =>
        confirmAction({
          title: "移除头像？",
          text: "移除后该用户显示默认头像，原图片不会保留。",
          confirm: "移除",
          danger: true,
          opener: e.currentTarget,
          run: async () => {
            const d = await api("/user/avatar", { id: u.id, remove: true });
            toast("头像已移除");
            refresh(d.user);
          },
        }),
      );
      form.append(h(".actions", change, remove, file));
      return form;
    }

    function banCard() {
      const card = h("section.detail-card", h("h3", "账号状态"));
      if (u.ban) {
        const unban = h("button.btn.btn-tonal", { type: "button" }, "解除封禁");
        unban.addEventListener("click", (e) =>
          confirmAction({
            title: "解除封禁？",
            text: "解除后该用户可以立即登录并使用同步与分享。",
            confirm: "解除封禁",
            opener: e.currentTarget,
            run: async () => {
              const d = await api("/user/unban", { id: u.id });
              toast("已解除封禁");
              refresh(d.user);
            },
          }),
        );
        card.append(
          h(".ban-banner", { role: "status" }, icon("lock"), h("div", h("p", h("strong", banText(u.ban))), h("p", `封禁于 ${fmtTime(u.ban.created)}${u.ban.reason ? `，原因：${u.ban.reason}` : ""}`))),
          h(".actions", unban),
        );
        return card;
      }
      const days = segmented([[1, "1 天"], [7, "7 天"], [30, "30 天"], [0, "永久"]], 1, "封禁时长");
      const reason = textField({ label: "封禁原因（选填，会告诉用户）", max: 100 });
      const ban = h("button.btn.btn-danger-tonal", { type: "button" }, "封禁账号");
      ban.addEventListener("click", (e) => {
        const d = days.value;
        confirmAction({
          title: d === 0 ? "永久封禁该账号？" : `封禁该账号 ${d} 天？`,
          text: "封禁期间该用户无法登录、同步，已有分享也会暂停访问。",
          confirm: "封禁",
          danger: true,
          opener: e.currentTarget,
          run: async () => {
            const r = await api("/user/ban", { id: u.id, days: d, reason: reason.input.value.trim() });
            toast("账号已封禁");
            refresh(r.user);
          },
        });
      });
      card.append(h("p.supporting", "封禁期间无法登录、同步与访问分享，到期自动解除。"), days, reason, h(".actions", ban));
      return card;
    }

    function dataCard() {
      const it = u.items || {};
      const fact = (label, value) => h("div", h("dt", label), h("dd", value));
      const n = (k) => (it[k] ? it[k].live : 0);
      const d = (k) => (it[k] ? it[k].deleted : 0);
      return h(
        "section.detail-card",
        h("h3", "数据"),
        h("dl.facts", fact("云端笔记", n("note")), fact("已删除笔记", d("note")), fact("文件夹", n("folder")), fact("待办", n("todo")), fact("分享", u.shares), fact("被举报", u.reports), fact("附件占用", fmtSize(u.storage))),
        h(".actions", h("a.btn.btn-tonal", { href: `#/items?uid=${u.id}` }, icon("cloud"), "查看云数据"), h("a.btn.btn-text", { href: `#/shares?uid=${u.id}` }, icon("share"), "查看分享")),
      );
    }

    function deviceCard() {
      const card = h("section.detail-card", h("h3", "登录设备"));
      if (!u.devices.length) {
        card.append(h("p.supporting", "当前没有登录中的设备。"));
        return card;
      }
      const list = h("ul.list", { role: "list" });
      u.devices.forEach((dv, i) => {
        if (i) list.append(h("li.list-divider", { role: "presentation" }));
        list.append(h("li", h(".list-row.is-static", h(".row-main", h("span.row-title", dv.device), h("span.row-sub", `登录有效至 ${fmtTime(dv.expires)}`)))));
      });
      const out = h("button.btn.btn-tonal", { type: "button" }, "全部强制下线");
      out.addEventListener("click", (e) =>
        confirmAction({
          title: "让所有设备下线？",
          text: "该用户需要重新登录，未同步到云端的内容仍保留在设备上。",
          confirm: "强制下线",
          opener: e.currentTarget,
          run: async () => {
            const r = await api("/user/logout", { id: u.id });
            toast(`已让 ${r.devices} 台设备下线`);
            refresh(r.user);
          },
        }),
      );
      card.append(list, h(".actions", out));
      return card;
    }

    function dangerCard() {
      const del = h("button.btn.btn-danger", { type: "button" }, "删除账号");
      del.addEventListener("click", (e) => {
        const confirmField = textField({ label: "输入该用户的邮箱以确认" });
        confirmAction({
          title: "删除这个账号？",
          text: `将永久删除 ${u.email} 的资料、云端数据和全部分享，无法恢复。`,
          confirm: "永久删除",
          danger: true,
          extra: confirmField,
          opener: e.currentTarget,
          run: async () => {
            if (confirmField.input.value.trim().toLowerCase() !== u.email.toLowerCase()) {
              setInvalid(confirmField, "邮箱不一致");
              throw new Error("请输入正确的邮箱");
            }
            await api("/user/delete", { id: u.id, confirm: confirmField.input.value.trim() });
            toast("账号已删除");
            split.reloadList();
            go("#/users");
          },
        });
      });
      return h("section.detail-card", h("h3", "危险操作"), h("p.supporting", "删除账号会同时删除云端数据与分享，且无法撤销。"), h(".actions", del));
    }

    draw();
  }

  // ---------- 分享 ----------
  let sharesState = { q: "", filter: "all" };
  VIEWS.shares = (route) => {
    const c = shell.content;
    const uid = route.params.uid || "";
    const search = h("input", { type: "search", placeholder: "搜索标题、分享编号或邮箱", "aria-label": "搜索分享", enterkeyhint: "search" });
    search.value = sharesState.q;
    const listBox = h("div");
    const filterBox = h("div");
    const head = uid ? h(".page-head", h(".grow", h("p.supporting", `只看用户 #${uid} 的分享`)), h("a.btn.btn-text", { href: "#/shares" }, "查看全部")) : null;
    c.replaceChildren(head || "", h(".toolbar", h("form.search", { role: "search" }, icon("search"), search), filterBox), listBox);
    let list;
    const reload = () => {
      filterBox.replaceChildren(chips([["all", "全部"], ["reported", "被举报"]], sharesState.filter, (v) => { sharesState.filter = v; reload(); }, "分享筛选"));
      list = pagedList({
        container: listBox,
        emptyText: "没有符合条件的分享",
        fetchPage: async (page) => {
          const d = await api(`/shares?${qs({ q: sharesState.q, uid, filter: sharesState.filter === "reported" ? "reported" : "", page })}`);
          return { rows: d.shares, total: d.total };
        },
        renderRow: (s) => {
          const state = { ok: ["有效", "badge-primary"], expired: ["已过期", ""], gone: ["笔记已删除", ""] }[s.state];
          const row = h(
            "button.list-row",
            { type: "button" },
            h(".row-main", h("span.row-title", s.title), h("span.row-sub", `${s.nickname} · ${s.email} · ${fmtTime(s.updated)}`)),
            h(".row-meta", h("span.badge", s.kind === "page" ? "分享页" : "直链"), s.locked ? h("span.badge", "有密码") : null, h(`span.badge${state[1] ? "." + state[1] : ""}`, state[0]), s.reports ? h("span.badge.badge-error", `举报 ${s.reports}`) : null, h("span.row-trail", `${s.views} 次浏览`)),
          );
          row.addEventListener("click", () => shareDialog(s.id, row, () => list.reload()));
          return row;
        },
      });
    };
    let timer = 0;
    search.addEventListener("input", () => {
      clearTimeout(timer);
      timer = setTimeout(() => {
        sharesState.q = search.value.trim();
        reload();
      }, 300);
    });
    search.closest("form").addEventListener("submit", (e) => {
      e.preventDefault();
      sharesState.q = search.value.trim();
      reload();
    });
    reload();
  };

  async function shareDialog(id, opener, onChange) {
    let s;
    try {
      s = (await api(`/share?id=${encodeURIComponent(id)}`)).share;
    } catch (e) {
      if (e.code !== "admin_login") toast(e.message);
      if (e.status === 404 && onChange) onChange();
      return;
    }
    const close = h("button.btn.btn-text", { type: "button" }, "关闭");
    const revoke = h("button.btn.btn-danger-tonal", { type: "button" }, "撤销分享");
    const dialog = h(
      "dialog.dialog.dialog-wide",
      { "aria-label": s.title },
      h(
        ".dialog-body",
        h("h2.dialog-title", s.title),
        h("p.dialog-text", `${s.nickname}（${s.email}，#${s.uid}）· ${s.kind === "page" ? "分享页" : "直链"} · ${s.views} 次浏览 · ${s.expires ? `有效期至 ${fmtTime(s.expires)}` : "永久有效"}${s.locked ? " · 有访问密码" : ""}`),
        h("pre.preview", s.body || "（空）"),
        h(".dialog-actions", h("a.btn.btn-text", { href: `#/users/${s.uid}` }, "查看用户"), h("a.btn.btn-text", { href: s.url, target: "_blank", rel: "noopener noreferrer" }, icon("open"), "打开分享"), revoke, close),
      ),
    );
    close.addEventListener("click", () => closeDialog(dialog));
    dialog.querySelector('a[href^="#/users"]').addEventListener("click", () => closeDialog(dialog));
    revoke.addEventListener("click", (e) =>
      confirmAction({
        title: "撤销这条分享？",
        text: "撤销后链接立即失效，分享者的 App 中也会移除这条分享。",
        confirm: "撤销",
        danger: true,
        opener: e.currentTarget,
        run: async () => {
          await api("/share/revoke", { ids: [s.id] });
          toast("分享已撤销");
          closeDialog(dialog);
          if (onChange) onChange();
        },
      }),
    );
    openDialog(dialog, opener);
  }

  // ---------- 举报 ----------
  VIEWS.reports = (route) => {
    const c = shell.content;
    const status = route.params.status === "handled" ? "handled" : "pending";
    const tabs = h(".tabs", { role: "tablist", "aria-label": "举报状态" });
    for (const [v, label] of [["pending", "待处理"], ["handled", "已处理"]]) {
      const t = h("button.tab", { type: "button", role: "tab", "aria-selected": String(v === status), tabindex: v === status ? "0" : "-1" }, label);
      t.addEventListener("click", () => go(v === "handled" ? "#/reports?status=handled" : "#/reports"));
      tabs.append(t);
    }
    tabs.addEventListener("keydown", (e) => {
      if (e.key === "ArrowRight" || e.key === "ArrowLeft") go(status === "handled" ? "#/reports" : "#/reports?status=handled");
    });
    const box = h("div", { role: "tabpanel" });
    c.replaceChildren(tabs, box);
    let page = 0;
    let shown = 0;
    const listEl = h("div");
    const foot = h(".list-foot");
    async function load(reset) {
      if (reset) {
        page = 0;
        shown = 0;
        box.replaceChildren(loading());
      }
      try {
        const d = await api(`/reports?${qs({ status: status === "handled" ? "handled" : "", page })}`);
        if (reset) {
          listEl.replaceChildren();
          box.replaceChildren(d.total ? h("div", listEl, foot) : empty(status === "handled" ? "还没有处理过的举报" : "没有待处理的举报"));
        }
        d.reports.forEach((r) => listEl.append(reportCard(r)));
        shown += d.reports.length;
        foot.replaceChildren(h("span", `共 ${d.total} 条，已显示 ${shown} 条`));
        if (shown < d.total) {
          const more = h("button.btn.btn-text", { type: "button" }, "加载更多");
          more.addEventListener("click", () => {
            page += 1;
            load(false);
          });
          foot.append(more);
        }
        if (status === "pending") setBadge(d.total);
      } catch (e) {
        if (e.code !== "admin_login") box.replaceChildren(failed(e.message, () => load(true)));
      }
    }
    function reportCard(r) {
      const head = h(".report-head", h("span.badge.badge-error", r.reason), h("span.row-trail", fmtTime(r.created)), r.action ? h("span.badge", `${REPORT_ACTION[r.action]} · ${fmtTime(r.handled)}`) : null);
      const card = h(
        "article.report-card",
        head,
        h("h3.report-title", r.exists ? r.title || "无标题" : "分享已不存在"),
        h("p.row-sub", r.exists ? `分享者 ${r.nickname}（${r.email}，#${r.uid}）· 编号 ${r.shareId}` : `编号 ${r.shareId}`),
        r.detail ? h("p.report-detail", r.detail) : null,
      );
      const actions = h(".actions");
      if (r.exists) {
        const view = h("button.btn.btn-text", { type: "button" }, "查看内容");
        view.addEventListener("click", () => shareDialog(r.shareId, view, () => load(true)));
        actions.append(view);
      }
      if (!r.action) {
        const handle = (action, title, text, danger, extra, getExtra) => (e) =>
          confirmAction({
            title,
            text,
            confirm: "确定",
            danger,
            extra,
            opener: e.currentTarget,
            run: async () => {
              await api("/report/handle", Object.assign({ ids: [r.id], action }, getExtra ? getExtra() : {}));
              toast("举报已处理");
              load(true);
            },
          });
        const dismiss = h("button.btn.btn-text", { type: "button" }, "忽略");
        dismiss.addEventListener("click", handle("dismiss", "忽略这条举报？", "内容没有问题时选择忽略，同一分享的其他举报也会一并标记。", false));
        actions.append(dismiss);
        if (r.exists) {
          const revoke = h("button.btn.btn-tonal", { type: "button" }, "撤销分享");
          revoke.addEventListener("click", handle("revoke", "撤销这条分享？", "链接立即失效，账号不受影响。", true));
          const days = segmented([[1, "1 天"], [7, "7 天"], [30, "30 天"], [0, "永久"]], 7, "封禁时长");
          const ban = h("button.btn.btn-danger-tonal", { type: "button" }, "撤销并封禁");
          ban.addEventListener("click", (e) =>
            handle("revoke_ban", "撤销分享并封禁分享者？", "选择封禁时长：", true, days, () => ({ days: days.value, reason: `分享内容被举报：${r.reason}` }))(e),
          );
          actions.append(revoke, ban);
        }
      }
      if (actions.children.length) card.append(actions);
      return card;
    }
    load(true);
  };

  // ---------- 云数据 ----------
  let itemsState = { q: "", kind: "all", deleted: "all" };
  VIEWS.items = (route) => {
    const c = shell.content;
    const uid = route.params.uid || "";
    if (route.params.kind) itemsState.kind = route.params.kind;
    const search = h("input", { type: "search", placeholder: "搜索内容或数据编号", "aria-label": "搜索云数据", enterkeyhint: "search" });
    search.value = itemsState.q;
    const listBox = h("div");
    const filters = h(".toolbar");
    const head = uid ? h(".page-head", h(".grow", h("p.supporting", `只看用户 #${uid} 的云端数据`)), h("a.btn.btn-text", { href: `#/users/${uid}` }, "查看用户"), h("a.btn.btn-text", { href: "#/items" }, "查看全部")) : null;
    c.replaceChildren(head || "", h(".toolbar", h("form.search", { role: "search" }, icon("search"), search)), filters, listBox);
    let list;
    const reload = () => {
      filters.replaceChildren(
        chips([["all", "全部类型"], ["note", "笔记"], ["folder", "文件夹"], ["todo", "待办"]], itemsState.kind, (v) => { itemsState.kind = v; reload(); }, "数据类型"),
        chips([["all", "全部状态"], ["0", "正常"], ["1", "已删除"]], itemsState.deleted, (v) => { itemsState.deleted = v; reload(); }, "数据状态"),
      );
      list = pagedList({
        container: listBox,
        emptyText: "没有符合条件的数据",
        fetchPage: async (page) => {
          const d = await api(`/items?${qs({ uid, q: itemsState.q, kind: itemsState.kind === "all" ? "" : itemsState.kind, deleted: itemsState.deleted === "all" ? "" : itemsState.deleted, page })}`);
          return { rows: d.items, total: d.total };
        },
        renderRow: (it) => {
          const row = h(
            "button.list-row",
            { type: "button" },
            h(".row-main", h("span.row-title", it.title || "（无标题）"), h("span.row-sub", `${it.nickname} · #${it.uid} · 更新于 ${fmtMs(it.updated)}`)),
            h(".row-meta", h("span.badge", KIND[it.kind]), it.deleted ? h("span.badge.badge-error", "已删除") : null, h("span.row-trail", fmtSize(it.size))),
          );
          row.addEventListener("click", () => itemDialog(it, row, () => list.reload()));
          return row;
        },
      });
    };
    let timer = 0;
    search.addEventListener("input", () => {
      clearTimeout(timer);
      timer = setTimeout(() => {
        itemsState.q = search.value.trim();
        reload();
      }, 300);
    });
    search.closest("form").addEventListener("submit", (e) => {
      e.preventDefault();
      itemsState.q = search.value.trim();
      reload();
    });
    reload();
  };

  async function itemDialog(it, opener, onChange) {
    let item;
    try {
      item = (await api(`/item?${qs({ uid: it.uid, kind: it.kind, id: it.id })}`)).item;
    } catch (e) {
      if (e.code !== "admin_login") toast(e.message);
      return;
    }
    const d = item.data || {};
    const body =
      item.kind === "note"
        ? h("div", h("p.dialog-text", `标题：${d.title || "（无标题）"}`), h("pre.preview", d.body || "（空）"))
        : null;
    const raw = h("details", h("summary.muted", "原始数据（JSON）"), h("pre.preview.mono", JSON.stringify(d, null, 2)));
    const close = h("button.btn.btn-text", { type: "button" }, "关闭");
    const toggle = h(`button.btn.${item.deleted ? "btn-tonal" : "btn-danger-tonal"}`, { type: "button" }, item.deleted ? "恢复" : "删除");
    const dialog = h(
      "dialog.dialog.dialog-wide",
      { "aria-label": `${KIND[item.kind]}详情` },
      h(
        ".dialog-body",
        h("h2.dialog-title", `${KIND[item.kind]} · ${it.title || "（无标题）"}`),
        h("p.dialog-text", `${it.nickname}（#${item.uid}）· 编号 ${item.id} · 更新于 ${fmtMs(item.updated)}${item.deleted ? " · 已删除" : ""}`),
        body,
        raw,
        h(".dialog-actions", toggle, close),
      ),
    );
    close.addEventListener("click", () => closeDialog(dialog));
    toggle.addEventListener("click", (e) =>
      confirmAction({
        title: item.deleted ? "恢复这条数据？" : "从云端删除这条数据？",
        text: item.deleted ? "该用户的设备下次同步时会重新出现这条内容。" : "该用户的设备下次同步时也会删除这条内容。之后仍可在「已删除」里恢复。",
        confirm: item.deleted ? "恢复" : "删除",
        danger: !item.deleted,
        opener: e.currentTarget,
        run: async () => {
          await api("/item/state", { uid: item.uid, kind: item.kind, id: item.id, deleted: !item.deleted });
          toast(item.deleted ? "已恢复" : "已删除");
          closeDialog(dialog);
          onChange();
        },
      }),
    );
    openDialog(dialog, opener);
  }

  // ---------- 操作记录 ----------
  VIEWS.logs = () => {
    const c = shell.content;
    const box = h("div");
    c.replaceChildren(h(".page-head", h(".grow", h("p.supporting", "管理后台的登录和每一次修改都记录在这里。"))), box);
    pagedList({
      container: box,
      emptyText: "还没有操作记录",
      fetchPage: async (page) => {
        const d = await api(`/logs?page=${page}`);
        return { rows: d.logs, total: d.total };
      },
      renderRow: (l) =>
        h(".list-row.is-static", h(".row-main", h("span.row-title", `${l.action}${l.target ? ` · ${l.target}` : ""}`), h("span.row-sub", [fmtTime(l.created), l.detail, l.ip].filter(Boolean).join(" · ")))),
    });
  };

  start();
})();
