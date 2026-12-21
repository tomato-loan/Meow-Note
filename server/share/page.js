/* 喵记分享页交互：波浪进度环、目录、复制、看图、举报、密码页，以及笔记改动后的自动更新。无外部依赖。 */
(() => {
  "use strict";

  const $ = (sel, root = document) => root.querySelector(sel);
  const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));
  const reducedMotion = matchMedia("(prefers-reduced-motion: reduce)");
  const POLL_MS = 20000;

  // ---------- 提示条：同一时间只显示一条，后来的替换前一条 ----------
  const snackbar = $("#snackbar");
  let snackTimer = 0;
  let snackAction = null;

  function showSnack(text, action) {
    if (!snackbar) return;
    clearTimeout(snackTimer);
    $("#snackbar-text").textContent = text;
    const btn = $("#snackbar-action");
    snackAction = action ? action.run : null;
    btn.hidden = !action;
    if (action) btn.textContent = action.label;
    snackbar.hidden = false;
    requestAnimationFrame(() => snackbar.classList.add("is-open"));
    snackTimer = setTimeout(hideSnack, action ? 8000 : 4000);
  }

  function hideSnack() {
    clearTimeout(snackTimer);
    snackbar.classList.remove("is-open");
    snackTimer = setTimeout(() => {
      snackbar.hidden = true;
    }, 220);
  }

  if (snackbar) {
    $("#snackbar-action").addEventListener("click", () => {
      const run = snackAction;
      hideSnack();
      if (run) run();
    });
  }

  // ---------- 弹层：带进出场动效的 dialog，关闭后焦点回到触发处 ----------
  function openLayer(dialog, opener) {
    if (dialog.open) return;
    dialog.returnFocus = opener || document.activeElement;
    dialog.showModal();
    document.body.classList.add("is-locked");
    requestAnimationFrame(() => requestAnimationFrame(() => dialog.classList.add("is-open")));
  }

  function closeLayer(dialog) {
    if (!dialog.open || dialog.closing) return;
    dialog.closing = true;
    dialog.classList.remove("is-open");
    const done = () => {
      dialog.closing = false;
      dialog.close();
      document.body.classList.remove("is-locked");
      const back = dialog.returnFocus;
      if (back && back.isConnected) back.focus({ preventScroll: true });
    };
    if (reducedMotion.matches) done();
    else setTimeout(done, 200);
  }

  $$("dialog").forEach((dialog) => {
    // Esc 与安卓返回键走同一条带动效的关闭路径
    dialog.addEventListener("cancel", (e) => {
      e.preventDefault();
      closeLayer(dialog);
    });
    // 点到遮罩（dialog 自身而非内容）时关闭
    dialog.addEventListener("click", (e) => {
      if (e.target === dialog) closeLayer(dialog);
    });
  });

  // ---------- 复制 ----------
  async function copyText(text) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch (_) {
      const area = document.createElement("textarea");
      area.value = text;
      area.setAttribute("readonly", "");
      area.className = "visually-hidden";
      document.body.append(area);
      area.select();
      let ok = false;
      try {
        ok = document.execCommand("copy");
      } catch (_) {
        ok = false;
      }
      area.remove();
      return ok;
    }
  }

  // ---------- 密码页 ----------
  const gate = $("#gate-form");
  if (gate) {
    const input = $("#gate-password");
    const reveal = $("#gate-reveal");
    const submit = $("#gate-submit");
    const field = input.closest(".field");
    reveal.addEventListener("click", () => {
      const show = input.type === "password";
      input.type = show ? "text" : "password";
      reveal.setAttribute("aria-pressed", String(show));
      reveal.setAttribute("aria-label", show ? "隐藏密码" : "显示密码");
      input.focus();
    });
    input.addEventListener("input", () => {
      if (!field.classList.contains("is-invalid")) return;
      field.classList.remove("is-invalid");
      input.removeAttribute("aria-invalid");
      $("#gate-help").textContent = "";
    });
    gate.addEventListener("submit", (e) => {
      if (submit.disabled) {
        e.preventDefault();
        return;
      }
      if (input.value.length < 4) {
        e.preventDefault();
        field.classList.add("is-invalid");
        input.setAttribute("aria-invalid", "true");
        const help = $("#gate-help");
        help.setAttribute("role", "alert");
        help.textContent = input.value ? "访问密码为 4 到 32 位" : "请输入访问密码";
        input.focus();
        return;
      }
      submit.disabled = true;
      submit.classList.add("is-loading");
      submit.setAttribute("aria-busy", "true");
    });
    // 从缓存返回本页时恢复按钮
    addEventListener("pageshow", () => {
      submit.disabled = false;
      submit.classList.remove("is-loading");
      submit.removeAttribute("aria-busy");
    });
  }

  const reader = $("#reader");
  if (!reader) return;

  const sid = reader.dataset.id;
  const appBar = $("#app-bar");
  const progress = $("#progress");
  const body = $("#note-body");
  const toTop = $("#to-top");
  let version = reader.dataset.version;

  // ---------- 时间：按访客所在时区显示 ----------
  const fullTime = new Intl.DateTimeFormat("zh-CN", {
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
  });

  function relative(ms) {
    const diff = Date.now() - ms;
    if (diff < 0) return null;
    const min = Math.floor(diff / 60000);
    if (min < 1) return "刚刚";
    if (min < 60) return `${min} 分钟前`;
    const hour = Math.floor(min / 60);
    if (hour < 24) return `${hour} 小时前`;
    const day = Math.floor(hour / 24);
    if (day < 7) return `${day} 天前`;
    return null;
  }

  function paintTimes() {
    $$("time[data-ms]").forEach((el) => {
      const ms = Number(el.dataset.ms);
      if (!ms) return;
      const full = fullTime.format(new Date(ms)).replace(/\//g, "-");
      el.dateTime = new Date(ms).toISOString();
      const rel = "relative" in el.dataset ? relative(ms) : null;
      el.textContent = rel || full;
      el.title = full;
    });
  }

  // ---------- 正文增强：代码块复制、图片可点开 ----------
  // 图标取自 Google Material Symbols Rounded（Apache 2.0），路径原样引用
  const ms = (name, d, cls) => `<svg class="ms ms-${name}${cls ? ` ${cls}` : ""}" viewBox="0 -960 960 960" aria-hidden="true"><path d="${d}"/></svg>`;
  const copyIcon = ms("content-copy", "M360-240q-33 0-56.5-23.5T280-320v-480q0-33 23.5-56.5T360-880h360q33 0 56.5 23.5T800-800v480q0 33-23.5 56.5T720-240H360Zm0-80h360v-480H360v480ZM200-80q-33 0-56.5-23.5T120-160v-520q0-17 11.5-28.5T160-720q17 0 28.5 11.5T200-680v520h400q17 0 28.5 11.5T640-120q0 17-11.5 28.5T600-80H200Zm160-240v-480 480Z", "ic-idle") + ms("check", "m382-354 339-339q12-12 28-12t28 12q12 12 12 28.5T777-636L410-268q-12 12-28 12t-28-12L182-440q-12-12-11.5-28.5T183-497q12-12 28.5-12t28.5 12l142 143Z", "ic-done");

  // 复制成功后按钮里的图标换成对勾，停一会儿再换回来
  function flashDone(btn) {
    btn.classList.remove("is-done");
    void btn.offsetWidth;
    btn.classList.add("is-done");
    clearTimeout(btn.doneTimer);
    btn.doneTimer = setTimeout(() => btn.classList.remove("is-done"), 1600);
  }

  function enhance() {
    $$("pre", body).forEach((pre) => {
      if (pre.parentElement.classList.contains("code")) return;
      const wrap = document.createElement("div");
      wrap.className = "code";
      pre.before(wrap);
      wrap.append(pre);
      pre.tabIndex = 0;
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "icon-btn";
      btn.setAttribute("aria-label", "复制代码");
      btn.innerHTML = copyIcon;
      btn.addEventListener("click", async () => {
        const ok = await copyText(pre.innerText.replace(/\n$/, ""));
        if (ok) flashDone(btn);
        showSnack(ok ? "代码已复制" : "复制失败，请长按选择后复制");
      });
      wrap.append(btn);
    });
    $$("figure img", body).forEach((img) => {
      if (img.parentElement.classList.contains("figure-btn")) return;
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "figure-btn";
      btn.setAttribute("aria-label", "查看大图");
      img.before(btn);
      btn.append(img);
      img.addEventListener("error", () => btn.setAttribute("aria-label", "图片加载失败"), { once: true });
    });
  }

  // ---------- 目录：标题够两个才出现，阅读位置高亮当前章节 ----------
  let headings = [];
  let spy = null;

  function buildOutline() {
    headings = $$("h1, h2, h3, h4, h5, h6", body).filter((h) => h.textContent.trim());
    const minLevel = Math.min(...headings.map((h) => Number(h.tagName[1])), 6);
    const lists = $$("[data-outline]");
    lists.forEach((list) => list.replaceChildren());
    headings.forEach((h, i) => {
      h.id = `sec-${i + 1}`;
      lists.forEach((list) => {
        const li = document.createElement("li");
        const a = document.createElement("a");
        a.className = "outline-link";
        a.href = `#${h.id}`;
        a.dataset.level = String(Number(h.tagName[1]) - minLevel + 1);
        a.textContent = h.textContent.trim();
        li.append(a);
        list.append(li);
      });
    });
    const enough = headings.length >= 2;
    $("#outline-pane").hidden = !enough;
    $("#outline-open").hidden = !enough;
    $("#reader").closest(".layout").classList.toggle("has-outline", enough);
    if (outlineInd) outlineInd.classList.add("is-still");
    watchHeadings();
    if (enough) markCurrent(currentId && document.getElementById(currentId) ? currentId : headings[0].id);
    requestAnimationFrame(() => outlineInd && outlineInd.classList.remove("is-still"));
  }

  // 侧栏目录的指示条：滑到当前章节并随标题行高伸缩，换章时有连续的位移
  const outlineInd = $(".outline-ind");
  let currentId = "";
  function placeIndicator() {
    if (!outlineInd) return;
    const link = $(`#outline-pane .outline-link[aria-current="true"]`);
    if (!link) {
      outlineInd.style.opacity = "0";
      return;
    }
    outlineInd.style.opacity = "1";
    outlineInd.style.transform = `translateY(${link.offsetTop}px)`;
    outlineInd.style.height = `${link.offsetHeight}px`;
    // 当前项在目录可视范围外时把它滚进来，只滚目录自己
    const pane = $("#outline-pane");
    if (pane.scrollHeight > pane.clientHeight) {
      const top = link.offsetTop;
      if (top < pane.scrollTop || top + link.offsetHeight > pane.scrollTop + pane.clientHeight - 24) pane.scrollTop = Math.max(0, top - pane.clientHeight / 3);
    }
  }
  function markCurrent(id) {
    currentId = id;
    $$(".outline-link").forEach((a) => {
      if (a.hash === `#${id}`) a.setAttribute("aria-current", "true");
      else a.removeAttribute("aria-current");
    });
    placeIndicator();
  }
  addEventListener("resize", () => currentId && placeIndicator(), { passive: true });

  function watchHeadings() {
    if (spy) spy.disconnect();
    if (headings.length < 2 || !("IntersectionObserver" in window)) return;
    spy = new IntersectionObserver(
      () => {
        const line = appBar.offsetHeight + 24;
        let current = headings[0];
        for (const h of headings) {
          if (h.getBoundingClientRect().top <= line) current = h;
          else break;
        }
        markCurrent(current.id);
      },
      { rootMargin: "0px 0px -60% 0px", threshold: [0, 1] },
    );
    headings.forEach((h) => spy.observe(h));
  }

  document.addEventListener("click", (e) => {
    const link = e.target.closest(".outline-link");
    if (!link) return;
    e.preventDefault();
    const target = document.getElementById(link.hash.slice(1));
    if (!target) return;
    const sheet = $("#outline-sheet");
    if (sheet.open) closeLayer(sheet);
    // 自己算落点：标题停在应用栏下方 16px，不依赖各浏览器对 scroll-margin 与吸顶栏的不同处理
    const top = target.getBoundingClientRect().top + scrollY - appBar.offsetHeight - 16;
    jumpUntil = Date.now() + 1200;
    scrollTo({ top: Math.max(0, top), behavior: reducedMotion.matches ? "auto" : "smooth" });
    target.tabIndex = -1;
    target.focus({ preventScroll: true });
    if (!reducedMotion.matches) {
      target.classList.remove("is-target");
      void target.offsetWidth;
      target.classList.add("is-target");
      target.addEventListener("animationend", () => target.classList.remove("is-target"), { once: true });
    }
    history.replaceState(null, "", link.hash);
    markCurrent(target.id);
  });

  $("#outline-open").addEventListener("click", (e) => openLayer($("#outline-sheet"), e.currentTarget));

  // ---------- 滚动：刊头标题、波浪进度环、回到顶部 ----------
  const coverTitle = $("#note-title");
  const ringActive = $(".ring-active", progress);
  const ringTrack = $(".ring-track", progress);
  const bar = $("#reading-bar");
  let lastY = scrollY;
  let jumpUntil = 0;
  let ticking = false;
  let lastP = -1;
  let phase = 0;
  let waving = 0;

  // 圆环沿半径做正弦起伏；起点在正上方，顺时针走到当前进度，终点处收拢振幅让终点稳定
  function ringPath(from, to, wave) {
    if (to - from < 0.002) return "";
    const c = 28;
    const r = 23;
    const amp = wave ? 1.5 : 0;
    const n = 12;
    const steps = Math.max(8, Math.ceil((to - from) * 160));
    let d = "";
    for (let i = 0; i <= steps; i++) {
      const t = from + ((to - from) * i) / steps;
      const a = t * Math.PI * 2 - Math.PI / 2;
      const edge = Math.min(1, (t - from) * 40, (to - t) * 40);
      const rr = r + Math.sin(a * n + phase) * amp * edge;
      d += `${i ? "L" : "M"}${(c + Math.cos(a) * rr).toFixed(2)} ${(c + Math.sin(a) * rr).toFixed(2)}`;
    }
    return d;
  }

  function drawRing(p) {
    const gap = p > 0.004 && p < 0.996 ? 0.035 : 0;
    ringActive.setAttribute("d", ringPath(0, p, true));
    ringTrack.setAttribute("d", p >= 0.996 ? "" : ringPath(p + gap, 1 - (p > 0.004 ? gap : 0), false));
  }

  function waveLoop() {
    if (!waving) return;
    phase += 0.18;
    drawRing(lastP);
    waving -= 1;
    requestAnimationFrame(waveLoop);
  }

  function onScroll() {
    ticking = false;
    const y = scrollY;
    const max = document.documentElement.scrollHeight - innerHeight;
    const p = max > 0 ? Math.min(1, Math.max(0, y / max)) : 1;
    if (Math.abs(p - lastP) > 0.0005) {
      lastP = p;
      progress.setAttribute("aria-valuenow", String(Math.round(p * 100)));
      progress.toggleAttribute("data-done", p >= 0.999);
      // 滚动时波纹流动，停下后静止
      if (!reducedMotion.matches) {
        const idle = !waving;
        waving = 36;
        if (idle) requestAnimationFrame(waveLoop);
      }
      drawRing(p);
    }
    // 往下读时阅读工具栏下潜让出正文，往回滑、到顶或读到底时再浮上来
    const delta = y - lastY;
    if (Date.now() < jumpUntil) {
      // 目录跳转、回到顶部这类程序滚动不算“往下读”，工具栏保持可用
      bar.classList.remove("is-dive");
      lastY = y;
    } else if (Math.abs(delta) > 6 || y < 40) {
      const atEnd = y >= max - 24;
      const dive = delta > 0 && y > 160 && !atEnd && !bar.contains(document.activeElement);
      bar.classList.toggle("is-dive", dive);
      lastY = y;
    }
    appBar.classList.toggle("is-scrolled", y > 4);
    appBar.classList.toggle("show-title", coverTitle.getBoundingClientRect().bottom < appBar.offsetHeight);
    toTop.classList.toggle("is-shown", y > innerHeight * 0.5);
  }

  addEventListener(
    "scroll",
    () => {
      if (ticking) return;
      ticking = true;
      requestAnimationFrame(onScroll);
    },
    { passive: true },
  );
  addEventListener("resize", onScroll, { passive: true });

  bar.addEventListener("focusin", () => bar.classList.remove("is-dive"));

  toTop.addEventListener("click", () => {
    jumpUntil = Date.now() + 1200;
    scrollTo({ top: 0, behavior: reducedMotion.matches ? "auto" : "smooth" });
    $("#app-bar a").focus({ preventScroll: true });
  });

  // ---------- 复制链接 ----------
  $$('[data-action="copy-link"]').forEach((btn) =>
    btn.addEventListener("click", async () => {
      const url = location.origin + location.pathname;
      const ok = await copyText(url);
      if (ok) flashDone(btn);
      showSnack(ok ? "链接已复制" : "复制失败，请从地址栏复制");
    }),
  );

  // ---------- 看图 ----------
  const viewer = $("#viewer");
  const viewerImg = $("#viewer-img");
  body.addEventListener("click", (e) => {
    const btn = e.target.closest(".figure-btn");
    if (!btn) return;
    const img = $("img", btn);
    if (!img.complete || !img.naturalWidth) return;
    viewerImg.src = img.currentSrc || img.src;
    openLayer(viewer, btn);
  });
  $("#viewer-close").addEventListener("click", () => closeLayer(viewer));
  viewerImg.addEventListener("click", () => closeLayer(viewer));

  // ---------- 举报 ----------
  const reportDialog = $("#report-dialog");
  const reportForm = $("#report-form");
  const reportSubmit = $("#report-submit");
  const reasons = $(".radio-list", reportForm);
  const reasonError = $("#report-reason-error");
  const detail = $("#report-detail");
  const reportError = $("#report-error");
  let reporting = false;

  $$('[data-action="report"]').forEach((btn) =>
    btn.addEventListener("click", (e) => {
      reportError.textContent = "";
      openLayer(reportDialog, e.currentTarget);
      const first = $("input:checked", reasons) || $("input", reasons);
      first.focus();
    }),
  );
  $("#report-cancel").addEventListener("click", () => closeLayer(reportDialog));
  detail.addEventListener("input", () => {
    $("#report-count").textContent = String(detail.value.length);
  });
  reasons.addEventListener("change", () => {
    reasons.classList.remove("is-invalid");
    reasonError.hidden = true;
  });

  function setReporting(on) {
    reporting = on;
    reportSubmit.disabled = on;
    reportSubmit.classList.toggle("is-loading", on);
    reportSubmit.toggleAttribute("aria-busy", on);
  }

  reportForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    if (reporting) return;
    const reason = $("input:checked", reasons);
    if (!reason) {
      reasons.classList.add("is-invalid");
      reasonError.hidden = false;
      reasonError.setAttribute("role", "alert");
      $("input", reasons).focus();
      return;
    }
    reportError.textContent = "";
    setReporting(true);
    try {
      const res = await fetch(`/s/${sid}/report`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ reason: reason.value, detail: detail.value.trim() }),
        cache: "no-store",
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok && data.ok) {
        closeLayer(reportDialog);
        reportForm.reset();
        $("#report-count").textContent = "0";
        showSnack("已收到举报，感谢你的反馈");
      } else if (res.status === 404 || res.status === 410) {
        reportError.textContent = "这条分享已失效，无需再举报";
      } else {
        reportError.textContent = data.message || "提交失败，请稍后再试";
      }
    } catch (_) {
      reportError.textContent = navigator.onLine ? "提交失败，请稍后再试" : "网络已断开，连上后再提交";
    } finally {
      setReporting(false);
    }
  });

  // ---------- 自动更新：分享者改了笔记，这里拉到新版本后提示刷新 ----------
  let pending = null;
  let polling = false;
  let pollTimer = 0;
  let stopped = false;

  function applyUpdate() {
    if (!pending) return;
    const data = pending;
    pending = null;
    version = String(data.version);
    reader.dataset.version = version;
    body.innerHTML = data.html;
    coverTitle.textContent = data.title || "无标题";
    $("#app-bar-title").textContent = data.title || "无标题";
    document.title = `${data.title || "无标题"} 喵记`;
    $("#meta-words").textContent = String(data.words);
    const updated = $("#meta-updated");
    if (data.updated) updated.dataset.ms = String(data.updated);
    paintTimes();
    enhance();
    buildOutline();
    if (!reducedMotion.matches) {
      body.classList.remove("is-fresh");
      void body.offsetWidth;
      body.classList.add("is-fresh");
    }
    onScroll();
  }

  function showBanner(text) {
    $("#banner-text").textContent = text;
    $("#banner").hidden = false;
  }

  async function poll() {
    if (polling || stopped || document.hidden) return;
    polling = true;
    try {
      const res = await fetch(`/s/${sid}/data`, { cache: "no-store", credentials: "same-origin" });
      if (res.status === 401) {
        stopped = true;
        showBanner("分享者修改了访问密码，刷新页面后重新输入即可继续阅读。");
        return;
      }
      if (res.status === 404 || res.status === 410) {
        stopped = true;
        showBanner("这条分享已失效，下面是你之前打开时的内容。");
        return;
      }
      if (!res.ok) return;
      const data = await res.json();
      $("#banner").hidden = true;
      if (String(data.version) === version) return;
      if (pending && String(pending.version) === String(data.version)) return;
      pending = data;
      showSnack("笔记有更新", { label: "查看新内容", run: applyUpdate });
    } catch (_) {
      // 断网时等 online 事件再拉，不打扰阅读
    } finally {
      polling = false;
    }
  }

  function schedule() {
    clearInterval(pollTimer);
    if (!stopped) pollTimer = setInterval(poll, POLL_MS);
  }

  document.addEventListener("visibilitychange", () => {
    if (!document.hidden) poll();
  });
  addEventListener("online", poll);
  addEventListener("offline", () => showSnack("网络已断开，恢复后会自动检查更新"));

  paintTimes();
  enhance();
  buildOutline();
  onScroll();
  schedule();
  setInterval(paintTimes, 60000);
})();
