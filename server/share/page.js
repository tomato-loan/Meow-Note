// 分享页交互：时间按访客本地时区显示、专注模式、举报、内容定时刷新
(function () {
  "use strict";
  var page = document.getElementById("page");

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
  if (!page) return;

  var id = page.getAttribute("data-id");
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

  // 专注模式：记住访客的选择
  var FOCUS_KEY = "miaoji-share-focus";
  function setFocus(on) {
    document.body.classList.toggle("focus", on);
    try {
      localStorage.setItem(FOCUS_KEY, on ? "1" : "0");
    } catch (e) {}
  }
  try {
    if (localStorage.getItem(FOCUS_KEY) === "1") setFocus(true);
  } catch (e) {}
  document.getElementById("focus-btn").addEventListener("click", function () {
    setFocus(true);
  });
  document.getElementById("focus-exit").addEventListener("click", function () {
    setFocus(false);
  });
  document.addEventListener("keydown", function (e) {
    if (e.key === "Escape" && document.body.classList.contains("focus") && !dialog.open)
      setFocus(false);
  });

  // 举报
  var dialog = document.getElementById("report");
  var form = document.getElementById("report-form");
  var submit = document.getElementById("report-submit");
  document.getElementById("report-btn").addEventListener("click", function () {
    form.reset();
    dialog.showModal();
  });
  document.getElementById("report-cancel").addEventListener("click", function () {
    dialog.close();
  });
  dialog.addEventListener("click", function (e) {
    if (e.target === dialog) dialog.close();
  });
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
          dialog.close();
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

  // 作者改动笔记后，页面在可见时每 15 秒拉取一次，有变化就替换正文，保留阅读位置
  var version = page.getAttribute("data-version");
  var title = document.getElementById("note-title");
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
        title.textContent = d.title || "无标题";
        document.title = d.title || "无标题";
        body.innerHTML = d.html;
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
