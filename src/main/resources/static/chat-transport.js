/** 提交 question 后直接读取本次运行的 SSE；运行中追加消息走插话接口。 */
const STREAM_URL = "/api/chat/stream";
const INTERJECT_URL = "/api/agent/interject";
const CONNECT_TIMEOUT_MS = 10000;
const SEND_TIMEOUT_MS = 15000;
const MAX_EVENT_CHARS = 2 * 1024 * 1024;

function aborted() {
  return new DOMException("请求已取消", "AbortError");
}

async function responseError(response, action) {
  let detail = "";
  try {
    const type = response.headers.get("content-type") || "";
    if (type.includes("json")) {
      const body = await response.json();
      detail = body.error || body.message || "";
    }
  } catch {
    // HTTP 状态码仍然可以解释失败，不把 HTML 错误页塞进聊天内容。
  }
  if (response.status === 404 || response.status === 405) {
    const endpoint = action === "追加消息" ? INTERJECT_URL : STREAM_URL;
    return new Error(`后端尚未提供 ${endpoint} 的新接口（HTTP ${response.status}），请先完成接口对接。`);
  }
  const error = new Error(`${action}失败（HTTP ${response.status}）${detail ? `：${String(detail).slice(0, 500)}` : ""}`);
  error.status = response.status;
  return error;
}

/**
 * 增量解析 SSE，兼容 CRLF / LF / CR、跨网络分片和多行 data。
 * 心跳注释不会作为模型事件展示。
 */
function createEventParser(deliver) {
  let buffer = "";
  let name = "";
  let data = [];
  let size = 0;

  function dispatch() {
    if (data.length) {
      let event;
      try {
        event = JSON.parse(data.join("\n"));
      } catch {
        throw new Error("后端 SSE 事件的 data 不是有效 JSON，已停止读取，避免显示不完整结果。");
      }
      if (!event || typeof event !== "object" || Array.isArray(event)) {
        throw new Error("后端 SSE 事件应为包含 type 和 payload 的对象。");
      }
      if (!event.type) event.type = name || "message";
      deliver(event);
    }
    name = "";
    data = [];
    size = 0;
  }

  function line(value) {
    if (!value) {
      dispatch();
      return;
    }
    size += value.length;
    if (size > MAX_EVENT_CHARS) throw new Error("单个 SSE 事件过大，请限制后端事件内容大小。");
    if (value.startsWith(":")) return;
    const colon = value.indexOf(":");
    const field = colon < 0 ? value : value.slice(0, colon);
    let content = colon < 0 ? "" : value.slice(colon + 1);
    if (content.startsWith(" ")) content = content.slice(1);
    if (field === "event") name = content;
    if (field === "data") data.push(content);
  }

  return {
    push(text, final = false) {
      buffer += text;
      for (;;) {
        const index = buffer.search(/[\r\n]/);
        if (index < 0) break;
        if (buffer[index] === "\r" && index === buffer.length - 1 && !final) break;
        const width = buffer[index] === "\r" && buffer[index + 1] === "\n" ? 2 : 1;
        line(buffer.slice(0, index));
        buffer = buffer.slice(index + width);
      }
      if (buffer.length + size > MAX_EVENT_CHARS) throw new Error("单个 SSE 事件过大，请限制后端事件内容大小。");
      if (final) {
        if (buffer) line(buffer);
        buffer = "";
        dispatch();
      }
    }
  };
}

