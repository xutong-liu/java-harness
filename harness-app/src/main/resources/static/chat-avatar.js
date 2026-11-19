// 聊天头像使用 SVG；AI 头像沿用页面已有的 Grok 几何数据。
export function renderMessageAvatar(role) {
  if (role === "user") {
    return '<svg class="message-avatar-icon user-avatar-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" aria-hidden="true"><circle cx="12" cy="8" r="3.3"/><path d="M5 21v-2a7 7 0 0 1 14 0v2"/></svg>';
  }
  const geometry = window.GROK_GEO;
  const shape = geometry?.shapes?.blob?.path || "M229 114a114 114 0 1 1-228 0 114 114 0 0 1 228 0Z";
  const eyes = geometry?.eyes?.[0];
  const eyeMarkup = eyes ? eyes.map(points => `<polygon points="${points.map(point => point.join(",")).join(" ")}"/>`).join("")
    : '<ellipse cx="137" cy="67" rx="11" ry="20"/><ellipse cx="185" cy="57" rx="9" ry="19"/>';
  return `<svg class="message-avatar-icon grok-avatar-icon" viewBox="-15 -15 259 259" aria-hidden="true"><path d="${shape}" fill="currentColor"/><g fill="var(--avatar-eye, #17213b)">${eyeMarkup}</g></svg>`;
}
