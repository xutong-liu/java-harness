// Follow streamed output only while the reader remains at the bottom.
export function createChatScrollFollower(getElement) {
  let element = null;
  let following = true;
  let lastTop = 0;
  let frame = null;
  let touchY = 0;

  function cancel() {
    if (frame !== null) window.cancelAnimationFrame(frame);
    frame = null;
  }

  function pause() {
    following = false;
    cancel();
  }

  function onScroll() {
    const top = element.scrollTop;
    // Ignore the scroll event produced by our own bottom adjustment.
    if (Math.abs(top - lastTop) < 1) return;
    const movedUp = top < lastTop;
    lastTop = top;
    following = !movedUp && element.scrollHeight - top - element.clientHeight <= 48;
    if (!following) cancel();
  }

  function onWheel(event) {
    if (event.deltaY < 0) pause();
  }

  function onTouchStart(event) {
    touchY = event.touches[0]?.clientY || 0;
    cancel();
  }

  function onTouchMove(event) {
    const nextY = event.touches[0]?.clientY ?? touchY;
    if (nextY > touchY) pause();
    touchY = nextY;
  }

  function schedule() {
    if (!following || !element || frame !== null) return;
    frame = window.requestAnimationFrame(() => {
      frame = null;
      if (!following) return;
      const selection = window.getSelection();
      if (selection && !selection.isCollapsed && element.contains(selection.anchorNode)) {
        pause();
        return;
      }
      // Each animation frame already advances the text; another scroll animation jitters.
      element.scrollTop = element.scrollHeight;
      lastTop = element.scrollTop;
    });
  }

  function mount() {
    element = getElement();
    if (!element) return;
    lastTop = element.scrollTop;
    element.addEventListener("scroll", onScroll, { passive: true });
    element.addEventListener("wheel", onWheel, { passive: true });
    element.addEventListener("touchstart", onTouchStart, { passive: true });
    element.addEventListener("touchmove", onTouchMove, { passive: true });
  }

  function reset() {
    cancel();
    following = true;
    lastTop = element?.scrollTop || 0;
  }

  function destroy() {
    cancel();
    element?.removeEventListener("scroll", onScroll);
    element?.removeEventListener("wheel", onWheel);
    element?.removeEventListener("touchstart", onTouchStart);
    element?.removeEventListener("touchmove", onTouchMove);
    element = null;
  }

  return { mount, schedule, reset, destroy };
}
