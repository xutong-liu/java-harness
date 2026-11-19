/* L3 — applyPose + nextGaze, idle/thinking only (others fall through default). */
(function (g) {
  const { rand, sign } = g.GROK_MATH;

  function applyPose(state, mt, dtState, now, ctx) {
    let lid = 1;
    let eyeBoost = 1;
    let spin = 0, tx = 0, ty = 0, squash = 1;

    switch (state) {
      case "idle":
        spin = 0 + Math.sin(mt * 0.5) * 1.5 + Math.sin(mt * 0.17) * 0.6;
        tx = Math.sin(mt * 0.27) * 1;
        ty = Math.sin(mt * 0.85) * 1.2;
        squash = 1 + Math.sin(mt * 0.85) * 0.007;
        break;
      case "thinking":
        spin = 0 - 9 + Math.sin(mt * 0.35) * 5;
        tx = Math.sin(mt * 0.3) * 5;
        ty = Math.sin(mt * 0.6) * 2.5;
        squash = 1;
        break;
      default:
        spin = 0;
        tx = 0;
        ty = 0;
        squash = 1;
        break;
    }
    return { spin, tx, ty, squash, lid, eyeBoost };
  }

  function nextGaze(state) {
    switch (state) {
      case "idle":
        return { x: 0, y: 0, hold: [2500, 5500] };
      case "thinking":
        return { x: sign() * rand(0.5, 1) * 15, y: -rand(0.4, 1) * 9, hold: [1500, 2800] };
      default:
        return { x: rand(-0.4, 0.4) * 15, y: rand(-0.3, 0.3) * 9, hold: [2500, 5000] };
    }
  }

  g.GROK_POSE = { applyPose, nextGaze };
})(window);