export function createChatTransport({ onEvent, onConnection, onDisconnect }) {
  let active = null;
  let version = 0;
  let destroyed = false;
  const requests = new Set();

  function disconnect() {
    version++;
    const connection = active;
    active = null;
    connection?.controller.abort();
    for (const controller of requests) controller.abort();
    requests.clear();
    onConnection(false);
  }

  function endConnection(connection, error) {
    if (active !== connection || connection.controller.signal.aborted) return;
    active = null;
    connection.controller.abort();
    onConnection(false);
    onDisconnect(error);
  }

  async function readEvents(connection, response) {
    const reader = response.body.getReader();
    const decoder = new TextDecoder("utf-8");
    const parser = createEventParser(event => {
      if (active !== connection || connection.controller.signal.aborted) return;
      if (event.sessionId && event.sessionId !== connection.sessionId) return;
      onEvent(event);
    });
    try {
      for (;;) {
        const { value, done } = await reader.read();
        if (done) break;
        parser.push(decoder.decode(value, { stream: true }));
      }
      parser.push(decoder.decode(), true);
      endConnection(connection, new Error("本次 SSE 响应已结束；下次提问会直接发起新请求。"));
    } finally {
      reader.releaseLock();
    }
  }

  async function open(connection, question, remaining) {
    let timedOut = false;
    const timer = window.setTimeout(() => {
      timedOut = true;
      connection.controller.abort();
    }, CONNECT_TIMEOUT_MS);
    try {
      const response = await fetch(STREAM_URL, {
        method: "POST",
        headers: { Accept: "text/event-stream", "Content-Type": "application/json" },
        body: JSON.stringify({ sessionId: connection.sessionId, question, messages: remaining }),
        cache: "no-store",
        signal: connection.controller.signal
      });
      if (!response.ok) throw await responseError(response, "发送问题");
      if (!response.body || !(response.headers.get("content-type") || "").includes("text/event-stream")) {
        throw new Error("提问接口没有返回 text/event-stream 事件流。");
      }
      if (active !== connection || connection.controller.signal.aborted) {
        await response.body.cancel();
        throw aborted();
      }
      // 这一个 POST 同时提交 question 并接收本次运行的事件。
      onConnection(true);
      void readEvents(connection, response).catch(error => endConnection(connection, error));
      return connection;
    } catch (error) {
      if (active === connection) {
        active = null;
        connection.controller.abort();
        onConnection(false);
      }
      if (timedOut) {
        throw new Error("提问请求建立 SSE 超时。后端应立即发送 ready 事件并刷新响应；问题可能已经被接收，请检查事件流。");
      }
      throw error;
    } finally {
      window.clearTimeout(timer);
    }
  }

  async function startStream(sessionId, question, remaining = []) {
    if (destroyed) throw aborted();
    disconnect();
    const connection = { sessionId, version, controller: new AbortController(), ready: null };
    active = connection;
    connection.ready = open(connection, question, remaining);
    await connection.ready;
    return connection;
  }

  async function postInterjections(connection, messages) {
      const currentVersion = version;
      const controller = new AbortController();
      requests.add(controller);
      let timedOut = false;
      const timer = window.setTimeout(() => {
        timedOut = true;
        controller.abort();
      }, SEND_TIMEOUT_MS);
      try {
        const response = await fetch(INTERJECT_URL, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ sessionId: connection.sessionId, messages }),
          signal: controller.signal
        });
        if (!response.ok) throw await responseError(response, "追加消息");
        const text = await response.text();
        if (destroyed || currentVersion !== version) throw aborted();
        let receipt = null;
        if (text.trim()) {
          try { receipt = JSON.parse(text); } catch { /* 同时兼容纯文本确认。 */ }
        }
        if (receipt?.accepted === false) throw new Error(receipt.error || receipt.message || "后端未接收消息。");
        const returnedId = receipt?.sessionId || receipt?.conversationId;
        if (returnedId && returnedId !== connection.sessionId) {
          throw new Error("后端确认的会话标识与当前 SSE 的会话不一致，请检查接口映射。");
        }
        return receipt;
      } catch (error) {
        if (timedOut) throw new Error("插话确认超时；消息可能已被后端接收，前端不会自动重发。");
        throw error;
      } finally {
        window.clearTimeout(timer);
        requests.delete(controller);
      }
  }

  return {
    async sendMessages(sessionId, messages) {
      if (!sessionId || !Array.isArray(messages) || !messages.length ||
          messages.some(message => typeof message !== "string" || !message.trim())) {
        throw new Error("会话标识和 messages 消息列表不能为空。");
      }

      let connection = active?.sessionId === sessionId ? active : null;
      if (!connection) {
        connection = await startStream(sessionId, messages[0], messages.slice(1));
        return { accepted: true, sessionId };
      }

      await connection.ready;
      if (destroyed || active !== connection || connection.controller.signal.aborted) {
        connection = await startStream(sessionId, messages[0], messages.slice(1));
        return { accepted: true, sessionId };
      }

      try {
        return await postInterjections(connection, messages);
      } catch (error) {
        // 409 明确表示未入队；刚结束的运行可以安全地用新 SSE 提交。
        if (error.status !== 409 || active !== connection) throw error;
        connection = await startStream(sessionId, messages[0], messages.slice(1));
        return { accepted: true, sessionId };
      }
    },
    disconnect,
    destroy() {
      destroyed = true;
      disconnect();
    }
  };
}
