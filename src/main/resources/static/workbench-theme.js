/* Theme controls for the existing workbench; no chat or SSE handlers are replaced. */
(() => {
  "use strict";

  const storageKey = "agent-switch-workbench-theme";
  const systemTheme = window.matchMedia("(prefers-color-scheme: dark)");
  const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");
  const icons = {
    dark: '<svg class="icon-dark" viewBox="0 0 24 24" aria-hidden="true"><path d="M20.5 14.1A8.5 8.5 0 0 1 9.9 3.5 8.6 8.6 0 1 0 20.5 14.1Z"/></svg>',
    light: '<svg class="icon-light" viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M4.93 4.93l1.41 1.41m11.32 11.32 1.41 1.41M2 12h2m16 0h2M4.93 19.07l1.41-1.41M17.66 6.34l1.41-1.41"/></svg>'
  };
  let observer = null;
  let button = null;
  let savedTheme = null;
  let revealing = false;

  try { savedTheme = window.localStorage.getItem(storageKey); } catch { /* Storage may be disabled. */ }
  if (savedTheme !== "dark" && savedTheme !== "light") savedTheme = null;

  function preferredTheme() {
    return savedTheme || (systemTheme.matches ? "dark" : "light");
  }

  function applyTheme(theme) {
    document.documentElement.dataset.theme = theme;
    if (button) {
      const next = theme === "dark" ? "浅色" : "深色";
      button.setAttribute("aria-label", `切换到${next}模式`);
      button.title = `切换到${next}模式`;
      button.setAttribute("aria-pressed", String(theme === "light"));
    }
    window.dispatchEvent(new CustomEvent("agent-switch:theme", { detail: { theme } }));
  }

  function toggleTheme() {
    if (revealing) return;
    savedTheme = document.documentElement.dataset.theme === "dark" ? "light" : "dark";
    try { window.localStorage.setItem(storageKey, savedTheme); } catch { /* Theme still works this visit. */ }

    if (reducedMotion.matches || typeof document.startViewTransition !== "function") {
      applyTheme(savedTheme);
      return;
    }

    revealing = true;
    const root = document.documentElement;
    const directionClass = savedTheme === "light" ? "theme-expand" : "theme-contract";
    const radius = Math.ceil(Math.hypot(window.innerWidth / 2, window.innerHeight / 2));
    root.style.setProperty("--theme-reveal-radius", `${radius}px`);
    root.classList.add("theme-transitioning", directionClass);
    try {
      const transition = document.startViewTransition(() => applyTheme(savedTheme));
      transition.finished.catch(() => {}).finally(() => {
        root.classList.remove("theme-transitioning", directionClass);
        root.style.removeProperty("--theme-reveal-radius");
        revealing = false;
      });
    } catch {
      root.classList.remove("theme-transitioning", directionClass);
      root.style.removeProperty("--theme-reveal-radius");
      revealing = false;
      applyTheme(savedTheme);
    }
  }

  function ensureButton() {
    const actions = document.querySelector("#app .chat .topbar .actions");
    if (!actions || button?.parentElement === actions) return;
    button?.remove();
    button = document.createElement("button");
    button.type = "button";
    button.className = "theme-toggle";
    button.innerHTML = icons.dark + icons.light;
    button.addEventListener("click", toggleTheme);
    actions.insertBefore(button, actions.firstChild);
    applyTheme(preferredTheme());
  }

  function onSystemThemeChange() {
    if (!savedTheme) applyTheme(preferredTheme());
  }

  function start() {
    if (observer) return;
    const app = document.getElementById("app");
    if (!app) return;
    observer = new MutationObserver(ensureButton);
    observer.observe(app, { childList: true });
    systemTheme.addEventListener("change", onSystemThemeChange);
    ensureButton();
    window.requestAnimationFrame(() => { document.documentElement.dataset.themeReady = "true"; });
  }

  function stop() {
    observer?.disconnect();
    observer = null;
    systemTheme.removeEventListener("change", onSystemThemeChange);
    button?.removeEventListener("click", toggleTheme);
    button?.remove();
    button = null;
  }

  applyTheme(preferredTheme());
  window.addEventListener("pagehide", stop);
  window.addEventListener("pageshow", start);
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", start, { once: true });
  } else {
    start();
  }
})();
