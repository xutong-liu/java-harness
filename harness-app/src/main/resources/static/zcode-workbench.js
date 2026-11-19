import { renderMessageAvatar } from "/static/chat-avatar.js?v=1";

(() => {
  "use strict";

  let observer;
  let connectionLabel;
  let sessionList;
  let historyNotice;
  let newChatButton;
  let summaries = [];
  let sessionState = { sessionId: "", title: "新会话", busy: false };
  let refreshing = false;
  let refreshPending = false;
  let confirmingDelete = "";
  let deleteError = "";

  const iconPaths = {
    plus: '<path d="M12 5v14M5 12h14"/>',
    message: '<path d="M21 11.5a8.4 8.4 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.4 8.4 0 0 1-3.8-.9L3 21l1.9-5.7a8.4 8.4 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.4 8.4 0 0 1 3.8-.9h.5a8.5 8.5 0 0 1 8 8z"/>',
    folder: '<path d="M3 7a2 2 0 0 1 2-2h5l2 2h7a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/><path d="M3 10h18"/>',
    activity: '<path d="M22 12h-4l-3 9L9 3l-3 9H2"/>',
    wifi: '<path d="M5 12.55a11 11 0 0 1 14.08 0M1.42 9a16 16 0 0 1 21.16 0M8.53 16.11a6 6 0 0 1 6.95 0M12 20h.01"/>',
    send: '<path d="m22 2-7 20-4-9-9-4Z"/><path d="M22 2 11 13"/>',
    paperclip: '<path d="m21.4 11.1-8.5 8.5a5.5 5.5 0 0 1-7.8-7.8l9.2-9.2a3.7 3.7 0 0 1 5.2 5.2l-9.2 9.2a1.8 1.8 0 0 1-2.6-2.6l8.5-8.5"/>',
    reset: '<path d="M3 12a9 9 0 1 0 2.6-6.4L3 8"/><path d="M3 3v5h5"/>',
    trash: '<path d="M3 6h18M9 6V4h6v2M5 6l1 14h12l1-14M10 10v6M14 10v6"/>'
  };

  function makeIcon(name) {
    const icon = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    icon.setAttribute("viewBox", "0 0 24 24");
    icon.setAttribute("fill", "none");
    icon.setAttribute("stroke", "currentColor");
    icon.setAttribute("stroke-width", "1.8");
    icon.setAttribute("stroke-linecap", "round");
    icon.setAttribute("stroke-linejoin", "round");
    icon.setAttribute("aria-hidden", "true");
    icon.classList.add("zcode-icon");
    icon.innerHTML = iconPaths[name];
    return icon;
  }

  function decorateButton(button, name) {
    if (!button || button.dataset.zcodeIcon) return;
    const label = button.textContent.trim();
    button.setAttribute("aria-label", label);
    button.title = label;
    button.prepend(makeIcon(name));
    button.dataset.zcodeIcon = name;
  }

  function decorateControls(layout) {
    const chat = layout.querySelector(".chat");
    if (!chat) return;
    const status = chat.querySelector(".topbar .status");
    if (status && !status.querySelector(".zcode-icon")) {
      status.prepend(makeIcon("wifi"));
      status.dataset.zcodeIcon = "wifi";
    }
    for (const button of chat.querySelectorAll(".topbar .actions button")) {
      const label = button.textContent.trim();
      if (label.includes("新会话")) decorateButton(button, "plus");
      else if (label.includes("清空界面")) decorateButton(button, "reset");
    }
    for (const button of chat.querySelectorAll(".composer button")) {
      const label = button.textContent.trim();
      if (label.includes("发送")) decorateButton(button, "send");
      else if (label.includes("添加文件")) decorateButton(button, "paperclip");
    }
    const eventTitle = layout.querySelector(".events .panel-head");
    if (eventTitle && !eventTitle.dataset.zcodeIcon) {
      eventTitle.prepend(makeIcon("activity"));
      eventTitle.dataset.zcodeIcon = "activity";
    }
  }

  function syncSidebar(layout) {
    const status = layout.querySelector(".chat .topbar .status");
    if (connectionLabel && status) {
      connectionLabel.textContent = status.textContent.trim() || "等待连接";
      connectionLabel.dataset.connected = String(status.classList.contains("on"));
    }
  }

  function renderSessions() {
    if (!sessionList) return;
    sessionList.replaceChildren();
    const entries = summaries.map(entry => ({ ...entry, saved: true }));
    if (sessionState.sessionId && !entries.some(entry => entry.sessionId === sessionState.sessionId)) {
      entries.unshift({ sessionId: sessionState.sessionId, title: sessionState.title || "新会话", messageCount: 0 });
    }
    for (const entry of entries) {
      const item = document.createElement("div");
      item.className = "zcode-session-item";
      const row = document.createElement("button");
      row.type = "button";
      row.className = "zcode-session-row";
      row.classList.toggle("active", entry.sessionId === sessionState.sessionId);
      row.setAttribute("aria-current", entry.sessionId === sessionState.sessionId ? "page" : "false");
      row.disabled = Boolean(sessionState.busy || sessionState.loadingHistory);
      row.title = entry.title || "未命名对话";
      const label = document.createElement("span");
      label.className = "zcode-session-label";
      label.textContent = entry.title || "未命名对话";
      row.append(makeIcon("message"), label);
      row.addEventListener("click", () => window.dispatchEvent(new CustomEvent("agent-switch:open-session", {
        detail: { sessionId: entry.sessionId }
      })));
      item.append(row);
      if (entry.saved) {
        const remove = document.createElement("button");
        remove.type = "button";
        remove.className = "zcode-session-delete";
        remove.setAttribute("aria-label", `删除对话：${entry.title || "未命名对话"}`);
        remove.title = "删除对话";
        remove.disabled = row.disabled;
        remove.append(makeIcon("trash"));
        remove.addEventListener("click", () => {
          confirmingDelete = entry.sessionId;
          deleteError = "";
          renderSessions();
        });
        item.append(remove);
      }
      if (confirmingDelete === entry.sessionId) {
        const prompt = document.createElement("div");
        prompt.className = "zcode-delete-confirm";
        const label = document.createElement("span");
        label.textContent = "删除此对话及记忆？";
        const cancel = document.createElement("button");
        cancel.type = "button";
        cancel.textContent = "取消";
        cancel.disabled = row.disabled;
        cancel.addEventListener("click", () => { confirmingDelete = ""; renderSessions(); });
        const confirm = document.createElement("button");
        confirm.type = "button";
        confirm.className = "danger";
        confirm.textContent = "删除";
        confirm.disabled = row.disabled;
        confirm.addEventListener("click", () => window.dispatchEvent(new CustomEvent("agent-switch:delete-session", {
          detail: { sessionId: entry.sessionId }
        })));
        prompt.append(label, cancel, confirm);
        item.append(prompt);
      }
      sessionList.append(item);
    }
    if (!entries.length) {
      const empty = document.createElement("p");
      empty.className = "zcode-history-empty";
      empty.textContent = "还没有历史对话";
      sessionList.append(empty);
    }
    if (newChatButton) newChatButton.disabled = Boolean(sessionState.busy || sessionState.loadingHistory);
    if (historyNotice) historyNotice.textContent = sessionState.legacyHistory
      ? "旧版会话展示已保留的记忆，部分早期内容可能已压缩。" : "";
    if (deleteError) {
      const error = document.createElement("p");
      error.className = "zcode-history-error";
      error.setAttribute("role", "alert");
      error.textContent = deleteError;
      sessionList.append(error);
    }
  }

  async function refreshSessions() {
    if (!sessionList) return;
    if (refreshing) { refreshPending = true; return; }
    refreshing = true;
    try {
      const response = await fetch("/api/chat/sessions", { cache: "no-store", signal: AbortSignal.timeout(10000) });
      if (!response.ok) throw new Error("暂时无法加载历史对话");
      const updated = await response.json();
      const currentDisappeared = summaries.some(entry => entry.sessionId === sessionState.sessionId)
        && !updated.some(entry => entry.sessionId === sessionState.sessionId);
      summaries = updated;
      if (currentDisappeared && !sessionState.busy && !sessionState.loadingHistory) {
        window.dispatchEvent(new CustomEvent("agent-switch:missing-session", { detail: { sessionId: sessionState.sessionId } }));
      }
      renderSessions();
    } catch {
      renderSessions();
      const error = document.createElement("p");
      error.className = "zcode-history-empty";
      error.textContent = "历史对话加载失败，点击上方刷新重试。";
      sessionList.append(error);
    } finally {
      refreshing = false;
      if (refreshPending) { refreshPending = false; refreshSessions(); }
    }
  }

  function makeSidebar(layout) {
    if (document.querySelector("#app > .zcode-sidebar")) return;

    const sidebar = document.createElement("aside");
    sidebar.className = "zcode-sidebar";
    sidebar.setAttribute("aria-label", "工作区导航");

    const brand = document.createElement("div");
    brand.className = "zcode-sidebar-brand";
    const mark = document.createElement("span");
    mark.className = "zcode-sidebar-mark";
    mark.innerHTML = renderMessageAvatar("assistant");
    const brandText = document.createElement("div");
    brandText.innerHTML = '<strong>Java Harness</strong><span>本地智能体工作台</span>';
    brand.append(mark, brandText);

    const newChat = document.createElement("button");
    newChatButton = newChat;
    newChat.className = "zcode-new-chat";
    newChat.type = "button";
    newChat.append(makeIcon("plus"), document.createTextNode("新建会话"));
    newChat.addEventListener("click", () => {
      const target = [...layout.querySelectorAll(".chat .topbar .actions button")]
        .find(button => button.textContent.includes("新会话"));
      target?.click();
    });

    const sectionTitle = document.createElement("div");
    sectionTitle.className = "zcode-section-title";
    sectionTitle.append(makeIcon("message"), document.createTextNode("全部对话"));
    const refresh = document.createElement("button");
    refresh.type = "button";
    refresh.className = "zcode-history-refresh";
    refresh.title = "刷新历史对话";
    refresh.setAttribute("aria-label", "刷新历史对话");
    refresh.append(makeIcon("reset"));
    refresh.addEventListener("click", refreshSessions);
    sectionTitle.append(refresh);
    sessionList = document.createElement("nav");
    sessionList.className = "zcode-session-list";
    sessionList.setAttribute("aria-label", "历史会话");
    historyNotice = document.createElement("div");
    historyNotice.className = "zcode-history-notice";

    const spacer = document.createElement("div");
    spacer.className = "zcode-sidebar-spacer";

    const runtime = document.createElement("div");
    runtime.className = "zcode-sidebar-runtime";
    runtime.append(makeIcon("activity"));
    const runtimeText = document.createElement("div");
    runtimeText.innerHTML = '<strong>连接状态</strong><span class="zcode-connection-label">等待连接</span>';
    runtime.append(runtimeText);
    connectionLabel = runtime.querySelector(".zcode-connection-label");

    sidebar.append(brand, newChat, sectionTitle, sessionList, spacer, historyNotice, runtime);
    document.getElementById("app").insertBefore(sidebar, layout);
    decorateControls(layout);
    syncSidebar(layout);
    window.addEventListener("agent-switch:session-state", event => {
      sessionState = event.detail;
      renderSessions();
      if (sessionState.refresh) refreshSessions();
    });
    window.addEventListener("agent-switch:session-deleted", event => {
      summaries = summaries.filter(entry => entry.sessionId !== event.detail.sessionId);
      confirmingDelete = "";
      deleteError = "";
      renderSessions();
    });
    window.addEventListener("agent-switch:session-delete-error", event => {
      deleteError = event.detail.message;
      renderSessions();
    });
    window.dispatchEvent(new Event("agent-switch:request-session-state"));
    refreshSessions();

    const chat = layout.querySelector(".chat .topbar .status");
    if (chat) {
      const chatObserver = new MutationObserver(() => {
        decorateControls(layout);
        syncSidebar(layout);
      });
      chatObserver.observe(chat, { subtree: true, childList: true, characterData: true, attributes: true });
    }
  }

  function mount() {
    const layout = document.querySelector("#app .layout");
    if (layout) {
      makeSidebar(layout);
      decorateControls(layout);
    }
  }

  function start() {
    const app = document.getElementById("app");
    if (!app || observer) return;
    observer = new MutationObserver(mount);
    observer.observe(app, { childList: true });
    mount();
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", start, { once: true });
  else start();
})();
