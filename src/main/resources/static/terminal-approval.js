(() => {
  const queue = [];
  let active = null;
  let timer = null;

  function element(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    return node;
  }

  function closeCard() {
    if (timer) clearInterval(timer);
    timer = null;
    active?.card.remove();
    active = null;
  }

  function showNext() {
    if (active || queue.length === 0) return;
    const request = queue.shift();
    const chat = document.querySelector(".layout .chat, .chat");
    if (!chat) {
      queue.unshift(request);
      requestAnimationFrame(showNext);
      return;
    }

    const card = element("section", "terminal-approval-banner");
    const isFile = request.kind === "file_write";
    const title = isFile ? (request.overwrite ? "覆盖本机文件需要确认" : "写入本机文件需要确认") : "终端命令需要确认";
    card.setAttribute("role", "alertdialog");
    card.setAttribute("aria-label", title);
    const heading = element("div", "terminal-approval-heading", title);
    const command = element("pre", "terminal-approval-command", isFile ? request.targetPath : request.command || "");
    const directory = element("div", "terminal-approval-directory", isFile
      ? (request.overwrite ? "本机文件 · 将覆盖已有内容" : "本机文件 · 批准后创建文件及所需目录")
      : `虚拟机目录：${request.workingDirectory || "未知"}`);
    const footer = element("div", "terminal-approval-footer");
    const countdown = element("span", "terminal-approval-countdown");
    const actions = element("div", "terminal-approval-actions");
    const reject = element("button", "terminal-approval-reject", "拒绝");
    const approve = element("button", "terminal-approval-accept", isFile ? (request.overwrite ? "允许覆盖" : "允许写入") : "允许执行");
    const error = element("div", "terminal-approval-error");
    reject.type = approve.type = "button";
    actions.append(reject, approve);
    footer.append(countdown, actions);
    card.append(heading, command, directory);
    if (isFile) {
      const preview = element("details", "terminal-approval-file-preview");
      const length = Number(request.contentLength) || 0;
      preview.append(element("summary", "", length > 2000
        ? `写入内容预览（前 2000 字符，共 ${length} 字符）` : `写入内容预览（${length} 字符）`),
        element("pre", "terminal-approval-preview", request.contentPreview || "（空文件）"));
      card.append(preview);
    }
    card.append(error, footer);
    chat.append(card);
    active = { request, card, countdown, error, reject, approve };

    let submitting = false;
    async function decide(approved) {
      if (!active || active.request !== request || submitting) return;
      submitting = true;
      reject.disabled = approve.disabled = true;
      error.textContent = "正在提交选择…";
      try {
        const response = await fetch("/api/tool/approval", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            sessionId: request.sessionId,
            approvalId: request.approvalId,
            approved
          })
        });
        if (!response.ok && response.status !== 410) throw new Error("确认提交失败，请重试");
        closeCard();
        showNext();
      } catch (cause) {
        error.textContent = cause.message || "提交失败，请重试";
        submitting = false;
        reject.disabled = approve.disabled = false;
      }
    }

    reject.addEventListener("click", () => decide(false));
    approve.addEventListener("click", () => decide(true));
    const updateCountdown = () => {
      const seconds = Math.max(0, Math.ceil((Number(request.expiresAt) - Date.now()) / 1000));
      countdown.textContent = `等待确认 · ${seconds} 秒后超时`;
      if (seconds === 0) decide(false);
    };
    updateCountdown();
    timer = setInterval(updateCountdown, 1000);
  }

  function enqueue(event) {
    const request = event.detail || {};
    if (active?.request.approvalId === request.approvalId || queue.some(item => item.approvalId === request.approvalId)) return;
    queue.push(request);
    showNext();
  }
  window.addEventListener("tool-approval-required", enqueue);
  window.addEventListener("terminal-approval-required", enqueue);
  window.addEventListener("pagehide", closeCard, { once: true });
})();
