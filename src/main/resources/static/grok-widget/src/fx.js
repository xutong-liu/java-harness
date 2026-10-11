/* L3 — overlay glyphs + particle ribbons. Symbols: E_t I_t za/$a/Ms/oi/_r/ua/No/Eo/Ho/hl/cd/Bt. */
(function (global) {
  const NS = "http://www.w3.org/2000/svg";
  const Re0 = 114.2705;
  const STAR_COLOR = "#f4c34e";
  const PALETTE = ["#f9705c", "#5b95f0", "#3fbe86", "#f5b13f", "#9a72ee", "#35c3bd"];
  const STAR = (() => {
    const n = [];
    for (let e = 0; e < 10; e++) {
      const t = -Math.PI / 2 + (e * Math.PI) / 5;
      const s = e % 2 === 0 ? 1 : 0.42;
      n.push(`${(Math.cos(t) * s).toFixed(3)} ${(Math.sin(t) * s).toFixed(3)}`);
    }
    return "M" + n.join("L") + "Z";
  })();

  const MAP = {
    thinking: "dots",
    orbit: "orbit",
    radar: "radar",
    progress: "progress",
    uploading: "dock",
    loading: "whirl",
    alerting: "bang",
  };
  const CYCLE = new Set(["progress"]);
  const CYCLE_ON = { progress: 2500 };
  const CYCLE_OFF = 1500;
  const SCALE = {
    dots: 1.5, orbit: 1.14, radar: 1.14, progress: 1.32,
    dock: 1.3, whirl: 1.45, bang: 1.28,
  };
  const RADIUS = {
    dots: 22, orbit: 19, radar: 19, progress: 19,
    dock: 20, whirl: 15, bang: 13,
  };
  const P_BLEND = 0.62;
  const DOT_R = 22;
  const DOT_GAP = 62;
  const POP0 = 0.84;
  const POP1 = 0.22;

  const clamp = (n, a, b) => Math.min(b, Math.max(a, n));
  const rand = (a, b) => a + Math.random() * (b - a);
  const Rc = (n) => 1 - Math.pow(1 - n, 3);
  const y1e = (n) => 1 + 2.70158 * Math.pow(n - 1, 3) + 1.70158 * Math.pow(n - 1, 2);
  const K2 = (n) => (n < 0.5 ? 4 * n * n * n : 1 - Math.pow(-2 * n + 2, 3) / 2);

  function el(tag, attrs) {
    const n = document.createElementNS(NS, tag);
    if (attrs) for (const k in attrs) n.setAttribute(k, attrs[k]);
    return n;
  }

  function closedSpline(pts) {
    const e = pts.length;
    let t = `M${pts[0][0].toFixed(2)} ${pts[0][1].toFixed(2)}`;
    for (let s = 0; s < e; s++) {
      const r = pts[(s - 1 + e) % e], i = pts[s], o = pts[(s + 1) % e], l = pts[(s + 2) % e];
      t += `C${(i[0] + (o[0] - r[0]) / 6).toFixed(2)} ${(i[1] + (o[1] - r[1]) / 6).toFixed(2)} ${(o[0] - (l[0] - i[0]) / 6).toFixed(2)} ${(o[1] - (l[1] - i[1]) / 6).toFixed(2)} ${o[0].toFixed(2)} ${o[1].toFixed(2)}`;
    }
    return t + "Z";
  }

  function circleRing(R, n = 96) {
    return Array.from({ length: n }, (_, e) => {
      const t = (e / n) * Math.PI * 2;
      return [R + Math.cos(t) * R, R + Math.sin(t) * R];
    });
  }

  function flattenPath(d, step = 4) {
    const t = d.match(/[MLCQZmlcqz]|-?\d*\.?\d+(?:e[-+]?\d+)?/g) ?? [];
    const s = [];
    let r = 0, i = "", o = 0, l = 0, c = 0, u = 0;
    const rd = () => parseFloat(t[r++]);
    const m = (f, h) => {
      const y = Math.max(2, Math.ceil(h / step));
      for (let k = 1; k <= y; k++) s.push(f(k / y));
    };
    while (r < t.length) {
      if (/[a-z]/i.test(t[r])) i = t[r++].toUpperCase();
      if (i === "Z") {
        if (Math.hypot(c - o, u - l) > 0.01) m((f) => [o + (c - o) * f, l + (u - l) * f], Math.hypot(c - o, u - l));
        o = c; l = u; continue;
      }
      if (r >= t.length) break;
      if (i === "M") { o = rd(); l = rd(); c = o; u = l; s.push([o, l]); i = "L"; }
      else if (i === "L") { const f = rd(), h = rd(); m((y) => [o + (f - o) * y, l + (h - l) * y], Math.hypot(f - o, h - l)); o = f; l = h; }
      else if (i === "C") {
        const f = rd(), h = rd(), y = rd(), k = rd(), v = rd(), b = rd(), x = o, N = l;
        m((E) => {
          const A = 1 - E;
          return [A * A * A * x + 3 * A * A * E * f + 3 * A * E * E * y + E * E * E * v, A * A * A * N + 3 * A * A * E * h + 3 * A * E * E * k + E * E * E * b];
        }, Math.hypot(f - o, h - l) + Math.hypot(y - f, k - h) + Math.hypot(v - y, b - k));
        o = v; l = b;
      } else r++;
    }
    return s;
  }

  function polarRing(pts, R, n = 96) {
    return Array.from({ length: n }, (_, t) => {
      const s = (t / n) * Math.PI * 2, r = Math.cos(s), i = Math.sin(s);
      let o = 0;
      for (let l = 0; l < pts.length; l++) {
        const c = pts[l], u = pts[(l + 1) % pts.length];
        const d = c[0] - R, m = c[1] - R, f = u[0] - R, h = u[1] - R;
        const y = (f - d) * i - (h - m) * r;
        if (Math.abs(y) < 1e-9) continue;
        const k = (d * i - m * r) / -y;
        if (k < 0 || k > 1) continue;
        const v = (d + (f - d) * k) * r + (m + (h - m) * k) * i;
        if (v > o) o = v;
      }
      return [R + r * o, R + i * o];
    });
  }

  function lerpRing(a, b, t) {
    return a.map((p, i) => [p[0] + (b[i][0] - p[0]) * t, p[1] + (b[i][1] - p[1]) * t]);
  }

  function spanHalf(ring, y, R) {
    let left = -Infinity, right = Infinity;
    for (let i = 0; i < ring.length; i++) {
      const a = ring[i], b = ring[(i + 1) % ring.length];
      if (a[1] <= y === b[1] <= y) continue;
      const x = a[0] + (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1]);
      if (x <= R) {
        if (x > left) left = x;
      } else if (x < right) right = x;
    }
    return [Number.isFinite(left) ? left : R, Number.isFinite(right) ? right : R];
  }

  function taper(n, e, t, R) {
    const s = n / 2, r = e / 2, i = R - t / 2, o = R + t / 2;
    return `M${R - s} ${i + s}A${s} ${s} 0 0 1 ${R + s} ${i + s}L${R + r} ${o - r}A${r} ${r} 0 0 1 ${R - r} ${o - r}Z`;
  }

  const ringCache = new Map();
  function shapeRing(path, R) {
    let r = ringCache.get(path);
    if (!r) {
      r = polarRing(flattenPath(path), R);
      ringCache.set(path, r);
    }
    return r;
  }

  function createParticles({ back, front, idPrefix, getRadius }) {
    const reduce = typeof matchMedia === "function" && matchMedia("(prefers-reduced-motion: reduce)").matches;
    const scale = () => getRadius() / Re0;
    let spin = 0, sizeScale = 1, wide = false, sustain = false, last = -1;
    let parts = [];

    let planes = [], hue0 = 0, beltN = 4, spawnQ = [];
    let prevSpin = 0, spinVel = 0, seeding = false, cooling = false, trailId = 0;
    const THRESH = 0.9, HARD = 5;
    const makePlanes = (W = 1) => {
      const H = rand(-0.85, 0.85);
      planes = [];
      for (let G = 0; G < W; G++) planes.push({ tilt: rand(0.16, 0.5), roll: H + (G * Math.PI) / W + rand(-0.12, 0.12) });
      beltN = W > 1 ? W * 3 : Math.round(rand(3, 5));
      hue0 = rand(0, 360);
    };
    const spawnBelt = (lam, dir, i) => {
      if (parts.length > 110) return;
      if (!planes.length) makePlanes();
      const Y = planes[i % planes.length];
      const R = global.GROK_GEO.Re;
      parts.push({
        x: R, y: R, vx: 0, vy: 0, ret: 0, life: 0, max: 9,
        r: (beltN <= 3 ? rand(8, 10.5) : beltN === 4 ? rand(6.6, 8.6) : rand(5.6, 7.4)),
        rot: rand(0, 360), vr: rand(-240, 240), color: PALETTE[(Math.random() * PALETTE.length) | 0],
        hue: hue0 + (i * 360) / Math.max(beltN, 1) + rand(-14, 14),
        hueSpan: rand(45, 95) * (Math.random() < 0.5 ? 1 : -1),
        hueVel: rand(18, 42) * (Math.random() < 0.5 ? 1 : -1),
        orbit: {
          lam, lamVel: dir * rand(0.5, 1.1), tilt: Y.tilt + rand(-0.04, 0.04), roll: Y.roll + rand(-0.05, 0.05),
          rad: scale() * 116 + ((i / planes.length) | 0) * (38 / Math.max(Math.ceil(beltN / planes.length) - 1, 1)) + rand(-1.5, 1.5),
          radVel: rand(0, 2.5), follow: rand(0.74, 0.94), carry: 0, arc: rand(2.2, 3.4),
        },
        hist: [], el: null, trailEl: null, trailFrontEl: null, gradEl: null, stops: null,
      });
    };
    const project = (W, H) => {
      const G = W.rad * Math.sin(H), Y = -W.rad * Math.cos(H) * Math.sin(W.tilt);
      const U = Math.cos(W.roll), ee = Math.sin(W.roll);
      const R = global.GROK_GEO.Re;
      return { x: R + G * U - Y * ee, y: R + G * ee + Y * U };
    };
    const depth = (W, H) => Math.cos(H) * Math.cos(W.tilt);
    const q = (W) => Math.round(W * 10) / 10;
    const ribbon = (W, H) => {
      const G = W.length;
      let Y = 0;
      for (let le = 1; le < G; le++) Y += Math.hypot(W[le].x - W[le - 1].x, W[le].y - W[le - 1].y);
      const U = Math.min(H, Y * 0.34), ee = [], te = [];
      for (let le = 0; le < G; le++) {
        const Q = W[le > 0 ? le - 1 : 0], ae = W[le < G - 1 ? le + 1 : G - 1];
        let ce = ae.x - Q.x, xe = ae.y - Q.y;
        const Se = Math.hypot(ce, xe) || 1;
        ce /= Se; xe /= Se;
        const fe = (U * (0.5 + 0.5 * (le / (G - 1)))) / 2;
        ee.push(-xe * fe); te.push(ce * fe);
      }
      const arc = (le) => `A${q(Math.max(Math.hypot(ee[le], te[le]), 0.2))} ${q(Math.max(Math.hypot(ee[le], te[le]), 0.2))} 0 0 0 `;
      const band = (le, Q) => {
        let ae = "";
        for (let ce = le; ce <= Q; ce++) ae += `${ce === le ? "M" : "L"}${q(W[ce].x + ee[ce])} ${q(W[ce].y + te[ce])}`;
        ae += Q === G - 1 ? arc(Q) : "L";
        for (let ce = Q; ce >= le; ce--) ae += `${ce === Q ? "" : "L"}${q(W[ce].x - ee[ce])} ${q(W[ce].y - te[ce])}`;
        if (le === 0) ae += `${arc(0)}${q(W[0].x + ee[0])} ${q(W[0].y + te[0])}`;
        return ae + "Z";
      };
      if (Y < 2) return { front: "", back: "" };
      let Z = "", X = "", se = 0;
      while (se < G) {
        const le = W[se].z >= 0;
        let Q = se;
        while (Q + 1 < G && W[Q + 1].z >= 0 === le) Q++;
        const ae = Math.max(se - 1, 0), ce = Math.min(Q + 1, G - 1);
        if (ce > ae) { const xe = band(ae, ce); le ? (Z += xe) : (X += xe); }
        se = Q + 1;
      }
      return { front: Z, back: X };
    };

    const tickVel = (dt) => {
      let H = spin - prevSpin;
      if (!isFinite(H) || Math.abs(H) > 1.2) H = 0;
      prevSpin = spin;
      const was = Math.abs(spinVel) >= THRESH;
      spinVel = dt > 0 ? H / dt : 0;
      const nowFast = Math.abs(spinVel) >= THRESH;
      if (!was && nowFast) { makePlanes(wide ? 3 : 1); seeding = false; cooling = false; }
      if (was && !nowFast) { spawnQ.length = 0; cooling = false; }
    };
    const seedBelts = (now) => {
      if (reduce || !back) return;
      const H = Math.abs(spinVel);
      const live = parts.some((U) => U.orbit != null && U.ret < 1);
      if (sustain && seeding && spawnQ.length === 0 && H >= THRESH && !live) { seeding = false; cooling = true; }
      if (!seeding && (H >= HARD || (sustain && cooling && H >= THRESH))) {
        seeding = true; cooling = false; spawnQ = [];
        for (let U = 0; U < beltN; U++) spawnQ.push({ at: now + U * rand(55, 105), i: U });
      }
      while (spawnQ.length && now >= spawnQ[0].at) {
        const U = spawnQ.shift();
        spawnBelt(spin - rand(0, 0.18), Math.sign(spinVel) || 1, U.i);
      }
    };
    const step = (dt, realDt) => {
      if (!back || !parts.length) return;
      const spinning = Math.abs(spinVel) >= THRESH;
      const keep = [];
      const R = global.GROK_GEO.Re;
      for (const j of parts) {
        j.life += j.life > 0 ? realDt : dt;
        const Z = clamp(j.life / j.max, 0, 1);
        if (j.orbit) {
          const ce = !spinning || Z > 0.55;
          j.ret = clamp(j.ret + (ce ? realDt / 0.5 : -realDt / 0.35), 0, 1);
          if (j.ret >= 1) { j.trailEl?.remove(); j.trailFrontEl?.remove(); j.gradEl?.remove(); continue; }
        } else if (j.life >= j.max) { j.el?.remove(); continue; }
        const X = j.orbit ? Math.min(1, j.life / 0.26) : Z < 0.1 ? Z / 0.1 : Math.pow(1 - (Z - 0.1) / 0.9, 1.7);
        if (j.orbit) {
          const ce = j.orbit;
          if (spinning) {
            ce.carry = spinVel * ce.follow;
            ce.lam += spinVel * dt * ce.follow + ce.lamVel * dt;
            ce.rad += ce.radVel * dt;
          } else {
            ce.lam += (ce.carry + ce.lamVel) * dt;
            ce.carry *= Math.exp(-2.6 * dt);
            ce.lamVel *= Math.exp(-2.6 * dt);
            ce.rad += ce.radVel * dt;
          }
          const xe = project(ce, ce.lam);
          j.x = xe.x; j.y = xe.y;
          const Se = depth(ce, ce.lam);
          const fe = 0.72 + 0.28 * clamp(Se, 0, 1);
          const ke = Math.min(j.life / 0.34, 1);
          const be = ke * ke * (3 - 2 * ke);
          const Ne = Math.max(j.r * fe * 1.7 * sizeScale * be * (1 - 0.72 * j.ret * j.ret), 0.5);
          if (!j.trailEl) {
            const de = el("path", { "data-trail": "", stroke: "none" });
            const Te = el("linearGradient", { id: `${idPrefix}t${trailId++}`, gradientUnits: "userSpaceOnUse" });
            j.stops = [];
            for (let Ie = 0; Ie < 5; Ie++) {
              const qe = el("stop", { offset: (Ie / 4).toFixed(3) });
              Te.appendChild(qe); j.stops.push(qe);
            }
            back.appendChild(Te); j.gradEl = Te;
            de.setAttribute("fill", `url(#${Te.id})`);
            back.appendChild(de); j.trailEl = de;
            const Ce = el("path", { "data-trail": "", stroke: "none", fill: de.getAttribute("fill") });
            front?.appendChild(Ce); j.trailFrontEl = Ce;
          }
          const Ae = j.hist;
          const oe = Ae.length ? Ae[Ae.length - 1].l : ce.lam;
          const ve = ce.lam - oe;
          const ge = Math.min(Math.ceil(Math.abs(ve) / 0.09), 24);
          for (let de = 1; de <= ge; de++) {
            const Te = oe + (ve * de) / ge, Je = project(ce, Te);
            Ae.push({ x: Je.x, y: Je.y, l: Te, z: depth(ce, Te) });
          }
          if (!Ae.length) Ae.push({ x: j.x, y: j.y, l: ce.lam, z: Se });
          const ye = ce.arc * (1 - j.ret * j.ret * (3 - 2 * j.ret));
          while (Ae.length > 2 && Math.abs(ce.lam - Ae[0].l) > ye) Ae.shift();
          const ue = Math.abs(ce.lam - Ae[0].l) - ye;
          if (Ae.length >= 2 && ue > 0) {
            const de = Ae[0].l + Math.sign(ce.lam - Ae[0].l) * ue, Te = project(ce, de);
            Ae[0] = { x: Te.x, y: Te.y, l: de, z: depth(ce, de) };
          }
          if (Ae.length > 48) Ae.splice(0, Ae.length - 48);
          if (Ae.length >= 2) {
            const { front: de, back: Te } = ribbon(Ae, Ne);
            const Je = X.toFixed(3);
            j.trailEl.setAttribute("d", Te); j.trailEl.setAttribute("opacity", Je);
            j.trailFrontEl?.setAttribute("d", de); j.trailFrontEl?.setAttribute("opacity", Je);
            if (j.stops) {
              const qe = (j.hue ?? 0) + (j.hueVel ?? 0) * j.life;
              for (let we = 0; we < j.stops.length; we++) {
                const Pe = we / (j.stops.length - 1), je = qe + Pe * (j.hueSpan ?? 120);
                j.stops[we].setAttribute("stop-color", `hsl(${(((je % 360) + 360) % 360).toFixed(0)} 56% ${(56 + 11 * Pe).toFixed(0)}%)`);
              }
            }
            const Ce = Ae[0], Ie = Ae[Ae.length - 1];
            j.gradEl?.setAttribute("x1", Ce.x.toFixed(1));
            j.gradEl?.setAttribute("y1", Ce.y.toFixed(1));
            j.gradEl?.setAttribute("x2", Ie.x.toFixed(1));
            j.gradEl?.setAttribute("y2", Ie.y.toFixed(1));
          } else {
            j.trailEl.setAttribute("opacity", "0");
            j.trailFrontEl?.setAttribute("opacity", "0");
          }
          keep.push(j);
          continue;
        }
        j.x += j.vx * dt; j.y += j.vy * dt;
        const se = Math.pow(0.94, dt * 60);
        j.vx *= se; j.vy = j.vy * se + 40 * dt;
        const le = j.life / j.max;
        const Q = le < 0.1 ? le / 0.1 : Math.pow(1 - (le - 0.1) / 0.9, 1.7);
        const ae = Math.max(j.r * (1 - le * 0.4), 0.5);
        if (!j.el) {
          const ce = el(j.star ? "path" : j.round ? "circle" : "rect");
          if (j.star) ce.setAttribute("d", STAR);
          ce.setAttribute("fill", j.color);
          back.appendChild(ce); j.el = ce;
        }
        j.el.setAttribute("opacity", Q.toFixed(3));
        if (j.star) {
          j.rot += j.vr * dt;
          j.el.setAttribute("transform", `translate(${j.x.toFixed(1)} ${j.y.toFixed(1)}) rotate(${j.rot.toFixed(1)}) scale(${ae.toFixed(2)})`);
        } else if (j.round) {
          j.el.setAttribute("cx", j.x.toFixed(1)); j.el.setAttribute("cy", j.y.toFixed(1)); j.el.setAttribute("r", ae.toFixed(2));
        } else {
          const ce = Math.hypot(j.vx, j.vy);
          const xe = Math.max(ae * 2, Math.min(ce * 0.05, 30)), Se = ae * 1.5;
          const fe = (Math.atan2(j.vy, j.vx) * 180) / Math.PI;
          j.el.setAttribute("width", xe.toFixed(1)); j.el.setAttribute("height", Se.toFixed(1));
          j.el.setAttribute("rx", (Se / 2).toFixed(2));
          j.el.setAttribute("x", (j.x - xe / 2).toFixed(1)); j.el.setAttribute("y", (j.y - Se / 2).toFixed(1));
          j.el.setAttribute("transform", `rotate(${fe.toFixed(1)} ${j.x.toFixed(1)} ${j.y.toFixed(1)})`);
        }
        keep.push(j);
      }
      parts = keep;
    };

    return {
      clear() {
        for (const W of parts) { W.el?.remove(); W.trailEl?.remove(); W.trailFrontEl?.remove(); W.gradEl?.remove(); }
        parts = []; spawnQ = []; seeding = false; cooling = false;
      },
      update(now, dt, G) {
        const Y = last < 0 ? dt : Math.max((now - last) / 1000, 0);
        last = now;
        sizeScale = G.sizeScale; spin = G.spinAngle; wide = G.wideStyle; sustain = G.sustainBelts === true;
        tickVel(dt); seedBelts(now); step(dt, Y);
      },
      hasLife: () => parts.length > 0 || spawnQ.length > 0,
    };
  }

  class OverlayLayer {
    constructor() {
      this.uid = `fx-${Math.random().toString(36).slice(2, 8)}`;
      this.back = el("g", { "aria-hidden": "true" });
      this.front = el("g", { "aria-hidden": "true" });
      this.dots = [0, 1].map(() => el("path", { style: "fill:var(--fg);display:none" }));
      this.rings = [0, 1, 2, 3, 4, 5, 6].map(() =>
        el("circle", { cx: "0", cy: "0", r: "0", fill: "none", style: "display:none;stroke:var(--fg)" })
      );
      this.parts = [0, 1, 2, 3, 4, 5, 6].map(() =>
        el("circle", { cx: "0", cy: "0", r: "0", style: "fill:var(--fg);display:none" })
      );
      this.glyphs = [0, 1, 2].map(() => el("path", { style: "display:none" }));
      this.overlayAt = 0;
      this.circlePath = "";
      this.bangPath = "";
    }

    attach(svg, bodyGroup) {
      svg.appendChild(this.back);
      this.dots.forEach((n) => svg.appendChild(n));
      this.rings.forEach((n) => svg.appendChild(n));
      this.parts.forEach((n) => svg.appendChild(n));
      this.glyphs.forEach((n) => svg.appendChild(n));
      svg.appendChild(bodyGroup);
      svg.appendChild(this.front);
    }

    hideAll() {
      for (const n of this.dots) n.style.display = "none";
      for (const n of this.rings) n.style.display = "none";
      for (const n of this.parts) n.style.display = "none";
      for (const n of this.glyphs) n.style.display = "none";
    }

    amount(name, cur, prev, yl, mix) {
      if (name === cur) return yl * mix;
      if (name === prev) return yl * (1 - mix);
      return 0;
    }

    dotsPulse(now, slot, yl, reduce = false) {
      const Dt = ((((now - this.overlayAt) / 1400 + 0.119) % 1) + 1) % 1;
      let Mt = Math.abs(Dt - slot / 3);
      Mt = Math.min(Mt, 1 - Mt);
      const Lt = reduce ? 1 : Math.exp(-(Mt * Mt) / (2 * 0.15 * 0.15));
      const yn = reduce ? 0 : 1;
      return { lift: Lt * 9 * yl * yn, pop: 1 + yn * (POP0 + POP1 * Lt - 1), tone: 1 - yn * 0.5 * (1 - Lt) };
    }

    paint(now, stateAt, cur, prev, yl, mix, R, reduce = false) {
      this.hideAll();
      this._reduce = reduce;
      const extra = this.extras(now, stateAt, cur, prev, yl, mix);
      const kl = (name) => this.amount(name, cur, prev, yl, mix);
      const run = (name, fn) => { const a = kl(name); if (a > 0.004) fn(a); };
      run("dots", (a) => this.paintDots(a, now, R));
      run("orbit", (a) => this.paintOrbit(a, now, R));
      run("radar", (a) => this.paintRadar(a, now, R, extra.A2));
      run("progress", (a) => this.paintProgress(a, now, R));
      run("dock", (a) => this.paintDock(a, now, stateAt, R));
      run("bang", (a) => this.paintBang(a, now, stateAt, R));
    }

    paintDots(ze, now, R) {
      const mt = [R - DOT_GAP, R + DOT_GAP];
      for (let Dt = 0; Dt < 2; Dt++) {
        const Mt = this.dots[Dt];
        const Lt = clamp((ze - Dt * 0.12) / (1 - Dt * 0.12), 0, 1);
        if (Lt <= 0.004) { Mt.style.display = "none"; continue; }
        const yn = Rc(Lt), an = y1e(Lt), Et = this.dotsPulse(now, Dt === 0 ? 0 : 2, ze, this._reduce);
        const En = (DOT_R * yn * Et.pop) / R * 1.02;
        Mt.style.display = "";
        Mt.setAttribute("d", this.circlePath);
        Mt.setAttribute("transform", `translate(${(R + (mt[Dt] - R) * an).toFixed(1)} ${(R - Et.lift).toFixed(1)}) scale(${En.toFixed(4)}) translate(${-R} ${-R})`);
        Mt.setAttribute("opacity", (yn * Et.tone).toFixed(3));
      }
    }

    paintOrbit(ze, now, R) {
      const mt = Rc(ze), Mt = 52 * y1e(ze), Lt = 12, yn = now * 0.0017;
      for (let an = 0; an < 5; an++) {
        const Et = this.parts[an];
        const En = yn + (an * Math.PI * 2) / 5, Zt = Math.cos(En), dn = 0.5 + 0.5 * clamp(Zt, 0, 1);
        Et.style.display = "";
        Et.setAttribute("cx", (R + Mt * Math.sin(En)).toFixed(1));
        Et.setAttribute("cy", (R - Mt * 0.42 * Math.cos(En)).toFixed(1));
        Et.setAttribute("r", Math.max(Lt * dn * mt, 0.3).toFixed(2));
        Et.setAttribute("opacity", (clamp((Zt + 0.4) / 0.6, 0.18, 1) * mt).toFixed(3));
      }
    }

    paintRadar(ze, now, R, bodyR) {
      const Dt = Rc(ze);
      for (let yn = 0; yn < 3; yn++) {
        const an = this.rings[yn];
        const Et = (now / 1300 + yn / 3) % 1;
        an.style.display = "";
        an.removeAttribute("stroke-dasharray");
        an.removeAttribute("transform");
        an.setAttribute("cx", `${R}`); an.setAttribute("cy", `${R}`);
        an.setAttribute("r", (bodyR + (104 - bodyR) * Et).toFixed(1));
        an.setAttribute("stroke-width", (3.4 * (1 - Et * 0.55)).toFixed(2));
        an.setAttribute("opacity", (Dt * (1 - Et) * 0.9).toFixed(3));
      }
    }

    paintProgress(ze, now, R) {
      const mt = Rc(ze), Dt = y1e(ze), Mt = 62;
      const Lt = clamp((now - this.overlayAt) / CYCLE_ON.progress, 0, 1);
      const yn = clamp(Lt / 0.85, 0, 1);
      const an = this.rings[3];
      an.style.display = "";
      an.setAttribute("cx", `${R}`); an.setAttribute("cy", `${R}`);
      an.setAttribute("r", (Mt * Dt).toFixed(1));
      an.setAttribute("stroke-width", "5");
      an.removeAttribute("stroke-dasharray");
      an.removeAttribute("transform");
      an.setAttribute("opacity", (mt * 0.16).toFixed(3));
      const Et = this.rings[4];
      const En = Mt * Dt, Zt = 2 * Math.PI * En;
      Et.style.display = "";
      Et.setAttribute("cx", `${R}`); Et.setAttribute("cy", `${R}`);
      Et.setAttribute("r", En.toFixed(1));
      Et.setAttribute("stroke-width", "5");
      Et.setAttribute("stroke-dasharray", `${Zt.toFixed(1)}`);
      Et.setAttribute("stroke-dashoffset", (Zt * (1 - yn)).toFixed(1));
      Et.setAttribute("transform", `rotate(-90 ${R} ${R})`);
      Et.setAttribute("opacity", mt.toFixed(3));
    }

    paintDock(ze, now, stateAt, R) {
      const mt = Rc(ze), Dt = (now - stateAt) / 1000, Mt = 42, Lt = 1.1;
      for (let yn = 0; yn < 2; yn++) {
        const an = this.parts[5 + yn];
        const Et = clamp((Dt - (0.2 + yn * 1.3)) / 0.9, 0, 1);
        if (Et <= 0) { an.style.display = "none"; continue; }
        const En = 1 - Math.pow(1 - Et, 3);
        const Zt = now * 0.001 * Lt + yn * Math.PI;
        const dn = R + Mt * Math.sin(Zt), on = R + Mt * 0.5 * Math.cos(Zt) + Math.sin(now * 0.003 + yn) * 2;
        const bn = R - 120 + yn * 30, Cn = R + 95;
        an.style.display = "";
        an.setAttribute("cx", (bn + (dn - bn) * En).toFixed(1));
        an.setAttribute("cy", (Cn + (on - Cn) * En).toFixed(1));
        an.setAttribute("r", ((7 + 3 * En) * mt).toFixed(2));
        an.setAttribute("opacity", (mt * clamp(Et * 4, 0, 1)).toFixed(3));
      }
    }

    paintBang(ze, now, stateAt, R) {
      const mt = this.glyphs[2];
      const Dt = (now - stateAt) / 1000, Mt = Rc(clamp(ze * 1.1, 0, 1));
      const Lt = Math.exp(-((Dt % 2.2) * 5.5)), yn = Math.sin(Dt * 42) * 2.2 * Lt;
      mt.style.display = "";
      mt.setAttribute("d", this.bangPath);
      mt.style.fill = "var(--fg)";
      mt.setAttribute("transform", `translate(0 ${(-26 - (1 - Mt) * 70).toFixed(1)}) rotate(${yn.toFixed(2)} ${R} ${(R - 74).toFixed(1)}) translate(${R} ${R}) scale(${clamp(ze * 1.2, 0, 1).toFixed(3)}) translate(${-R} ${-R})`);
      mt.setAttribute("opacity", clamp(ze * 1.5 - 0.2, 0, 1).toFixed(3));
    }

    extras(now, stateAt, cur, prev, yl, mix) {
      const kl = (name) => this.amount(name, cur, prev, yl, mix);
      const Lee = kl("dots");
      const rX = this.dotsPulse(now, 1, yl, this._reduce);
      let iX = 1;
      if (cur === "dots" || prev === "dots") iX = 1 + (rX.pop - 1) * (Lee / Math.max(yl, 0.001));
      const qee = kl("bang");
      if (qee > 0.004) iX *= 1 + 0.04 * Math.exp(-(((now - stateAt) / 1000) % 2.2) * 5.5) * qee;
      let yre = 0, aX = 0, wl = 0;
      if (qee > 0.004) aX += 58 * qee;
      const jee = kl("whirl");
      if (jee > 0.004) {
        const _t = now / 1000;
        yre += (Math.sin(_t * 0.9) * 2 + Math.sin(_t * 1.7) * 0.8) * jee;
        aX += (Math.sin(_t * 1.3) * 2.4 + Math.sin(_t * 0.6) * 1.2) * jee;
      }
      const mixR = (tbl) => {
        if (!cur) return 19;
        return (tbl[cur] || 19) * mix + (prev ? tbl[prev] || tbl[cur] : tbl[cur] || 19) * (1 - mix);
      };
      const A2 = mixR(RADIUS);
      const wre = (A2 / (global.GROK_GEO?.Re || Re0)) * iX;
      const fade = 0;
      const zoomCur = cur ? Math.max(SCALE[cur], 1) : 1;
      const zoomPrev = prev ? Math.max(SCALE[prev], 1) : zoomCur;
      const zoom = 1 + (zoomCur * mix + zoomPrev * (1 - mix) - 1) * yl;
      return { Lee, rX, yre, aX, wl, wre, fade, zoom, A2 };
    }

  }

  const beltCache = new Map();
  function beltRadius(path, R) {
    let m = beltCache.get(path);
    if (m != null) return m;
    const ring = shapeRing(path, R);
    let top = Infinity, bot = -Infinity;
    for (const p of ring) {
      if (p[1] < top) top = p[1];
      if (p[1] > bot) bot = p[1];
    }
    m = 0;
    for (let y = top; y <= bot; y += 2) {
      const [L, Right] = spanHalf(ring, y, R);
      const half = (Right - L) / 2;
      if (half > m) m = half;
    }
    beltCache.set(path, m);
    return m;
  }

  global.GROK_FX = {
    MAP, CYCLE, CYCLE_ON, CYCLE_OFF, SCALE, P_BLEND,
    createParticles,
    OverlayLayer,
    closedSpline,
    circleRing,
    shapeRing,
    lerpRing,
    taper,
    beltRadius,
    circlePathOf(R) { return closedSpline(circleRing(R)); },
    overlayRing(kind, R) { return circleRing(R); },
  };
})(window);
