/* 喵记后台主题：配色公式与 App 的 schemeFor 一致（同一组色相与饱和度、同一套明度档位），在首帧前写入，避免闪色。 */
(() => {
  "use strict";

  const KEY = "mj-admin-theme";
  const ACCENTS = [
    { id: "frost", name: "霜蓝", hue: 212, sat: 0.56 },
    { id: "lavender", name: "薰紫", hue: 252, sat: 0.42 },
    { id: "mint", name: "薄荷", hue: 168, sat: 0.46 },
    { id: "sakura", name: "樱粉", hue: 342, sat: 0.5 },
    { id: "amber", name: "琥珀", hue: 32, sat: 0.68 },
    { id: "coral", name: "珊瑚", hue: 8, sat: 0.62 },
    { id: "slate", name: "青石", hue: 190, sat: 0.5 },
  ];
  const MODES = ["system", "light", "dark"];

  const clamp = (v) => Math.min(1, Math.max(0, v));
  const hsl = (h, s, l) => `hsl(${(((h % 360) + 360) % 360).toFixed(1)} ${(clamp(s) * 100).toFixed(1)}% ${(clamp(l) * 100).toFixed(1)}%)`;

  // 返回 CSS 变量名到颜色的映射，变量名与 admin.css 中的角色一一对应
  function scheme(accent, dark) {
    const h = accent.hue;
    const s = accent.sat;
    const th = h + 38;
    if (!dark) {
      return {
        "--primary": hsl(h, s, 0.42),
        "--on-primary": "#fff",
        "--primary-container": hsl(h, s * 0.95, 0.89),
        "--on-primary-container": hsl(h, s, 0.15),
        "--inverse-primary": hsl(h, s, 0.78),
        "--secondary": hsl(h, s * 0.32, 0.4),
        "--on-secondary": "#fff",
        "--secondary-container": hsl(h, s * 0.45, 0.9),
        "--on-secondary-container": hsl(h, s * 0.4, 0.14),
        "--tertiary": hsl(th, s * 0.7, 0.44),
        "--on-tertiary": "#fff",
        "--tertiary-container": hsl(th, s * 0.8, 0.9),
        "--on-tertiary-container": hsl(th, s * 0.6, 0.15),
        "--error": "#ba1a1a",
        "--on-error": "#fff",
        "--error-container": "#ffdad6",
        "--on-error-container": "#410002",
        "--surface": hsl(h, 0.14, 0.975),
        "--on-surface": hsl(h, 0.12, 0.11),
        "--on-surface-variant": hsl(h, 0.1, 0.32),
        "--inverse-surface": hsl(h, 0.1, 0.18),
        "--inverse-on-surface": hsl(h, 0.1, 0.94),
        "--outline": hsl(h, 0.08, 0.5),
        "--outline-variant": hsl(h, 0.14, 0.82),
        "--sc-lowest": "#fff",
        "--sc-low": hsl(h, 0.2, 0.955),
        "--sc": hsl(h, 0.22, 0.935),
        "--sc-high": hsl(h, 0.22, 0.915),
        "--sc-highest": hsl(h, 0.22, 0.895),
      };
    }
    return {
      "--primary": hsl(h, s, 0.78),
      "--on-primary": hsl(h, s, 0.17),
      "--primary-container": hsl(h, s * 0.62, 0.29),
      "--on-primary-container": hsl(h, s, 0.91),
      "--inverse-primary": hsl(h, s, 0.42),
      "--secondary": hsl(h, s * 0.3, 0.78),
      "--on-secondary": hsl(h, s * 0.3, 0.18),
      "--secondary-container": hsl(h, s * 0.25, 0.27),
      "--on-secondary-container": hsl(h, s * 0.4, 0.9),
      "--tertiary": hsl(th, s * 0.6, 0.8),
      "--on-tertiary": hsl(th, s * 0.5, 0.18),
      "--tertiary-container": hsl(th, s * 0.4, 0.3),
      "--on-tertiary-container": hsl(th, s * 0.6, 0.91),
      "--error": "#ffb4ab",
      "--on-error": "#690005",
      "--error-container": "#93000a",
      "--on-error-container": "#ffdad6",
      "--surface": hsl(h, 0.16, 0.075),
      "--on-surface": hsl(h, 0.1, 0.9),
      "--on-surface-variant": hsl(h, 0.1, 0.76),
      "--inverse-surface": hsl(h, 0.1, 0.9),
      "--inverse-on-surface": hsl(h, 0.12, 0.18),
      "--outline": hsl(h, 0.08, 0.58),
      "--outline-variant": hsl(h, 0.12, 0.28),
      "--sc-lowest": hsl(h, 0.18, 0.05),
      "--sc-low": hsl(h, 0.16, 0.105),
      "--sc": hsl(h, 0.15, 0.125),
      "--sc-high": hsl(h, 0.14, 0.165),
      "--sc-highest": hsl(h, 0.13, 0.205),
    };
  }

  function read() {
    let saved = {};
    try {
      saved = JSON.parse(localStorage.getItem(KEY) || "{}") || {};
    } catch (_) {
      saved = {};
    }
    return {
      mode: MODES.includes(saved.mode) ? saved.mode : "system",
      accent: ACCENTS.some((a) => a.id === saved.accent) ? saved.accent : ACCENTS[0].id,
    };
  }

  const darkQuery = matchMedia("(prefers-color-scheme: dark)");
  let state = read();
  const listeners = new Set();

  const isDark = () => (state.mode === "system" ? darkQuery.matches : state.mode === "dark");
  const accentOf = (id) => ACCENTS.find((a) => a.id === id) || ACCENTS[0];

  function apply() {
    const root = document.documentElement;
    const dark = isDark();
    const vars = scheme(accentOf(state.accent), dark);
    for (const [k, v] of Object.entries(vars)) root.style.setProperty(k, v);
    root.dataset.theme = dark ? "dark" : "light";
    root.style.colorScheme = dark ? "dark" : "light";
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute("content", vars["--sc-low"]);
    listeners.forEach((fn) => fn(state));
  }

  function set(patch) {
    state = Object.assign({}, state, patch);
    try {
      localStorage.setItem(KEY, JSON.stringify(state));
    } catch (_) {
      // 无痕模式写不进去时只在本次打开期间生效
    }
    apply();
  }

  darkQuery.addEventListener("change", () => {
    if (state.mode === "system") apply();
  });
  // 其他标签页改了主题，这里同步
  addEventListener("storage", (e) => {
    if (e.key !== KEY) return;
    state = read();
    apply();
  });

  window.MjTheme = {
    ACCENTS,
    scheme,
    get: () => Object.assign({}, state),
    isDark,
    set,
    onChange: (fn) => listeners.add(fn),
  };
  apply();
})();
