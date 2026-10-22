import { Marked } from "/vendor/marked/marked.esm.js";
import DOMPurify from "/vendor/dompurify/purify.es.mjs";

function escapeHtml(text) {
  return text.replace(/[&<>"']/g, character => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  })[character]);
}

const markdown = new Marked({
  gfm: true,
  breaks: true,
  async: false,
  renderer: {
    // A returned HTML document is text to display, never a page to execute.
    html({ text }) { return escapeHtml(text); }
  }
});

DOMPurify.addHook("afterSanitizeAttributes", node => {
  if (node.tagName === "A" && node.hasAttribute("href")) {
    node.setAttribute("target", "_blank");
    node.setAttribute("rel", "noopener noreferrer");
  }
  if (node.tagName === "IMG") {
    node.setAttribute("loading", "lazy");
    node.setAttribute("referrerpolicy", "no-referrer");
  }
});

export function renderChatMarkdown(text) {
  if (typeof text !== "string" || !text) return "";
  try {
    return DOMPurify.sanitize(markdown.parse(text), {
      ALLOWED_TAGS: [
        "p", "br", "strong", "em", "del", "h1", "h2", "h3", "h4", "h5", "h6",
        "ul", "ol", "li", "blockquote", "pre", "code", "hr", "a", "img",
        "table", "thead", "tbody", "tr", "th", "td", "input"
      ],
      ALLOWED_ATTR: ["href", "title", "src", "alt", "class", "align", "start", "type", "checked", "disabled"],
      ALLOW_DATA_ATTR: false,
      ALLOW_ARIA_ATTR: false
    });
  } catch {
    // Incomplete streamed Markdown must never interrupt chat rendering.
    return `<pre>${escapeHtml(text)}</pre>`;
  }
}
