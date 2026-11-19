import { createTextAnimator } from "/static/stream-text.js?v=1";
import { createChatTransport } from "/static/chat-transport.js?v=send-2";

const BATCH_DELAY_MS = 300;
let nextMessage = 0;
const messageId = () => `m${Date.now()}-${nextMessage++}`;
function conversationId() {
  // randomUUID 在部分非 HTTPS 地址不可用，getRandomValues 仍可生成独立标识。
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  return `web-${Array.from(bytes, value => value.toString(16).padStart(2, "0")).join("")}`;
}

/**
 * 使用现有打包页面的 Vue 实例，只提取会话逻辑，不重复加载 Vue。
 * 保留消息、工具卡片、思考、事件面板及流式动画原有的数据结构。
 */
export function createChatSession({ ref, reactive, computed, onUnmounted }) {
  const sessionId = ref(conversationId());
  const messages = reactive([]);
  const eventLog = reactive([]);
  const connected = ref(false);
  const running = ref(false);
  const lastError = ref("");
  const bufStatus = reactive({ checked: false, buffered: false, note: "" });
  const animator = createTextAnimator();
  let assistant = null;
  let round = 1;
  let eventCount = 0;
  let runStartedAt = 0;
  let generation = 0;
  let batchTimer = null;
  let pending = [];
  let postQueue = Promise.resolve();
  let disposed = false;
  const loadingHistory = ref(false);
  let legacyHistory = false;

  // 工作台导航使用同一个会话状态；历史切换不绕过现有消息和流式渲染。
  function publishState(refresh = false) {
    window.dispatchEvent(new CustomEvent("agent-switch:session-state", { detail: {
      sessionId: sessionId.value, busy: running.value || connected.value || pending.length > 0,
      loadingHistory: loadingHistory.value, legacyHistory, refresh,
      title: messages.find(message => message.role === "user")?.text || "新会话"
    } }));
  }

  function logEvent(event) {
    eventLog.push({
      id: messageId(), type: event.type, payload: event.payload || {},
      timestamp: event.timestamp || Date.now()
    });
    if (eventLog.length > 500) eventLog.splice(0, eventLog.length - 500);
  }

  function finishAssistant(answer) {
    if (assistant) animator.finish(assistant, answer);
    assistant = null;
    running.value = false;
  }

  function clientError(error) {
    const message = error?.message || String(error);
    lastError.value = message;
    logEvent({ type: "client_error", payload: { message } });
  }

  function ensureAssistant(question = "") {
    if (!assistant) {
      assistant = reactive({
        id: messageId(), role: "assistant", text: "", streaming: false,
        rounds: [], compresses: [], transitions: [], pending: true,
        interrupted: false, question
      });
      messages.push(assistant);
    }
    return assistant;
  }

  function ensureRound(number) {
    const current = ensureAssistant();
    let item = current.rounds.find(entry => entry.round === number);
    if (!item) {
      item = { round: number, tools: [] };
      current.rounds.push(item);
    }
    return item;
  }

  function findTool(id) {
    for (const entry of assistant?.rounds || []) {
      const tool = entry.tools.find(item => item.id === id);
      if (tool) return tool;
    }
    return null;
  }

  function consume(event) {
    if (disposed) return;
    const payload = event.payload || {};
    // ready 是连接确认，不是智能体开始；心跳也不改变执行状态。
    if (event.type === "ready" || event.type === "heartbeat") return;
    logEvent(event);
    if (event.type === "agent_start") {
      eventCount = 0;
      runStartedAt = Date.now();
      bufStatus.checked = false;
      bufStatus.buffered = false;
      bufStatus.note = "";
    } else eventCount++;

    switch (event.type) {
      case "agent_start": {
        running.value = true;
        round = 1;
        if (assistant?.pending) {
          assistant.question = payload.question;
          assistant.interrupted = true;
        } else ensureAssistant(payload.question);
        break;
      }
      case "round_start":
        running.value = true;
        round = payload.round || 1;
        ensureRound(round);
        break;
      case "llm_reasoning":
        running.value = true;
        animator.append(ensureAssistant(), "think", payload.token);
        break;
      case "llm_response":
        if (payload.content) animator.replace(ensureAssistant(), "think", payload.content);
        break;
      case "llm_token": {
        running.value = true;
        const current = ensureAssistant();
        current.streaming = true;
        animator.append(current, "text", payload.token);
        break;
      }
      case "terminal_approval_required":
      case "tool_approval_required":
        window.dispatchEvent(new CustomEvent("tool-approval-required", {
          detail: { ...payload, sessionId: event.sessionId || sessionId.value }
        }));
        break;
      case "tool_start": {
        running.value = true;
        animator.beforeTool(ensureAssistant());
        const current = ensureRound(round);
        if (!findTool(payload.toolCallId)) current.tools.push({
          name: payload.toolName, id: payload.toolCallId, args: payload.arguments,
          result: "", isError: false, cost: 0, running: true
        });
        break;
      }
      case "tool_end": {
        const tool = findTool(payload.toolCallId);
        if (tool) {
          tool.result = payload.result;
          tool.isError = Boolean(payload.isError);
          tool.cost = payload.consumeTime;
          tool.running = false;
        }
        // 工具结束不代表智能体结束，继续等待模型或 agent_end。
        break;
      }
      case "compress_start":
        ensureAssistant().compresses.push({
          phase: "start", before: payload.before, compress: payload.compress, done: false
        });
        break;
      case "compress_done": {
        const compression = assistant?.compresses.at(-1);
        if (compression) { compression.done = true; compression.after = payload.after; }
        break;
      }
      case "compress_error":
        ensureAssistant().compresses.push({ phase: "error", message: payload.message, done: true });
        break;
      case "error":
      case "client_error":
        lastError.value = payload.message || "执行发生错误";
        if (assistant) animator.append(assistant, "text", `\n[错误] ${lastError.value}`);
        finishAssistant();
        break;
      case "agent_end":
        if (!assistant && payload.answer) ensureAssistant(payload.question);
        finishAssistant(payload.answer);
        if (!bufStatus.checked && runStartedAt) {
          bufStatus.checked = true;
          const elapsed = Date.now() - runStartedAt;
          if (eventCount > 30 && elapsed < 100) {
            bufStatus.buffered = true;
            bufStatus.note = `${eventCount} 个事件在 ${elapsed}ms 内集中到达。可检查后端 flush 和代理缓冲；也可能是上游批量输出。`;
          }
        }
        break;
    }
    if (["agent_start", "agent_end", "error"].includes(event.type)) publishState();
  }

  const transport = createChatTransport({
    onEvent: consume,
    onConnection(value) { connected.value = value; publishState(); },
    onDisconnect(error) {
      if (disposed) return;
      const unfinished = running.value || Boolean(assistant?.pending);
      finishAssistant();
      if (unfinished) clientError(new Error(`事件连接已断开，尚未确认后端任务结束。${error.message}`));
      publishState(true);
    }
  });

  function flush() {
    batchTimer = null;
    const batch = pending;
    pending = [];
    if (!batch.length || disposed) return;
    const currentGeneration = generation;
    const currentSession = sessionId.value;
    // 每批按顺序提交；前一批失败不会阻塞后续发送。
    postQueue = postQueue.then(async () => {
      if (disposed || currentGeneration !== generation) return;
      running.value = true;
      for (const item of batch) item.message.delivery = "sending";
      try {
        await transport.sendMessages(currentSession, batch.map(item => item.text));
        if (disposed || currentGeneration !== generation) return;
        for (const item of batch) item.message.delivery = "accepted";
        // HTTP 接收确认不代表任务完成，由 agent_end 决定运行状态。
      } catch (error) {
        if (disposed || currentGeneration !== generation) return;
        for (const item of batch) item.message.delivery = "failed";
        if (!assistant?.pending) running.value = false;
        if (error?.name !== "AbortError") clientError(error);
        publishState(true);
      }
    }).catch(error => {
      if (!disposed && currentGeneration === generation) clientError(error);
    });
  }

  function send(value) {
    const texts = (Array.isArray(value) ? value : [value])
      .filter(item => typeof item === "string").map(item => item.trim()).filter(Boolean);
    if (!texts.length || disposed || loadingHistory.value) return;
    lastError.value = "";
    for (const text of texts) {
      const message = reactive({
        id: messageId(), role: "user", text, question: text,
        interjection: running.value || Boolean(assistant?.pending), delivery: "queued"
      });
      const index = assistant?.pending ? messages.indexOf(assistant) : -1;
      if (index >= 0) messages.splice(index, 0, message);
      else messages.push(message);
      pending.push({ text, message });
    }
    if (batchTimer !== null) window.clearTimeout(batchTimer);
    batchTimer = window.setTimeout(flush, BATCH_DELAY_MS);
    publishState();
  }

  function stopTransport() {
    generation++;
    if (batchTimer !== null) window.clearTimeout(batchTimer);
    batchTimer = null;
    pending = [];
    postQueue = Promise.resolve();
    transport.disconnect();
  }

  function reset() {
    stopTransport();
    animator.clear();
    messages.splice(0, messages.length);
    eventLog.splice(0, eventLog.length);
    assistant = null;
    running.value = false;
    lastError.value = "";
    bufStatus.checked = false;
    bufStatus.buffered = false;
    bufStatus.note = "";
    legacyHistory = false;
    publishState();
  }

  function newSession() {
    if (running.value || connected.value || pending.length || loadingHistory.value) {
      clientError(new Error("当前任务仍在执行，请等待结束后新建会话。"));
      return;
    }
    reset();
    sessionId.value = conversationId();
    publishState(true);
  }

  async function openSession(event) {
    const requestedId = event.detail?.sessionId;
    if (!requestedId || requestedId === sessionId.value || disposed) return;
    if (running.value || connected.value || pending.length || loadingHistory.value) return;
    loadingHistory.value = true;
    publishState();
    const expectedGeneration = generation;
    try {
      const response = await fetch(`/api/chat/sessions/${encodeURIComponent(requestedId)}`, { cache: "no-store" });
      if (!response.ok) throw new Error(`读取历史会话失败（HTTP ${response.status}）`);
      const conversation = await response.json();
      if (disposed || generation !== expectedGeneration) return;
      reset();
      sessionId.value = requestedId;
      for (const entry of conversation.messages || []) {
        messages.push(reactive({
          id: `history-${entry.id}`, role: entry.role === "user" ? "user" : "assistant",
          text: entry.role === "system" ? `较早对话摘要\n\n${entry.content || ""}` : entry.content || "",
          streaming: false, pending: false, rounds: [], compresses: [], transitions: [],
          interrupted: false, question: "", delivery: "accepted"
        }));
      }
      legacyHistory = Boolean(conversation.legacyHistory);
    } catch (error) {
      if (!disposed) clientError(error);
    } finally {
      loadingHistory.value = false;
      publishState();
    }
  }

  async function deleteSession(event) {
    const requestedId = event.detail?.sessionId;
    if (!requestedId || disposed || running.value || connected.value || pending.length || loadingHistory.value) return;
    loadingHistory.value = true;
    publishState();
    try {
      const response = await fetch(`/api/chat/sessions/${encodeURIComponent(requestedId)}`, {
        method: "DELETE", signal: AbortSignal.timeout(15000)
      });
      if (response.status === 409) throw new Error("此会话仍在执行，请等待结束后删除。");
      if (!response.ok) throw new Error(`删除对话失败（HTTP ${response.status}）`);
      // 删除当前会话后换一个新标识，避免界面内容或旧标识再次留下记录。
      if (requestedId === sessionId.value) {
        sessionId.value = conversationId();
        reset();
      }
      window.dispatchEvent(new CustomEvent("agent-switch:session-deleted", { detail: { sessionId: requestedId } }));
    } catch (error) {
      window.dispatchEvent(new CustomEvent("agent-switch:session-delete-error", {
        detail: { message: error.message || "删除失败，请重试。" }
      }));
    } finally {
      loadingHistory.value = false;
      publishState(true);
    }
  }

  const requestState = () => publishState();
  const missingSession = event => {
    if (event.detail?.sessionId === sessionId.value) newSession();
  };
  window.addEventListener("agent-switch:open-session", openSession);
  window.addEventListener("agent-switch:delete-session", deleteSession);
  window.addEventListener("agent-switch:missing-session", missingSession);
  window.addEventListener("agent-switch:request-session-state", requestState);
  queueMicrotask(() => publishState());

  function onPageHide() {
    stopTransport();
    finishAssistant();
  }

  window.addEventListener("pagehide", onPageHide);
  onUnmounted(() => {
    disposed = true;
    stopTransport();
    transport.destroy();
    animator.destroy();
    window.removeEventListener("pagehide", onPageHide);
    window.removeEventListener("agent-switch:open-session", openSession);
    window.removeEventListener("agent-switch:delete-session", deleteSession);
    window.removeEventListener("agent-switch:missing-session", missingSession);
    window.removeEventListener("agent-switch:request-session-state", requestState);
  });

  return {
    sessionId, messages, eventLog, connected,
    // 保持原组件接口；忙碌指执行中，与 SSE 是否保持连接分开。
    hasActiveStream: running,
    busy: computed(() => running.value),
    canSubmit: computed(() => !disposed && !loadingHistory.value),
    lastError, bufStatus, send, reset, newSession
  };
}
