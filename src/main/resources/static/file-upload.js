(() => {
  const accepted = ".txt,.md,.html,.htm,.csv,.tsv,.log,.toml,.ini,.conf,.py,.js,.ts,.kt,.sh,.sql,.java,.xml,.yml,.yaml,.json,.properties,.docx,.pdf";
  let input;

  function announceUpload(phase) {
    window.dispatchEvent(new CustomEvent("agent-switch:upload", { detail: { phase } }));
  }

  async function upload(file, row) {
    if (!file) return;
    const button = row.querySelector("[data-file-upload]");
    if (!button || button.disabled) return;
    const form = new FormData();
    form.append("file", file);
    const oldLabel = button.textContent;
    button.disabled = true;
    button.textContent = "上传中…";
    announceUpload("start");
    try {
      const response = await fetch("/api/files/upload", { method: "POST", body: form });
      const result = await response.json();
      if (!response.ok) throw new Error(result.error || `上传失败 (${response.status})`);
      const textarea = row.querySelector("textarea");
      textarea.value = `请使用 readFile 工具读取这个文件：${result.path}`;
      textarea.dispatchEvent(new Event("input", { bubbles: true }));
      textarea.focus();
      button.textContent = "已添加文件";
      announceUpload("success");
      window.setTimeout(() => { button.textContent = oldLabel; }, 1800);
    } catch (error) {
      window.alert(error.message || "文件上传失败");
      button.textContent = oldLabel;
      announceUpload("error");
    } finally {
      button.disabled = false;
      input.value = "";
    }
  }

  function install() {
    const row = document.querySelector(".composer .row");
    if (!row || row.querySelector("[data-file-upload]")) return;
    input = document.createElement("input");
    input.type = "file";
    input.accept = accepted;
    input.hidden = true;
    input.addEventListener("change", () => upload(input.files[0], row));
    const button = document.createElement("button");
    button.type = "button";
    button.dataset.fileUpload = "true";
    button.textContent = "添加文件";
    button.title = "选择或拖入文档，上传后由 readFile 工具读取";
    button.addEventListener("click", () => input.click());
    row.append(input, button);

    const textarea = row.querySelector("textarea");
    textarea.addEventListener("dragover", event => {
      if (event.dataTransfer.types.includes("Files")) event.preventDefault();
    });
    textarea.addEventListener("drop", event => {
      const file = event.dataTransfer.files[0];
      if (!file) return;
      event.preventDefault();
      upload(file, row);
    });
  }

  new MutationObserver(install).observe(document.getElementById("app"), {
    childList: true,
    subtree: true
  });
  install();
})();
