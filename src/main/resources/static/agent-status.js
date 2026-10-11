/* Small Grok status indicator for the existing chat workbench. */
(() => {
  "use strict";

  const labels = {
    idle: "空闲",
    thinking: "思考中",
    loading: "调用工具",
    uploading: "上传中",
    alerting: "发生错误"
  };
  const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");

  let started = false;
  let indicator = null;
  let svg = null;
  let label = null;
  let character = null;
  let snapshotFrame = null;
  let panelBody = null;
  let eventObserver = null;
  let appObserver = null;
  let structureObserver = null;
  let observedLayout = null;
  let observedChat = null;
  let observedBrand = null;
  let seenEvents = new WeakSet();
  let hadRows = false;
  let alertTimer = null;
  let agentRunning = false;
  let toolRunning = false;
  let uploading = false;
  let state = "idle";

  function destroyCharacter() {
    if (snapshotFrame !== null) {
      window.cancelAnimationFrame(snapshotFrame);
      snapshotFrame = null;
    }
    character?.destroy();
    character = null;
  }

  function paintCharacter() {
    if (!svg || typeof window.GrokCharacter !== "function") return;
    const scheme = document.documentElement.dataset.theme === "light" ? "light" : "dark";

    if (reducedMotion.matches) {
      destroyCharacter();
      // Let the character paint its selected overlay once, then stop its loop.
      const still = new window.GrokCharacter(svg, {
        state,
        color: "black",
        scheme,
        reduceMotion: true
      });
      character = still;
      snapshotFrame = window.requestAnimationFrame(() => {
        snapshotFrame = null;
        if (character === still) {
          still.destroy();
          character = null;
        }
      });
      return;
    }

    if (!character) {
      character = new window.GrokCharacter(svg, {
        state,
        color: "black",
        scheme,
        reduceMotion: false
      });
      character.setPaused(document.hidden);
    } else {
      character.setState(state, { resetEyes: false });
    }
  }

  function setState(next) {
    if (state === next) return;
    state = next;
    if (!indicator) return;
    indicator.dataset.state = next;
    indicator.setAttribute("aria-label", `智能体状态：${labels[next]}`);
    label.textContent = labels[next];
    paintCharacter();
  }

  function clearAlert() {
    if (alertTimer !== null) {
      window.clearTimeout(alertTimer);
      alertTimer = null;
    }
  }

  function refreshState() {
    if (alertTimer !== null) return;
    setState(uploading ? "uploading" : toolRunning ? "loading" : agentRunning ? "thinking" : "idle");
  }

  function showAlert() {
    clearAlert();
    setState("alerting");
    alertTimer = window.setTimeout(() => {
      alertTimer = null;
      refreshState();
    }, 1800);
  }

  function consumeEvent(type) {
    switch (type) {
      case "agent_start":
        clearAlert();
        agentRunning = true;
        toolRunning = false;
        refreshState();
        break;
      case "round_start":
      case "llm_response":
      case "llm_token":
      case "compress_start":
      case "compress_done":
        agentRunning = true;
        toolRunning = false;
        refreshState();
        break;
      case "tool_start":
        agentRunning = true;
        toolRunning = true;
        refreshState();
        break;
      case "tool_end":
        toolRunning = false;
        refreshState();
        break;
      case "agent_end":
        clearAlert();
        agentRunning = false;
        toolRunning = false;
        refreshState();
        break;
      case "error":
      case "client_error":
        agentRunning = false;
        toolRunning = false;
        showAlert();
        break;
    }
  }

  function processEvents() {
    if (!panelBody) return;
    // The existing event panel renders newest first. Process new rows in
    // arrival order so a tool_end followed by agent_end ends at idle.
    const hasRows = panelBody.querySelector(":scope > .ev") !== null;
    if (!hasRows && hadRows) {
      clearAlert();
      agentRunning = false;
      toolRunning = false;
      refreshState();
    }
    hadRows = hasRows;
    const fresh = [];
    for (let row = panelBody.firstElementChild; row; row = row.nextElementSibling) {
      if (!row.classList.contains("ev")) continue;
      if (seenEvents.has(row)) break;
      fresh.push(row);
    }
    for (const row of fresh.reverse()) {
      seenEvents.add(row);
      consumeEvent(row.querySelector(".type")?.textContent?.trim());
    }
  }

  function createIndicator(brand) {
    destroyCharacter();
    indicator?.remove();

    indicator = document.createElement("div");
    indicator.className = "agent-grok-status";
    indicator.dataset.state = state;
    indicator.setAttribute("role", "status");
    indicator.setAttribute("aria-live", "polite");
    indicator.setAttribute("aria-label", `智能体状态：${labels[state]}`);

    const disk = document.createElement("div");
    disk.className = "agent-grok-disk";
    svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("aria-hidden", "true");
    disk.appendChild(svg);

    label = document.createElement("span");
    label.className = "agent-grok-label";
    label.textContent = labels[state];
    indicator.append(disk, label);
    brand.appendChild(indicator);
    paintCharacter();
  }

  function ensureMounted() {
    const layout = document.querySelector("#app .layout");
    const chat = layout?.querySelector(".chat");
    const brand = chat?.querySelector(".topbar .brand");
    const body = layout?.querySelector(".events .panel-body");
    if (!layout || !chat || !brand || !body) return;

    if (layout !== observedLayout || chat !== observedChat || brand !== observedBrand) {
      structureObserver?.disconnect();
      structureObserver = new MutationObserver(ensureMounted);
      structureObserver.observe(layout, { childList: true });
      structureObserver.observe(chat, { childList: true });
      structureObserver.observe(brand, { childList: true });
      observedLayout = layout;
      observedChat = chat;
      observedBrand = brand;
    }

    if (!indicator?.isConnected || indicator.parentElement !== brand) createIndicator(brand);

    if (panelBody !== body) {
      eventObserver?.disconnect();
      panelBody = body;
      seenEvents = new WeakSet();
      hadRows = false;
      processEvents();
      eventObserver = new MutationObserver(processEvents);
      eventObserver.observe(panelBody, { childList: true });
    }
  }

  function onUpload(event) {
    switch (event.detail?.phase) {
      case "start":
        clearAlert();
        uploading = true;
        refreshState();
        break;
      case "success":
        uploading = false;
        refreshState();
        break;
      case "error":
        uploading = false;
        showAlert();
        break;
    }
  }

  function onVisibilityChange() {
    if (!reducedMotion.matches) character?.setPaused(document.hidden);
  }

  function onMotionChange() {
    paintCharacter();
  }

  function onThemeChange() {
    if (reducedMotion.matches) paintCharacter();
    else character?.setColor("black", document.documentElement.dataset.theme === "light" ? "light" : "dark");
  }

  function start() {
    if (started) return;
    started = true;
    window.addEventListener("agent-switch:upload", onUpload);
    window.addEventListener("agent-switch:theme", onThemeChange);
    document.addEventListener("visibilitychange", onVisibilityChange);
    reducedMotion.addEventListener("change", onMotionChange);
    const app = document.getElementById("app");
    appObserver = new MutationObserver(ensureMounted);
    appObserver.observe(app, { childList: true });
    ensureMounted();
  }

  function stop() {
    if (!started) return;
    started = false;
    clearAlert();
    appObserver?.disconnect();
    structureObserver?.disconnect();
    eventObserver?.disconnect();
    appObserver = structureObserver = eventObserver = null;
    panelBody = observedLayout = observedChat = observedBrand = null;
    window.removeEventListener("agent-switch:upload", onUpload);
    window.removeEventListener("agent-switch:theme", onThemeChange);
    document.removeEventListener("visibilitychange", onVisibilityChange);
    reducedMotion.removeEventListener("change", onMotionChange);
    destroyCharacter();
    indicator?.remove();
    indicator = svg = label = null;
    seenEvents = new WeakSet();
    hadRows = false;
    agentRunning = toolRunning = uploading = false;
    state = "idle";
  }

  window.addEventListener("pagehide", stop);
  window.addEventListener("pageshow", start);
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", start, { once: true });
  } else {
    start();
  }
})();
