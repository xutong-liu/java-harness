(() => {
  "use strict";

  const accepted = ".txt,.md,.html,.htm,.csv,.tsv,.log,.toml,.ini,.conf,.py,.js,.ts,.kt,.sh,.sql,.java,.xml,.yml,.yaml,.json,.properties,.docx,.pdf";
  const extensions = accepted.split(",");
  let ui = null;
  let controller = null;
  let dragDepth = 0;
  let started = false;
  let observer = null;
  let folderDialog = null;

  function announceUpload(phase) {
    window.dispatchEvent(new CustomEvent("agent-switch:upload", { detail: { phase } }));
  }

  function sessionId() {
    return document.querySelector(".topbar .sub code")?.textContent.trim() || "";
  }

  function showStatus(target, message, isError = false) {
    target.status.hidden = false;
    target.status.textContent = message;
    target.status.dataset.kind = isError ? "error" : "info";
  }

  function normalizeFolderPath(value) {
    let path = value.trim();
    if ((path.startsWith('"') && path.endsWith('"')) ||
        (path.startsWith("'") && path.endsWith("'"))) {
      path = path.slice(1, -1).trim();
    }
    const absolute = /^[a-z]:[\\/]/i.test(path) ||
      /^\\\\[^\\/]+[\\/][^\\/]+/.test(path) || path.startsWith("/");
    if (!absolute || /[\u0000-\u001f]/.test(path)) {
      throw new Error("请粘贴完整文件夹路径，例如 D:\\项目\\文档");
    }
    return path;
  }

  function askFolderPaths(target, names, originalSession) {
    return new Promise(resolve => {
      const previousFocus = document.activeElement;
      const dialog = document.createElement("dialog");
      dialog.className = "folder-reference-dialog";
      dialog.setAttribute("aria-labelledby", "folder-reference-title");

      const form = document.createElement("form");
      const title = document.createElement("h2");
      title.id = "folder-reference-title";
      title.textContent = "引用文件夹";
      const description = document.createElement("p");
      description.textContent = "浏览器无法提供本机完整路径。请粘贴资源管理器地址栏中的文件夹地址；这里只添加路径，不上传文件夹内容。";
      form.append(title, description);

      const inputs = names.map((name, index) => {
        const label = document.createElement("label");
        const caption = document.createElement("span");
        caption.textContent = name ? `文件夹：${name}` : "文件夹完整路径";
        const input = document.createElement("input");
        input.type = "text";
        input.name = `folder-path-${index}`;
        input.placeholder = "例如 D:\\项目\\文档";
        input.required = true;
        input.autocomplete = "off";
        input.spellcheck = false;
        input.addEventListener("input", () => input.setCustomValidity(""));
        label.append(caption, input);
        form.append(label);
        return input;
      });

      const actions = document.createElement("div");
      actions.className = "folder-reference-actions";
      const cancel = document.createElement("button");
      cancel.type = "button";
      cancel.textContent = "取消";
      const confirm = document.createElement("button");
      confirm.type = "submit";
      confirm.className = "primary";
      confirm.textContent = "加入输入框";
      actions.append(cancel, confirm);
      form.append(actions);
      dialog.append(form);

      let settled = false;
      const request = { dialog, target, session: originalSession, cancel: () => finish(null) };
      function finish(paths) {
        if (settled) return;
        settled = true;
        if (dialog.open) dialog.close();
        dialog.remove();
        if (folderDialog === request) folderDialog = null;
        if (previousFocus?.isConnected) previousFocus.focus();
        resolve(paths);
      }

      cancel.addEventListener("click", () => finish(null));
      dialog.addEventListener("cancel", event => {
        event.preventDefault();
        finish(null);
      });
      dialog.addEventListener("close", () => finish(null));
      form.addEventListener("submit", event => {
        event.preventDefault();
        if (sessionId() !== originalSession || !target.row.isConnected) {
          finish(null);
          if (target.row.isConnected) showStatus(target, "会话已切换，请重新引用文件夹", true);
          return;
        }
        const paths = [];
        for (const input of inputs) {
          try {
            paths.push(normalizeFolderPath(input.value));
          } catch (error) {
            input.setCustomValidity(error.message);
            input.reportValidity();
            return;
          }
        }
        finish(paths);
      });

      folderDialog = request;
      document.body.append(dialog);
      try {
        dialog.showModal();
        inputs[0]?.focus();
      } catch (error) {
        finish(null);
        showStatus(target, "无法打开目录填写窗口，请直接将完整文件夹路径粘贴到聊天输入框", true);
      }
    });
  }

  async function referenceFolders(names) {
    if (!ui || !started) return false;
    const target = ui;
    if (controller) {
      showStatus(target, "正在上传文件，请等待本次上传完成");
      return false;
    }
    if (folderDialog) {
      folderDialog.dialog.querySelector("input")?.focus();
      return false;
    }

    const currentSession = sessionId();
    const paths = await askFolderPaths(target, names, currentSession);
    if (!paths || !started || !target.row.isConnected) return false;
    if (sessionId() !== currentSession) {
      showStatus(target, "会话已切换，请重新引用文件夹", true);
      return false;
    }
    const textarea = target.row.querySelector("textarea");
    if (!textarea) return false;
    const start = textarea.selectionStart ?? textarea.value.length;
    const end = textarea.selectionEnd ?? start;
    const before = textarea.value.slice(0, start);
    const after = textarea.value.slice(end);
    const reference = paths.map(path => `文件夹路径：${path}`).join("\n");
    const text = `${before && !before.endsWith("\n") ? "\n" : ""}${reference}${after.startsWith("\n") ? "" : "\n"}`;
    textarea.setRangeText(text, start, end, "end");
    textarea.dispatchEvent(new Event("input", { bubbles: true }));
    await Promise.resolve();
    textarea.focus();
    showStatus(target, `已加入 ${paths.length} 个文件夹路径，补充需求后点击发送`);
    return true;
  }

  async function submitReadRequest(target, files, originalSession, autoSubmit = true) {
    if (sessionId() !== originalSession) {
      throw new Error("会话已切换，已取消自动读取；请在当前会话重新添加文件");
    }
    const textarea = target.row.querySelector("textarea");
    if (!textarea || !target.row.isConnected) throw new Error("聊天输入框已关闭");
    const draft = textarea.value.trim();
    const fileList = files.map(file => ({ fileName: file.fileName, path: file.path }));
    const prompt = [
      draft,
      "本次上传的文件如下，fileName 为原文件名，path 为 readFile 工具应使用的路径：",
      JSON.stringify(fileList, null, 2),
      "请先分别调用 readFile 工具读取这些文件，再按我的要求处理。不要通过 searchKnowledge 代替读取，也不要将文件加入知识库。",
      draft ? "" : "读取后请简要概括文件内容。"
    ].filter(Boolean).join("\n\n");

    // Reuse the existing Vue input and send action, including its SSE lifecycle.
    textarea.value = prompt;
    textarea.dispatchEvent(new Event("input", { bubbles: true }));
    await Promise.resolve();
    if (!autoSubmit) {
      textarea.focus();
      return;
    }
    const sendButton = target.row.querySelector("button.primary");
    if (!sendButton || sendButton.disabled) {
      throw new Error("文件已上传，读取请求已放入输入框，请点击发送");
    }
    sendButton.click();
    textarea.focus();
  }

  async function uploadFiles(fileList, autoSubmit = true) {
    const files = Array.from(fileList || []);
    if (!files.length || !ui) return;
    const target = ui;
    if (controller) {
      showStatus(target, "正在上传文件，请等待本次上传完成");
      return;
    }
    const currentSession = sessionId();
    const batch = new AbortController();
    controller = batch;
    target.button.disabled = true;
    target.folderButton.disabled = true;
    target.button.textContent = "上传中…";
    showStatus(target, `准备上传 ${files.length} 个文件…`);
    announceUpload("start");
    try {
      const uploaded = [];
      const errors = [];
      for (const [index, file] of files.entries()) {
        if (sessionId() !== currentSession) {
          throw new Error("会话已切换，已取消自动读取；请在当前会话重新添加文件");
        }
        if (!extensions.some(extension => file.name.toLowerCase().endsWith(extension))) {
          errors.push(`${file.name}：不支持此文件类型`);
          continue;
        }
        if (file.size === 0) {
          errors.push(`${file.name}：文件为空`);
          continue;
        }
        showStatus(target, `正在上传 ${index + 1}/${files.length}：${file.name}`);
        const form = new FormData();
        form.append("file", file);
        try {
          const response = await fetch("/api/files/upload", {
            method: "POST", body: form, signal: batch.signal
          });
          const result = await response.json().catch(() => ({}));
          if (!response.ok) throw new Error(result.error || `上传失败 (${response.status})`);
          if (typeof result.path !== "string" || !result.path) {
            throw new Error("上传接口没有返回文件路径");
          }
          uploaded.push({ fileName: result.fileName || file.name, path: result.path });
        } catch (error) {
          if (batch.signal.aborted) throw error;
          errors.push(`${file.name}：${error.message || "上传失败"}`);
        }
      }
      if (!uploaded.length) throw new Error(errors.join("；") || "没有可读取的文件");
      await submitReadRequest(target, uploaded, currentSession, autoSubmit);
      const message = autoSubmit
        ? `已上传 ${uploaded.length} 个文件，readFile 读取请求已加入聊天发送队列`
        : `已上传 ${uploaded.length} 个文件，文件夹路径和读取请求已加入输入框，请点击发送`;
      showStatus(target, errors.length ? `${message}；${errors.join("；")}` : message, errors.length > 0);
      announceUpload(errors.length ? "error" : "success");
    } catch (error) {
      if (batch.signal.aborted) {
        if (started && target.row.isConnected) showStatus(target, "文件上传已取消", true);
      } else {
        showStatus(target, error.message || "文件上传失败", true);
      }
      announceUpload("error");
    } finally {
      target.button.disabled = false;
      target.folderButton.disabled = false;
      target.button.textContent = "添加文件";
      target.input.value = "";
      if (controller === batch) controller = null;
    }
  }

  function install() {
    const row = document.querySelector(".composer .row");
    if (folderDialog && (folderDialog.session !== sessionId() || folderDialog.target.row !== row)) {
      folderDialog.cancel();
    }
    if (ui?.row === row) return;
    controller?.abort();
    if (ui) {
      ui.input.remove();
      ui.button.remove();
      ui.folderButton.remove();
      ui.status.remove();
    }
    if (!row) {
      ui = null;
      return;
    }
    const input = document.createElement("input");
    input.type = "file";
    input.accept = accepted;
    input.multiple = true;
    input.hidden = true;
    input.addEventListener("change", () => uploadFiles(input.files));
    const button = document.createElement("button");
    button.type = "button";
    button.dataset.fileUpload = "true";
    button.textContent = "添加文件";
    button.title = "选择文件，或拖入页面；上传后自动提交 readFile 读取请求";
    button.addEventListener("click", () => input.click());
    const folderButton = document.createElement("button");
    folderButton.type = "button";
    folderButton.dataset.folderReference = "true";
    folderButton.textContent = "引用文件夹";
    folderButton.title = "填写本机完整文件夹路径，加入聊天输入框";
    folderButton.addEventListener("click", () => {
      void referenceFolders([""]).catch(error => {
        if (ui) showStatus(ui, error.message || "引用文件夹失败", true);
      });
    });
    row.append(input, button, folderButton);

    const status = document.createElement("div");
    status.className = "file-upload-status";
    status.setAttribute("role", "status");
    status.setAttribute("aria-live", "polite");
    status.hidden = true;
    row.before(status);
    ui = { row, input, button, folderButton, status };
  }

  function isFileDrag(event) {
    return Array.from(event.dataTransfer?.types || []).includes("Files");
  }

  function clearDrag() {
    dragDepth = 0;
    document.querySelector(".chat")?.classList.remove("file-drop-active");
  }

  function onDragEnter(event) {
    if (!isFileDrag(event) || !ui) return;
    event.preventDefault();
    dragDepth++;
    document.querySelector(".chat")?.classList.add("file-drop-active");
  }

  function onDragOver(event) {
    if (!isFileDrag(event)) return;
    event.preventDefault();
    if (ui) event.dataTransfer.dropEffect = "copy";
  }

  function onDragLeave() {
    if (dragDepth > 0 && --dragDepth === 0) clearDrag();
  }

  function onDrop(event) {
    if (!isFileDrag(event) && !event.dataTransfer?.files.length) return;
    event.preventDefault();
    clearDrag();
    if (folderDialog) {
      folderDialog.dialog.querySelector("input")?.focus();
      return;
    }

    // Entries must be captured during drop; fullPath is relative to the dropped
    // virtual filesystem and must never be treated as the native absolute path.
    const directories = [];
    const files = [];
    const items = Array.from(event.dataTransfer?.items || []).filter(item => item.kind === "file");
    for (const item of items) {
      let entry = null;
      try {
        const getEntry = item.getAsEntry || item.webkitGetAsEntry;
        entry = getEntry?.call(item);
      } catch (_) {
        // Fall back to the file API when entry enumeration is unavailable.
      }
      if (entry?.isDirectory) {
        directories.push(entry.name);
      } else {
        const file = item.getAsFile();
        if (file) files.push(file);
      }
    }
    if (!items.length) files.push(...Array.from(event.dataTransfer?.files || []));

    if (directories.length) {
      void referenceFolders(directories).then(added => {
        // Folder references stay in the draft even when files were dropped
        // alongside them; only the explicitly dropped files are uploaded.
        if (added && files.length) return uploadFiles(files, false);
      }).catch(error => {
        if (ui) showStatus(ui, error.message || "引用文件夹失败", true);
      });
    } else {
      uploadFiles(files);
    }
  }

  function start() {
    if (started) return;
    started = true;
    document.addEventListener("dragenter", onDragEnter);
    document.addEventListener("dragover", onDragOver);
    document.addEventListener("dragleave", onDragLeave);
    document.addEventListener("drop", onDrop);
    window.addEventListener("blur", clearDrag);
    observer = new MutationObserver(install);
    observer.observe(document.getElementById("app"), { childList: true, subtree: true });
    install();
  }

  window.addEventListener("pagehide", () => {
    started = false;
    folderDialog?.cancel();
    controller?.abort();
    observer?.disconnect();
    document.removeEventListener("dragenter", onDragEnter);
    document.removeEventListener("dragover", onDragOver);
    document.removeEventListener("dragleave", onDragLeave);
    document.removeEventListener("drop", onDrop);
    window.removeEventListener("blur", clearDrag);
    clearDrag();
  });
  window.addEventListener("pageshow", start);
  start();
})();
