/* L4 — state tables for the 8 retained states. Trimmed from Grok Bot v0.18.0 study. */
(function (g) {
  const STATES = [
    "idle", "thinking", "orbit", "radar", "progress", "loading", "uploading", "alerting",
  ];

  const EYE_PLAYLIST = {
    idle: [0, 8], thinking: [8, 16, 14, 17, 5], orbit: [0, 8], radar: [0, 8],
    progress: [0, 8], loading: [0, 8], uploading: [15, 9, 8], alerting: [3, 21],
  };

  const EYE_HOLD_MS = {
    idle: [9000, 16000], thinking: [2000, 3600], orbit: [4000, 8000],
    radar: [4000, 8000], progress: [4000, 8000], loading: [6000, 10000],
    uploading: [4000, 8000], alerting: [2000, 3600],
  };

  const BLINK_MS = {
    idle: [6000, 14000], thinking: [3500, 7000], orbit: null, radar: null,
    progress: null, loading: null, uploading: null, alerting: null,
  };

  const SPRINGS = {
    spin: [5, 0.9],
    x: [3.5, 1],
    y: [4, 1],
    squash: [10, 0.8],
    blink: [26, 1],
    eyeScale: [9, 0.85],
    gazeX: [13, 1],
    gazeY: [13, 1],
    overlay: [14, 1],
    overlayMix: [11, 1],
    overlayTurn: [14, 1],
  };

  const FACE_TUNE = { size: 0.86, gap: 1.18, height: 1, eyeWidth: 0.96, eyeHeight: 0.92 };
  const POSE = { turn: 17, tilt: -14, roll: 29, scale: 1 };
  const POSE_HOME = { turn: 33, tilt: -19, roll: 38 };
  const UNIFORM_EYES = true;
  const WINK_STATES = new Set(["idle"]);

  const SHAPE_ZOOM = { blob: 0.92 };
  const VIEW_SCALE = 259 / 229;
  const shapeZoom = (name) => SHAPE_ZOOM[name] ?? 1;
  const poseScale = (name) => shapeZoom(name) * VIEW_SCALE;
  const shapeEyeScale = (name) => SHAPE_ZOOM.blob / shapeZoom(name);

  const VIEW = { minX: -15, minY: -15, width: 259, height: 259 };
  const VIEW_HALF = VIEW.width / 2;
  const VIEW_MID = VIEW.minX + VIEW_HALF;

  const OVERLAY_ZOOM = {
    dots: 1.5, orbit: 1.14, radar: 1.14, progress: 1.32,
    dock: 1.3, whirl: 1.45, bang: 1.28,
  };
  const overlayViewZoom = (kind, scale) => (kind == null ? 1 : Math.max(OVERLAY_ZOOM[kind] / Math.max(scale, 1), 1));

  const EYE_BG = "var(--sand-bg-base, var(--disk, #f3efe6))";

  g.GROK_TABLES = {
    STATES, EYE_PLAYLIST, EYE_HOLD_MS, BLINK_MS, SPRINGS,
    FACE_TUNE, POSE, POSE_HOME, UNIFORM_EYES, WINK_STATES,
    SHAPE_ZOOM, VIEW_SCALE, shapeZoom, poseScale, shapeEyeScale,
    VIEW, VIEW_HALF, VIEW_MID, OVERLAY_ZOOM, overlayViewZoom,
    EYE_BG,
  };
})(window);
