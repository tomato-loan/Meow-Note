// 分享页交互：本地时区时间、水波纹、顶栏抬升与阅读进度、专注模式、举报面板、看图、内容定时刷新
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

  // 水波纹：从按下点扩散，松手后淡出；动画可被下一次按下打断
  document.addEventListener("pointerdown", function (e) {
    var host = e.target.closest && e.target.closest(".ink");
    if (!host || e.button > 0 || reduce.matches || !host.animate) return;
    var rect = host.getBoundingClientRect();
    var size = Math.hypot(rect.width, rect.height) * 2;
    var dot = document.createElement("span");
    dot.className = "ripple";
    dot.style.width = dot.style.height = size + "px";
    dot.style.left = e.clientX - rect.left - size / 2 + "px";
    dot.style.top = e.clientY - rect.top - size / 2 + "px";
    host.appendChild(dot);
    var grow = dot.animate([{ transform: "scale(0.2)" }, { transform: "scale(1)" }], {
      duration: 450,
      easing: "cubic-bezier(0.2, 0, 0, 1)",
      fill: "forwards",
    });
    function release() {
      document.removeEventListener("pointerup", release);
      document.removeEventListener("pointercancel", release);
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
  });

  var page = document.getElementById("page");
  if (!page || !document.getElementById("bar")) return;
  var id = page.getAttribute("data-id");

  // 提示条
  var snack = document.getElementById("snack");
  var snackTimer = 0;
  function toast(text) {
    snack.textContent = text;
    snack.classList.add("show");
    clearTimeout(snackTimer);
    snackTimer = setTimeout(function () {
      snack.classList.remove("show");
    }, 2600);
  }

  // 顶栏抬升、阅读进度与专注模式下退出按钮的随滚动隐藏，全部按帧跟随滚动位置
  var bar = document.getElementById("bar");
  var title = document.getElementById("note-title");
  var progress = document.getElementById("progress");
  var lastY = window.scrollY;
  var ticking = false;
  function onFrame() {
    ticking = false;
    var y = window.scrollY;
    var max = document.documentElement.scrollHeight - window.innerHeight;
    progress.style.transform = "scaleX(" + (max > 0 ? Math.min(1, y / max) : 0) + ")";
    bar.classList.toggle("raised", y > title.offsetTop + title.offsetHeight - bar.offsetHeight);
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
  });

  // 举报：宽屏对话框、窄屏底部面板；面板可按住顶部拖动，松手按位置与速度决定收起或弹回
  var dialog = document.getElementById("report");
  var form = document.getElementById("report-form");
  var submit = document.getElementById("report-submit");
  var closing = false;
  function closeReport() {
    if (!dialog.open || closing) return;
    closing = true;
    dialog.classList.add("closing");
    var done = function () {
      dialog.classList.remove("closing");
      dialog.style.transform = "";
      dialog.style.removeProperty("--sheet-from");
      dialog.close();
      closing = false;
    };
    if (reduce.matches) done();
    else setTimeout(done, spring("default-effects").duration);
  }
  document.getElementById("report-btn").addEventListener("click", function () {
    form.reset();
    dialog.classList.remove("settled");
    dialog.showModal();
  });
  dialog.addEventListener("animationend", function (e) {
    if (e.target === dialog && !closing) dialog.classList.add("settled");
  });
  document.getElementById("report-cancel").addEventListener("click", closeReport);
  dialog.addEventListener("cancel", function (e) {
    e.preventDefault();
    closeReport();
  });
  dialog.addEventListener("click", function (e) {
    if (e.target === dialog) {
      var r = dialog.getBoundingClientRect();
      var inside =
        e.clientX >= r.left && e.clientX <= r.right && e.clientY >= r.top && e.clientY <= r.bottom;
      if (!inside) closeReport();
    }
  });

  var handle = document.getElementById("report-handle");
  var drag = null;
  handle.addEventListener("pointerdown", function (e) {
    if (getComputedStyle(handle.firstElementChild).display === "none") return;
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
      dialog.style.setProperty("--sheet-from", "100%");
      dialog.style.transform = "translateY(" + d.dy + "px)";
      closeReport();
    } else if (dialog.animate) {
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

  form.addEventListener("submit", function (e) {
    e.preventDefault();
    var picked = form.querySelector("input[name=reason]:checked");
    if (!picked) {
      toast("请选择举报原因");
      return;
    }
    submit.disabled = true;
    fetch("/s/" + id + "/report", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ reason: picked.value, detail: form.detail.value }),
    })
      .then(function (r) {
        return r.json().then(function (j) {
          return { ok: r.ok, body: j };
        });
      })
      .then(function (res) {
        if (res.ok) {
          closeReport();
          toast("已提交举报");
        } else toast(res.body.message || "提交失败，请稍后再试");
      })
      .catch(function () {
        toast("网络连接失败，请稍后再试");
      })
      .then(function () {
        submit.disabled = false;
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
    if (!big.animate || !source) return end();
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
  viewer.addEventListener("pointerup", function () {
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
