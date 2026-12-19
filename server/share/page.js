// 分享页交互：本地时区时间、水波纹、波浪进度与波浪圆环、顶栏抬升、专注模式、举报面板、看图、提示条、内容定时刷新
(function () {
  "use strict";
  var reduce = window.matchMedia("(prefers-reduced-motion: reduce)");
  var root = getComputedStyle(document.documentElement);
  function spring(name) {
    return {
      easing: root.getPropertyValue("--" + name).trim() || "ease",
      duration: reduce.matches ? 0 : parseFloat(root.getPropertyValue("--" + name + "-ms")) || 200,
    };
  }

  function pad(n) {
    return n < 10 ? "0" + n : "" + n;
  }
  function formatTime(ms) {
    var d = new Date(ms);
    return (
      d.getFullYear() + "-" + pad(d.getMonth() + 1) + "-" + pad(d.getDate()) +
      " " + pad(d.getHours()) + ":" + pad(d.getMinutes())
    );
  }
  function localizeTimes() {
    var list = document.querySelectorAll("time[data-ms]");
    for (var i = 0; i < list.length; i++) {
      var ms = Number(list[i].getAttribute("data-ms"));
      if (ms > 0) {
        list[i].textContent = formatTime(ms);
        list[i].setAttribute("datetime", new Date(ms).toISOString());
      }
    }
  }
  localizeTimes();

  // 波浪圆环：半径随角度正弦起伏的闭合路径，样式里只露出旋转中的一段
  function wavyRing(r, amp, waves) {
    var d = "";
    for (var i = 0; i <= 120; i++) {
      var a = (i / 120) * Math.PI * 2;
      var rr = r + amp * Math.sin(a * waves);
      d += (i ? "L" : "M") + (24 + rr * Math.cos(a)).toFixed(2) + " " + (24 + rr * Math.sin(a)).toFixed(2);
    }
    return d + "Z";
  }
  var ring = wavyRing(17, 1.6, 9);
  var spinners = document.querySelectorAll(".spinner path");
  for (var k = 0; k < spinners.length; k++) spinners[k].setAttribute("d", ring);

  // 水波纹：从按下点扩散，松手、移出或转成滚动后淡出
  document.addEventListener("pointerdown", function (e) {
    var host = e.target.closest && e.target.closest(".btn, .icon-btn, .option");
    if (!host || e.button > 0 || reduce.matches || !host.animate || host.disabled) return;
    var clip = host.querySelector(":scope > .ink-clip");
    if (!clip) {
      clip = document.createElement("span");
      clip.className = "ink-clip";
      host.appendChild(clip);
    }
    var rect = host.getBoundingClientRect();
    var size = Math.hypot(rect.width, rect.height) * 2;
    var dot = document.createElement("span");
    dot.className = "ripple";
    dot.style.width = dot.style.height = size + "px";
    dot.style.left = e.clientX - rect.left - size / 2 + "px";
    dot.style.top = e.clientY - rect.top - size / 2 + "px";
    clip.appendChild(dot);
    var grow = dot.animate([{ transform: "scale(0.2)" }, { transform: "scale(1)" }], {
      duration: 450,
      easing: "cubic-bezier(0.2, 0, 0, 1)",
      fill: "forwards",
    });
    function release() {
      document.removeEventListener("pointerup", release);
      document.removeEventListener("pointercancel", release);
      host.removeEventListener("pointerleave", release);
      var fade = function () {
        dot.animate([{ opacity: 0.12 }, { opacity: 0 }], { duration: 375, fill: "forwards" })
          .onfinish = function () {
            dot.remove();
          };
      };
      if (grow.playState === "finished") fade();
      else setTimeout(fade, Math.max(0, 120 - (grow.currentTime || 0)));
    }
    document.addEventListener("pointerup", release);
    document.addEventListener("pointercancel", release);
    host.addEventListener("pointerleave", release);
  });

  // 提示条：放进浏览器顶层（popover），每次重新弹出都排到已打开的弹窗之上；不支持时挂到打开的弹窗里
  var snack = document.getElementById("snack");
  var snackTimer = 0;
  var canPop = !!(snack && snack.showPopover);
  function toast(text) {
    if (!snack) return;
    clearTimeout(snackTimer);
    snack.textContent = text;
    // 底部面板打开时提示条浮在面板上沿，不挡面板底部的按钮；面板太高放不下时仍贴底
    var sheet = document.querySelector("dialog[open]");
    var lift = "";
    if (sheet) {
      var r = sheet.getBoundingClientRect();
      var above = window.innerHeight - r.top + 12;
      if (r.bottom >= window.innerHeight - 1 && above < window.innerHeight - 96) lift = above + "px";
    }
    snack.style.bottom = lift;
    if (canPop) {
      if (snack.matches(":popover-open")) snack.hidePopover();
      snack.showPopover();
    } else {
      var open = document.querySelector("dialog[open]");
      (open || document.body).appendChild(snack);
    }
    snack.classList.remove("show");
    void snack.offsetWidth;
    snack.classList.add("show");
    snackTimer = setTimeout(function () {
      snack.classList.remove("show");
      snackTimer = setTimeout(function () {
        if (canPop && snack.matches(":popover-open")) snack.hidePopover();
      }, spring("default-spatial").duration);
    }, 2600);
  }

  // 密码页：提交后按钮原地转圈，防止重复提交
  var gate = document.getElementById("gate-form");
  if (gate) {
    gate.addEventListener("submit", function (e) {
      var btn = document.getElementById("gate-submit");
      if (btn.classList.contains("busy")) {
        e.preventDefault();
        return;
      }
      btn.classList.add("busy");
      btn.setAttribute("aria-busy", "true");
    });
    // 从缓存返回时恢复按钮
    window.addEventListener("pageshow", function () {
      var btn = document.getElementById("gate-submit");
      btn.classList.remove("busy");
      btn.removeAttribute("aria-busy");
    });
  }

  var page = document.getElementById("page");
  if (!page || !document.getElementById("bar")) return;
  var id = page.getAttribute("data-id");

  // 波浪阅读进度：已读部分是波浪线，未读部分是直线轨道，末端一个小圆点；靠近两端时波幅收平
  var bar = document.getElementById("bar");
  var title = document.getElementById("note-title");
  var progress = document.getElementById("progress");
  var waveActive = progress.querySelector(".wave-active");
  var waveTrack = progress.querySelector(".wave-track");
  var waveStop = progress.querySelector(".wave-stop");
  function drawProgress(p, phase) {
    var w = progress.clientWidth || bar.clientWidth;
    if (!w) return;
    var mid = 5;
    var gap = 4;
    var x = p * w;
    var amp = 2.5 * Math.min(1, x / 24, Math.max(0, (w - x) / 24));
    var lambda = 32;
    var d = "";
    if (x > 1) {
      for (var i = 0; i <= x; i += 2) {
        var y = mid + amp * Math.sin(((i + phase) / lambda) * Math.PI * 2);
        d += (i ? "L" : "M") + i.toFixed(1) + " " + y.toFixed(2);
      }
    }
    waveActive.setAttribute("d", d);
    var start = x > 1 ? x + gap : 0;
    waveTrack.setAttribute("d", start < w - 6 ? "M" + start.toFixed(1) + " " + mid + "H" + (w - 6) : "");
    waveStop.setAttribute("cx", w - 2);
    waveStop.setAttribute("cy", mid);
    progress.setAttribute("viewBox", "0 0 " + w + " 10");
  }

  // 顶栏抬升、阅读进度与专注模式下退出按钮的随滚动隐藏，全部按帧跟随滚动位置
  var lastY = window.scrollY;
  var ticking = false;
  function onFrame() {
    ticking = false;
    var y = window.scrollY;
    var max = document.documentElement.scrollHeight - window.innerHeight;
    // 波浪随滚动向前推进，停下就静止
    drawProgress(max > 0 ? Math.min(1, Math.max(0, y / max)) : 0, reduce.matches ? 0 : -y * 0.25);
    // 标题滚出顶栏后抬升；用视口位置判断，不受入场动画的 transform 影响
    bar.classList.toggle("raised", title.getBoundingClientRect().bottom < bar.offsetHeight);
    if (Math.abs(y - lastY) > 6) {
      document.body.classList.toggle("scrolling-down", y > lastY && y > 80);
      lastY = y;
    }
  }
  function onScroll() {
    if (!ticking) {
      ticking = true;
      requestAnimationFrame(onFrame);
    }
  }
  window.addEventListener("scroll", onScroll, { passive: true });
  window.addEventListener("resize", onScroll);
  onFrame();

  // 专注模式：支持的浏览器用 View Transition 让版面连贯变形，记住访客的选择
  var FOCUS_KEY = "miaoji-share-focus";
  var focusBtn = document.getElementById("focus-btn");
  function applyFocus(on) {
    document.body.classList.toggle("focus", on);
    focusBtn.setAttribute("aria-pressed", on ? "true" : "false");
    onFrame();
  }
  function setFocus(on) {
    try {
      localStorage.setItem(FOCUS_KEY, on ? "1" : "0");
    } catch (e) {}
    if (document.startViewTransition && !reduce.matches) {
      var anchor = window.scrollY;
      document.startViewTransition(function () {
        applyFocus(on);
        window.scrollTo(0, anchor);
      });
    } else applyFocus(on);
  }
  try {
    if (localStorage.getItem(FOCUS_KEY) === "1") applyFocus(true);
  } catch (e) {}
  focusBtn.addEventListener("click", function () {
    setFocus(!document.body.classList.contains("focus"));
  });
  document.getElementById("focus-exit").addEventListener("click", function () {
    setFocus(false);
    focusBtn.focus();
  });

  // 举报：宽屏对话框、窄屏底部面板；面板可按住顶部拖动，松手按位置与速度决定收起或弹回
  var dialog = document.getElementById("report");
  var form = document.getElementById("report-form");
  var submit = document.getElementById("report-submit");
  var opener = null;
  var closing = false;
  var sending = false;
  function closeReport() {
    if (!dialog.open || closing) return;
    closing = true;
    dialog.classList.add("closing");
    var done = function () {
      dialog.classList.remove("closing");
      dialog.style.transform = "";
      dialog.style.removeProperty("--sheet-drag");
      dialog.close();
      closing = false;
      if (opener) opener.focus();
    };
    if (reduce.matches) done();
    else setTimeout(done, spring("default-spatial").duration);
  }
  document.getElementById("report-btn").addEventListener("click", function (e) {
    if (dialog.open) return;
    opener = e.currentTarget;
    if (!sending) form.reset();
    dialog.showModal();
    var first = form.querySelector("input[name=reason]");
    if (first) first.focus();
  });
  document.getElementById("report-cancel").addEventListener("click", closeReport);
  dialog.addEventListener("cancel", function (e) {
    e.preventDefault();
    closeReport();
  });
  dialog.addEventListener("click", function (e) {
    if (e.target !== dialog) return;
    var r = dialog.getBoundingClientRect();
    var inside =
      e.clientX >= r.left && e.clientX <= r.right && e.clientY >= r.top && e.clientY <= r.bottom;
    if (!inside) closeReport();
  });

  var handle = document.getElementById("report-handle");
  var drag = null;
  handle.addEventListener("pointerdown", function (e) {
    if (getComputedStyle(handle.firstElementChild).display === "none" || closing) return;
    e.preventDefault();
    drag = { y: e.clientY, t: e.timeStamp, dy: 0, v: 0 };
    handle.setPointerCapture(e.pointerId);
  });
  handle.addEventListener("pointermove", function (e) {
    if (!drag) return;
    var dy = Math.max(0, e.clientY - drag.y);
    var dt = Math.max(1, e.timeStamp - drag.t);
    drag.v = (dy - drag.dy) / dt;
    drag.dy = dy;
    drag.t = e.timeStamp;
    dialog.style.transform = "translateY(" + dy + "px)";
  });
  function endDrag() {
    if (!drag) return;
    var d = drag;
    drag = null;
    if (d.dy > dialog.offsetHeight * 0.35 || d.v > 0.6) {
      dialog.style.setProperty("--sheet-drag", d.dy + "px");
      dialog.style.transform = "";
      closeReport();
    } else if (dialog.animate && d.dy > 0) {
      var s = spring("default-spatial");
      dialog.animate(
        [{ transform: "translateY(" + d.dy + "px)" }, { transform: "translateY(0)" }],
        { duration: s.duration, easing: s.easing }
      );
      dialog.style.transform = "";
    } else dialog.style.transform = "";
  }
  handle.addEventListener("pointerup", endDrag);
  handle.addEventListener("pointercancel", endDrag);
  handle.addEventListener("lostpointercapture", endDrag);

  function setSending(on) {
    sending = on;
    submit.disabled = on;
    submit.classList.toggle("busy", on);
    if (on) submit.setAttribute("aria-busy", "true");
    else submit.removeAttribute("aria-busy");
  }
  form.addEventListener("submit", function (e) {
    e.preventDefault();
    if (sending || closing) return;
    var picked = form.querySelector("input[name=reason]:checked");
    if (!picked) {
      toast("请选择举报原因");
      return;
    }
    setSending(true);
    fetch("/s/" + id + "/report", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ reason: picked.value, detail: form.detail.value }),
    })
      .then(function (r) {
        return r.json().then(
          function (j) {
            return { ok: r.ok, body: j };
          },
          function () {
            return { ok: false, body: {} };
          }
        );
      })
      .then(function (res) {
        setSending(false);
        if (res.ok) {
          closeReport();
          toast("已提交举报");
        } else toast(res.body.message || "提交失败，请稍后再试");
      })
      .catch(function () {
        setSending(false);
        toast("网络连接失败，请稍后再试");
      });
  });

  // 看图：从原图位置放大到全屏；点按或下拉关闭，下拉时图片跟手移动、背景随距离变淡
  var viewer = document.getElementById("viewer");
  var big = viewer.querySelector("img");
  var source = null;
  function flipFrom(rect) {
    var to = big.getBoundingClientRect();
    if (!to.width) return "none";
    var sx = rect.width / to.width;
    var sy = rect.height / to.height;
    return (
      "translate(" + (rect.left - to.left) + "px," + (rect.top - to.top) + "px) " +
      "scale(" + sx + "," + sy + ")"
    );
  }
  function openViewer(img) {
    source = img;
    big.src = img.currentSrc || img.src;
    big.alt = img.alt || "";
    big.style.transformOrigin = "0 0";
    viewer.hidden = false;
    var start = function () {
      var s = spring("slow-spatial");
      if (big.animate)
        big.animate([{ transform: flipFrom(img.getBoundingClientRect()) }, { transform: "none" }], {
          duration: s.duration,
          easing: s.easing,
        });
      requestAnimationFrame(function () {
        viewer.classList.add("open");
      });
    };
    if (big.complete) start();
    else big.onload = start;
  }
  function closeViewer(fromY) {
    viewer.classList.remove("open");
    var s = spring("default-spatial");
    var from = fromY ? "translateY(" + fromY + "px)" : "none";
    var end = function () {
      viewer.hidden = true;
      big.style.transform = "";
      big.removeAttribute("src");
    };
    if (!big.animate || !source || reduce.matches) return end();
    big.animate([{ transform: from }, { transform: flipFrom(source.getBoundingClientRect()) }], {
      duration: s.duration,
      easing: s.easing,
      fill: "forwards",
    }).onfinish = end;
  }
  document.getElementById("note-body").addEventListener("click", function (e) {
    var img = e.target.closest("img");
    if (img && !img.closest("a")) openViewer(img);
  });
  var pull = null;
  viewer.addEventListener("pointerdown", function (e) {
    pull = { y: e.clientY, dy: 0 };
    viewer.setPointerCapture(e.pointerId);
  });
  viewer.addEventListener("pointermove", function (e) {
    if (!pull) return;
    pull.dy = e.clientY - pull.y;
    big.style.transform = "translateY(" + pull.dy + "px)";
    viewer.style.backgroundColor =
      "rgba(0,0,0," + Math.max(0.2, 0.9 - Math.abs(pull.dy) / 600) + ")";
  });
  function endPull() {
    if (!pull) return;
    var dy = pull.dy;
    pull = null;
    viewer.style.backgroundColor = "";
    if (Math.abs(dy) < 8 || Math.abs(dy) > 120) closeViewer(dy);
    else if (big.animate) {
      var s = spring("default-spatial");
      big.animate([{ transform: "translateY(" + dy + "px)" }, { transform: "none" }], {
        duration: s.duration,
        easing: s.easing,
      });
      big.style.transform = "";
    } else big.style.transform = "";
  }
  viewer.addEventListener("pointerup", endPull);
  viewer.addEventListener("pointercancel", function () {
    if (!pull) return;
    pull = null;
    viewer.style.backgroundColor = "";
    big.style.transform = "";
  });
  document.addEventListener("keydown", function (e) {
    if (e.key !== "Escape") return;
    if (!viewer.hidden) closeViewer(0);
    else if (document.body.classList.contains("focus") && !dialog.open) setFocus(false);
  });

  // 作者改动笔记后，页面在可见时每 15 秒拉取一次，有变化就淡入新正文，保留阅读位置
  var version = page.getAttribute("data-version");
  var barTitle = document.getElementById("bar-title");
  var body = document.getElementById("note-body");
  var created = document.getElementById("meta-created");
  var updated = document.getElementById("meta-updated");
  var words = document.getElementById("meta-words");
  var busy = false;
  function refresh() {
    if (busy || document.hidden) return;
    busy = true;
    fetch("/s/" + id + "/data", { cache: "no-store" })
      .then(function (r) {
        if (r.status === 404 || r.status === 410 || r.status === 401) {
          location.reload();
          return null;
        }
        return r.ok ? r.json() : null;
      })
      .then(function (d) {
        if (!d || String(d.version) === version) return;
        version = String(d.version);
        var name = d.title || "无标题";
        title.textContent = name;
        barTitle.textContent = name;
        document.title = name;
        body.classList.add("swap");
        setTimeout(function () {
          body.innerHTML = d.html;
          body.classList.remove("swap");
          onFrame();
        }, spring("fast-effects").duration);
        if (d.created) created.setAttribute("data-ms", d.created);
        if (d.updated) updated.setAttribute("data-ms", d.updated);
        words.textContent = d.words;
        localizeTimes();
      })
      .catch(function () {})
      .then(function () {
        busy = false;
      });
  }
  setInterval(refresh, 15000);
  document.addEventListener("visibilitychange", refresh);
})();
