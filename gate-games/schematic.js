/* Schematic view of the gate netlist: every gate drawn with its symbol, every wire drawn,
 * gates and wires light up when they carry a logic 1. Pan / zoom / pinch, click a gate to trace it. */
(function (root) {
  'use strict';
  const GX = 64, GY = 32, BW = 36, BH = 24, PAD = 34, HEAD = 34, STUB_FANOUT = 40;
  const T = { IN: 2, NOT: 3, AND: 4, OR: 5, XOR: 6, NAND: 7, NOR: 8, XNOR: 9 };
  const TNAME = ['0', '1', 'IN', 'NOT', 'AND', 'OR', 'XOR', 'NAND', 'NOR', 'XNOR'];

  // ── gate symbols, drawn in a 36×24 box; output pin at (36,12) ──
  function shapes() {
    const and = w => { const p = new Path2D(); p.moveTo(0, 0); p.lineTo(w - 12, 0); p.arc(w - 12, 12, 12, -Math.PI / 2, Math.PI / 2); p.lineTo(0, 24); p.closePath(); return p; };
    const or = (w, x0 = 0) => { const p = new Path2D(); p.moveTo(x0, 0); p.quadraticCurveTo(x0 + w * 0.65, 0, w, 12); p.quadraticCurveTo(x0 + w * 0.65, 24, x0, 24); p.quadraticCurveTo(x0 + 8, 12, x0, 0); p.closePath(); return p; };
    const bub = (p, x) => { p.moveTo(x + 6, 12); p.arc(x + 3, 12, 3, 0, Math.PI * 2); return p; };
    const xorExtra = () => { const p = new Path2D(); p.moveTo(-5, 0); p.quadraticCurveTo(3, 12, -5, 24); return p; };
    const not = () => { const p = new Path2D(); p.moveTo(2, 2); p.lineTo(29, 12); p.lineTo(2, 22); p.closePath(); return bub(p, 29); };
    const inp = () => { const p = new Path2D(); p.moveTo(0, 4); p.lineTo(26, 4); p.lineTo(36, 12); p.lineTo(26, 20); p.lineTo(0, 20); p.closePath(); return p; };
    const S = [];
    S[T.IN] = { body: inp() };
    S[T.NOT] = { body: not() };
    S[T.AND] = { body: and(36) };
    S[T.NAND] = { body: bub(and(30), 30) };
    S[T.OR] = { body: or(36) };
    S[T.NOR] = { body: bub(or(30), 30) };
    S[T.XOR] = { body: or(36, 2), extra: xorExtra() };
    S[T.XNOR] = { body: bub(or(30, 2), 30), extra: xorExtra() };
    return S;
  }

  function layout(c) {
    const N = c.size, op = c.op, A = c.A, B = c.B;
    const depth = new Int32Array(N), fan = new Int32Array(N);
    for (let i = 0; i < N; i++) {
      if (op[i] <= T.IN) continue;
      let d = 0;
      if (!(c.fb[i] & 1)) d = depth[A[i]] + 1;
      if (op[i] !== T.NOT && !(c.fb[i] & 2)) d = Math.max(d, depth[B[i]] + 1);
      depth[i] = d;
      fan[A[i]]++; if (op[i] !== T.NOT) fan[B[i]]++;
    }
    const px = new Float32Array(N).fill(-1e9), py = new Float32Array(N).fill(-1e9);
    const mods = c.modNames.map((name, id) => ({ id, name, gates: [] }));
    for (let i = 0; i < N; i++) if (op[i] >= T.IN) mods[c.mod[i]].gates.push(i);
    const row = new Float32Array(N).fill(-1);
    const boxes = [];
    for (const m of mods) {
      if (!m.gates.length) continue;
      let minD = 1e9; for (const i of m.gates) minD = Math.min(minD, depth[i]);
      const cols = new Map();
      for (const i of m.gates) { const k = depth[i] - minD; if (!cols.has(k)) cols.set(k, []); cols.get(k).push(i); }
      const keys = [...cols.keys()].sort((a, b) => a - b);
      // order each column by the average row of its sources (fewer crossings)
      for (const k of keys) {
        const list = cols.get(k);
        const key = i => {
          let s = 0, n = 0;
          for (const src of op[i] === T.NOT ? [A[i]] : [A[i], B[i]]) if (row[src] >= 0 && c.mod[src] === m.id) { s += row[src]; n++; }
          return n ? s / n : 1e6 + i;
        };
        const kv = list.map(i => [key(i), i]).sort((a, b) => a[0] - b[0]);
        kv.forEach(([, i], r) => (row[i] = r * (1000 / Math.max(1, kv.length))));
        cols.set(k, kv.map(x => x[1]));
      }
      // wrap tall columns so the block is roughly 3:2
      let maxRows = 4;
      while (true) {
        let sub = 0; for (const k of keys) sub += Math.ceil(cols.get(k).length / maxRows);
        if (sub * GX <= maxRows * GY * 1.5) break;
        maxRows++;
      }
      let x = 0, rowsUsed = 0;
      for (const k of keys) {
        const list = cols.get(k);
        list.forEach((i, j) => { px[i] = x + Math.floor(j / maxRows) * GX; py[i] = (j % maxRows) * GY; });
        rowsUsed = Math.max(rowsUsed, Math.min(maxRows, list.length));
        x += Math.ceil(list.length / maxRows) * GX;
      }
      boxes.push({ m, w: x - GX + BW + PAD * 2 + 30, h: rowsUsed * GY + PAD + HEAD });
    }
    // shelf packing of the module blocks
    const area = boxes.reduce((s, b) => s + b.w * b.h, 0);
    const target = Math.max(Math.sqrt(area) * 1.5, ...boxes.map(b => b.w));
    boxes.sort((a, b) => b.h - a.h);
    let cx = 0, cy = 0, shelfH = 0, totalW = 0;
    for (const b of boxes) {
      if (cx > 0 && cx + b.w > target) { cx = 0; cy += shelfH + 60; shelfH = 0; }
      b.x = cx; b.y = cy; cx += b.w + 60; shelfH = Math.max(shelfH, b.h); totalW = Math.max(totalW, cx);
      for (const i of b.m.gates) { px[i] += b.x + PAD + 20; py[i] += b.y + HEAD; }
    }
    const totalH = cy + shelfH;
    // wires; very high fan-out nets (clock, reset, ...) are drawn as labelled stubs
    const wS = [], wD = [], wP = [], stubs = [];
    for (let i = 0; i < N; i++) {
      if (op[i] <= T.IN) continue;
      const ins = op[i] === T.NOT ? [A[i]] : [A[i], B[i]];
      ins.forEach((src, p) => {
        if (op[src] <= 1) return;
        const pin = op[i] === T.NOT ? 2 : p;
        if (fan[src] > STUB_FANOUT || c.mod[src] === c.modNames.indexOf('zegar')) stubs.push(i, pin, src);
        else { wS.push(src); wD.push(i); wP.push(pin); }
      });
    }
    return { px, py, fan, boxes, totalW, totalH, wS: Int32Array.from(wS), wD: Int32Array.from(wD), wP: Int8Array.from(wP), stubs: Int32Array.from(stubs) };
  }

  class Schematic {
    constructor(canvas, circ, sim, info) {
      this.cv = canvas; this.ctx = canvas.getContext('2d'); this.c = circ; this.sim = sim; this.info = info;
      this.L = layout(circ); this.S = shapes();
      this.name = new Map();
      for (const [k, v] of Object.entries(circ.inputs)) this.name.set(v, k === 'clk' ? 'clk' : k);
      for (const [k, v] of Object.entries(circ.outputs)) if (!this.name.has(v)) this.name.set(v, k);
      const nclk = circ.op.findIndex((o, i) => o === T.NOT && circ.A[i] === circ.inputs.clk);
      if (nclk >= 0) this.name.set(nclk, '¬clk');
      this.sel = -1; this.selIn = []; this.selOut = [];
      this.s = 0.1; this.ox = 0; this.oy = 0; this.dirty = true;
      this.bindInput();
      new ResizeObserver(() => { this.resize(); }).observe(canvas);
      this.resize(); this.fit();
    }
    label(i) { return this.name.get(i) || `${TNAME[this.c.op[i]]} #${i}`; }
    resize() {
      const r = this.cv.getBoundingClientRect(), d = devicePixelRatio || 1;
      this.W = r.width; this.H = r.height; this.dpr = d;
      this.cv.width = Math.round(r.width * d); this.cv.height = Math.round(r.height * d);
      this.dirty = true;
    }
    zoomTo(x, y, w, h) {
      this.s = Math.min(this.W / (w + 40), this.H / (h + 40), 4);
      this.ox = this.W / 2 - (x + w / 2) * this.s; this.oy = this.H / 2 - (y + h / 2) * this.s; this.dirty = true;
    }
    fit() { this.zoomTo(0, 0, this.L.totalW, this.L.totalH); }
    showModule(id) { const b = this.L.boxes.find(b => b.m.id === id); if (b) this.zoomTo(b.x, b.y, b.w, b.h); }
    zoomAt(f, sx, sy) {
      const ns = Math.min(6, Math.max(0.02, this.s * f));
      this.ox = sx - (sx - this.ox) * ns / this.s; this.oy = sy - (sy - this.oy) * ns / this.s; this.s = ns; this.dirty = true;
    }
    select(i, center) {
      const c = this.c; this.sel = i; this.selIn = []; this.selOut = [];
      if (i >= 0) {
        if (c.op[i] > T.IN) { this.selIn.push(c.A[i]); if (c.op[i] !== T.NOT) this.selIn.push(c.B[i]); }
        for (let j = 0; j < c.size; j++) if (c.op[j] > T.IN && (c.A[j] === i || (c.op[j] !== T.NOT && c.B[j] === i))) this.selOut.push(j);
        if (center) { this.s = Math.max(this.s, 1.4); this.ox = this.W / 2 - (this.L.px[i] + BW / 2) * this.s; this.oy = this.H / 2 - (this.L.py[i] + BH / 2) * this.s; }
      }
      this.dirty = true; this.info(i >= 0 ? this.describe(i) : null);
    }
    describe(i) {
      const c = this.c;
      return { id: i, name: this.label(i), type: TNAME[c.op[i]], mod: c.modNames[c.mod[i]], value: this.sim.v[i],
        ins: this.selIn.filter(x => c.op[x] > 1).map(x => ({ id: x, name: this.label(x), v: this.sim.v[x] })),
        consts: this.selIn.filter(x => c.op[x] <= 1).map(x => c.op[x]),
        outs: this.selOut.map(x => ({ id: x, name: this.label(x), v: this.sim.v[x] })) };
    }
    pick(sx, sy) {
      const wx = (sx - this.ox) / this.s, wy = (sy - this.oy) / this.s, { px, py } = this.L;
      const tol = Math.max(0, 4 / this.s);
      for (let i = 0; i < this.c.size; i++)
        if (wx >= px[i] - tol && wx <= px[i] + BW + tol && wy >= py[i] - tol && wy <= py[i] + BH + tol) return i;
      return -1;
    }
    bindInput() {
      const cv = this.cv, pts = new Map();
      let moved = 0, pinch = 0;
      const pos = e => { const r = cv.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top]; };
      cv.addEventListener('pointerdown', e => { cv.setPointerCapture(e.pointerId); pts.set(e.pointerId, pos(e)); moved = 0; });
      cv.addEventListener('pointermove', e => {
        if (!pts.has(e.pointerId)) return;
        const p = pos(e), old = pts.get(e.pointerId);
        if (pts.size === 1) { this.ox += p[0] - old[0]; this.oy += p[1] - old[1]; moved += Math.abs(p[0] - old[0]) + Math.abs(p[1] - old[1]); this.dirty = true; }
        pts.set(e.pointerId, p);
        if (pts.size === 2) {
          const [a, b] = [...pts.values()], d = Math.hypot(a[0] - b[0], a[1] - b[1]);
          if (pinch) this.zoomAt(d / pinch, (a[0] + b[0]) / 2, (a[1] + b[1]) / 2);
          pinch = d; moved = 99;
        }
      });
      const up = e => {
        if (pts.size === 1 && moved < 5 && e.type === 'pointerup') { const p = pos(e); this.select(this.pick(p[0], p[1])); }
        pts.delete(e.pointerId); if (pts.size < 2) pinch = 0;
      };
      cv.addEventListener('pointerup', up); cv.addEventListener('pointercancel', up);
      cv.addEventListener('wheel', e => { e.preventDefault(); const p = pos(e); this.zoomAt(Math.exp(-e.deltaY * 0.0015), p[0], p[1]); }, { passive: false });
    }

    draw() {
      const { ctx, s, ox, oy, L, c } = this, v = this.sim.v, d = this.dpr, { px, py } = L;
      ctx.setTransform(d, 0, 0, d, 0, 0);
      ctx.fillStyle = '#0a1510'; ctx.fillRect(0, 0, this.W, this.H);
      const x0 = -ox / s, y0 = -oy / s, x1 = (this.W - ox) / s, y1 = (this.H - oy) / s;
      const vis = (ax, ay, bx, by) => bx >= x0 && ax <= x1 && by >= y0 && ay <= y1;
      // grid
      if (s > 0.6) {
        ctx.fillStyle = 'rgba(120,170,140,.10)';
        const st = 16 * s;
        for (let x = ((ox % st) + st) % st; x < this.W; x += st) for (let y = ((oy % st) + st) % st; y < this.H; y += st) ctx.fillRect(x, y, 1, 1);
      }
      // module blocks
      ctx.lineWidth = 1; ctx.font = '600 13px "Chakra Petch",Inter,sans-serif'; ctx.textBaseline = 'top';
      for (const b of L.boxes) {
        if (!vis(b.x, b.y, b.x + b.w, b.y + b.h)) continue;
        const X = ox + b.x * s, Y = oy + b.y * s;
        ctx.fillStyle = 'rgba(30,70,48,.35)'; ctx.fillRect(X, Y, b.w * s, b.h * s);
        ctx.strokeStyle = 'rgba(201,162,74,.45)'; ctx.strokeRect(X + .5, Y + .5, b.w * s, b.h * s);
        const lbl = `${b.m.name} · ${b.m.gates.length}`;
        if (b.w * s > ctx.measureText(lbl).width + 12) {
          ctx.fillStyle = '#c9a24a';
          ctx.fillText(lbl, Math.max(X + 6, Math.min(6, X + b.w * s - 160)), Math.max(Y + 6, Math.min(6, Y + b.h * s - 20)));
        }
      }
      const pinY = (i, p) => py[i] + (p === 2 ? 12 : p === 0 ? 6 : 18);
      // wires
      if (s >= 0.1) {
        const lit = new Path2D(), dim = new Path2D(), curve = s >= 0.45;
        const { wS, wD, wP } = L;
        for (let k = 0; k < wS.length; k++) {
          const a = wS[k], b = wD[k];
          const ax = px[a] + BW, ay = py[a] + 12, bx = px[b], by = pinY(b, wP[k]);
          if (!vis(Math.min(ax, bx) - 40, Math.min(ay, by), Math.max(ax, bx) + 40, Math.max(ay, by))) continue;
          const P = v[a] ? lit : dim;
          const X0 = ox + ax * s, Y0 = oy + ay * s, X1 = ox + bx * s, Y1 = oy + by * s;
          P.moveTo(X0, Y0);
          if (curve) { const dx = Math.max(24 * s, Math.abs(X1 - X0) * 0.45); P.bezierCurveTo(X0 + dx, Y0, X1 - dx, Y1, X1, Y1); }
          else P.lineTo(X1, Y1);
        }
        ctx.lineWidth = Math.max(0.6, Math.min(1.4, s * 1.2)); ctx.strokeStyle = 'rgba(110,160,130,.28)'; ctx.stroke(dim);
        ctx.lineWidth = Math.max(0.8, Math.min(2.4, s * 2)); ctx.strokeStyle = 'rgba(255,92,60,.85)'; ctx.stroke(lit);
      }
      // gates
      const big = s >= 0.45;
      const visGates = [];
      for (let i = 0; i < c.size; i++) if (c.op[i] >= T.IN && vis(px[i] - 14, py[i] - 2, px[i] + BW + 4, py[i] + BH + 2)) visGates.push(i);
      if (!big && BW * s * d < 5) {                // far away: write tiny gates straight into a pixel buffer
        const cw = this.cv.width, chh = this.cv.height;
        if (!this.img || this.img.width !== cw || this.img.height !== chh) {
          this.img = new ImageData(cw, chh); this.u32 = new Uint32Array(this.img.data.buffer);
          this.off = document.createElement('canvas'); this.off.width = cw; this.off.height = chh;
        }
        const u = this.u32; u.fill(0);
        const gw = Math.max(1, Math.round(BW * s * d)), gh = Math.max(1, Math.round(BH * s * d));
        for (const i of visGates) {
          const X = Math.round((ox + px[i] * s) * d), Y = Math.round((oy + py[i] * s) * d), col = v[i] ? 0xff304aff : 0xff3a4a2c;
          for (let yy = Math.max(0, Y); yy < Math.min(chh, Y + gh); yy++) { const row = yy * cw; for (let xx = Math.max(0, X); xx < Math.min(cw, X + gw); xx++) u[row + xx] = col; }
        }
        this.off.getContext('2d').putImageData(this.img, 0, 0);
        ctx.drawImage(this.off, 0, 0, this.W, this.H);
      } else if (!big) {
        const on = new Path2D(), off = new Path2D();
        for (const i of visGates) (v[i] ? on : off).rect(ox + px[i] * s, oy + py[i] * s, Math.max(1.5, BW * s), Math.max(1.5, BH * s));
        ctx.fillStyle = '#2c4a3a'; ctx.fill(off);
        ctx.fillStyle = '#ff4a30'; ctx.fill(on);
      } else {
        // stubs for clock / reset / big fan-out nets
        const st = L.stubs, stubOn = new Path2D(), stubOff = new Path2D(), labels = [];
        for (let k = 0; k < st.length; k += 3) {
          const i = st[k], p = st[k + 1], src = st[k + 2];
          if (!vis(px[i] - 14, py[i], px[i], py[i] + BH)) continue;
          const X = ox + px[i] * s, Y = oy + pinY(i, p) * s, P = v[src] ? stubOn : stubOff;
          P.moveTo(X - 12 * s, Y); P.lineTo(X, Y); P.moveTo(X - 12 * s + 2.5 * s, Y); P.arc(X - 12 * s, Y, 2.5 * s, 0, Math.PI * 2);
          if (s > 1.1) labels.push([X - 15 * s, Y, this.label(src), v[src]]);
        }
        ctx.lineWidth = Math.max(1, s); ctx.strokeStyle = 'rgba(110,190,230,.6)'; ctx.stroke(stubOff);
        ctx.strokeStyle = '#ff7a5c'; ctx.stroke(stubOn);
        const glow = visGates.length < 700;
        for (const i of visGates) {
          const o = c.op[i], sh = this.S[o], on = v[i];
          ctx.setTransform(d * s, 0, 0, d * s, d * (ox + px[i] * s), d * (oy + py[i] * s));
          ctx.fillStyle = on ? '#ff4a30' : '#15271d';
          if (on && glow) { ctx.shadowColor = '#ff4a30'; ctx.shadowBlur = 14 * d; }
          ctx.fill(sh.body); ctx.shadowBlur = 0;
          ctx.lineWidth = 1.4; ctx.strokeStyle = on ? '#ffc2b5' : '#5f8f74';
          ctx.stroke(sh.body); if (sh.extra) ctx.stroke(sh.extra);
          if (i === this.sel) { ctx.lineWidth = 3; ctx.strokeStyle = '#7fe0ff'; ctx.stroke(sh.body); }
          if (s >= 0.9) {
            ctx.fillStyle = on ? '#2a0904' : '#8fbfa3'; ctx.font = '600 7px Inter,sans-serif'; ctx.textBaseline = 'middle';
            ctx.fillText(o === T.IN ? 'IN' : TNAME[o], o === T.NOT ? 4 : 5, 12.5);
            if (s >= 1.3 && this.name.has(i)) { ctx.fillStyle = '#e6d39a'; ctx.fillText(this.name.get(i), BW + 3, 4); }
          }
        }
        ctx.setTransform(d, 0, 0, d, 0, 0);
        ctx.font = '11px Inter,sans-serif'; ctx.textBaseline = 'middle'; ctx.textAlign = 'right';
        for (const [x, y, t, on] of labels) { ctx.fillStyle = on ? '#ff9a80' : '#7fc6e6'; ctx.fillText(t, x, y); }
        ctx.textAlign = 'left';
      }
      // selection: highlight inputs and outputs
      if (this.sel >= 0) {
        const i = this.sel, P = new Path2D();
        const seg = (a, b, p) => {
          const X0 = ox + (px[a] + BW) * s, Y0 = oy + (py[a] + 12) * s, X1 = ox + px[b] * s, Y1 = oy + pinY(b, p) * s;
          const dx = Math.max(24 * s, Math.abs(X1 - X0) * 0.45); P.moveTo(X0, Y0); P.bezierCurveTo(X0 + dx, Y0, X1 - dx, Y1, X1, Y1);
        };
        this.selIn.forEach((a, p) => { if (c.op[a] > 1) seg(a, i, c.op[i] === T.NOT ? 2 : p); });
        for (const j of this.selOut) seg(i, j, c.op[j] === T.NOT ? 2 : (c.A[j] === i ? 0 : 1));
        ctx.lineWidth = 2.5; ctx.strokeStyle = 'rgba(127,224,255,.9)'; ctx.stroke(P);
        for (const j of this.selIn.concat(this.selOut)) if (c.op[j] > 1) { ctx.strokeStyle = '#7fe0ff'; ctx.lineWidth = 1.5; ctx.strokeRect(ox + px[j] * s - 3, oy + py[j] * s - 3, BW * s + 6, BH * s + 6); }
      }
      this.dirty = false;
    }
  }
  root.GateSchematic = Schematic;
})(this);
