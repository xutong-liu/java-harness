// Display incoming reasoning and answer chunks progressively without delaying SSE events.
export function createTextAnimator() {
  const motion = window.matchMedia("(prefers-reduced-motion: reduce)");
  const active = new Set();
  const finishing = new Set();
  let fields = new WeakMap();
  let frame = null;
  let lastTime = 0;
  let destroyed = false;

  function settle() {
    for (const message of finishing) {
      if (![...active].some(state => state.message === message)) {
        message.streaming = false;
        finishing.delete(message);
      }
    }
  }

  function paint(state, count) {
    const end = Math.min(state.position + count, state.characters.length);
    state.visible += state.characters.slice(state.position, end).join("");
    state.position = end;
    state.write(state.visible);
    if (end === state.characters.length) {
      active.delete(state);
      state.characters = [];
      state.position = 0;
      state.credit = 0;
    }
  }

  function tick(now) {
    frame = null;
    const elapsed = Math.min((now - lastTime) / 1000, 0.05);
    lastTime = now;
    for (const state of active) {
      const remaining = state.characters.length - state.position;
      // Normal chunks reveal a few characters per frame; large bursts catch up faster.
      let speed = Math.max(90, remaining / 0.6);
      if (state.deadline) {
        speed = Math.max(speed, remaining / Math.max((state.deadline - now) / 1000, 0.016));
      }
      state.credit += speed * elapsed;
      const count = Math.floor(state.credit);
      if (count > 0) {
        state.credit -= count;
        paint(state, count);
      }
    }
    settle();
    schedule();
  }

  function schedule() {
    if (!destroyed && active.size && frame === null) {
      lastTime = performance.now();
      frame = window.requestAnimationFrame(tick);
    }
  }

  function append(message, field, text) {
    if (destroyed || typeof text !== "string" || !text) return;
    let entries = fields.get(message);
    if (!entries) fields.set(message, entries = new Map());
    let state = entries.get(field);
    if (!state) {
      state = {
        message, visible: message[field] || "", characters: [], position: 0,
        credit: 0, deadline: 0, write: value => { message[field] = value; }
      };
      entries.set(field, state);
    }
    // Iterate code points so a surrogate pair (such as an emoji) is never split.
    for (const character of text) state.characters.push(character);
    active.add(state);
    if (motion.matches || document.hidden) {
      paint(state, state.characters.length - state.position);
      settle();
    } else {
      schedule();
    }
  }

  function replace(message, field, text) {
    const entries = fields.get(message);
    const previous = entries?.get(field);
    if (previous) active.delete(previous);
    entries?.delete(field);
    message[field] = "";
    append(message, field, text);
  }

  function beforeTool(message) {
    const entries = fields.get(message);
    const state = entries?.get("text");
    if (!message.text && !state) return;
    const transitions = message.transitions || (message.transitions = []);
    const index = transitions.length;
    transitions.push(message.text || "");
    // Pending characters belong to the old transition, never to the next answer.
    if (state) {
      state.write = value => { transitions[index] = value; };
      entries.delete("text");
    }
    message.text = "";
  }

  function finish(message, answer) {
    if (!message.text && !fields.get(message)?.has("text") && answer) {
      append(message, "text", answer);
    }
    message.pending = false;
    const deadline = performance.now() + 300;
    let pending = false;
    for (const state of active) {
      if (state.message === message) {
        state.deadline = deadline;
        pending = true;
      }
    }
    message.streaming = pending;
    if (pending) finishing.add(message);
  }

  function flush() {
    if (frame !== null) window.cancelAnimationFrame(frame);
    frame = null;
    for (const state of active) paint(state, state.characters.length - state.position);
    settle();
  }

  function clear() {
    if (frame !== null) window.cancelAnimationFrame(frame);
    frame = null;
    active.clear();
    finishing.clear();
    fields = new WeakMap();
  }

  function onVisibility() {
    if (document.hidden) flush();
  }

  function onMotion() {
    if (motion.matches) flush();
  }

  function destroy() {
    clear();
    destroyed = true;
    document.removeEventListener("visibilitychange", onVisibility);
    motion.removeEventListener("change", onMotion);
    window.removeEventListener("pagehide", flush);
  }

  document.addEventListener("visibilitychange", onVisibility);
  motion.addEventListener("change", onMotion);
  window.addEventListener("pagehide", flush);
  return { append, replace, beforeTool, finish, clear, destroy };
}
