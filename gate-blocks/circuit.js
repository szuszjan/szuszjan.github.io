/* Gate Blocks — a falling-block game built ONLY from 2-input logic gates.
 *
 * Primitive cells: NOT, AND, OR, XOR, NAND, NOR, XNOR (plus constant 0/1 and input pins).
 * Memory is made of gates too: every flip-flop is a master–slave pair of gated latches,
 * each latch = OR(AND(D, EN), AND(Q, NOT EN)) with Q fed back into itself.
 *
 * This file contains:
 *   1. Builder   – a tiny netlist generator (constant folding, gate sharing, NOT-merging)
 *   2. buildGame – the complete game circuit (board RAM, piece ROM, collision, line clear, ...)
 *   3. compile   – levelises the netlist into flat typed arrays for a fast simulator
 *
 * The JavaScript here only *wires gates together*. At run time the page only toggles the
 * clock / key input pins, evaluates gates, and reads the 512 screen output pins.
 */
(function (root) {
  'use strict';

  const OP = { C0: 0, C1: 1, IN: 2, NOT: 3, AND: 4, OR: 5, XOR: 6, NAND: 7, NOR: 8, XNOR: 9 };
  const OP_NAME = ['0', '1', 'IN', 'NOT', 'AND', 'OR', 'XOR', 'NAND', 'NOR', 'XNOR'];
  const INVERT = { [OP.AND]: OP.NAND, [OP.OR]: OP.NOR, [OP.XOR]: OP.XNOR,
                   [OP.NAND]: OP.AND, [OP.NOR]: OP.OR, [OP.XNOR]: OP.XOR };

  // ───────────────────────────── netlist builder ─────────────────────────────
  class Builder {
    constructor() {
      this.op = []; this.a = []; this.b = []; this.fb = [];   // fb: bit1 = input a is a feedback wire
      this.mod = []; this.modNames = ['stałe']; this.cur = 0; // which part of the machine a gate belongs to
      this.hash = new Map();
      this.inputs = {}; this.outputs = {}; this.regs = [];
      this.raw(OP.C0, -1, -1);   // net 0 = constant 0
      this.raw(OP.C1, -1, -1);   // net 1 = constant 1
      this.section('zegar');
      this.clk = this.input('clk');
      this.nclk = this.NOT(this.clk);
    }
    raw(op, a, b, fb = 0) {
      const id = this.op.length;
      this.op.push(op); this.a.push(a); this.b.push(b); this.fb.push(fb); this.mod.push(this.cur);
      return id;
    }
    modId(name) { let i = this.modNames.indexOf(name); if (i < 0) { i = this.modNames.length; this.modNames.push(name); } return i; }
    section(name) { this.cur = this.modId(name); }
    input(name) { const id = this.raw(OP.IN, -1, -1); this.inputs[name] = id; return id; }
    output(name, net) { this.outputs[name] = net; return net; }
    gate(op, x, y) {
      if (y < x) { const t = x; x = y; y = t; }
      const k = op * 1e12 + x * 1e6 + y;
      let id = this.hash.get(k);
      if (id === undefined) { id = this.raw(op, x, y); this.hash.set(k, id); }
      return id;
    }
    NOT(x) {
      if (x === 0) return 1;
      if (x === 1) return 0;
      const o = this.op[x];
      if (o === OP.NOT && !this.fb[x]) return this.a[x];
      if (INVERT[o] !== undefined && !this.fb[x] && this.a[x] >= 0)   // NOT(AND)=NAND, NOT(XOR)=XNOR, ...
        return this.gate(INVERT[o], this.a[x], this.b[x]);
      const k = OP.NOT * 1e12 + x * 1e6;
      let id = this.hash.get(k);
      if (id === undefined) { id = this.raw(OP.NOT, x, -1); this.hash.set(k, id); }
      return id;
    }
    AND(x, y) {
      if (x === 0 || y === 0) return 0;
      if (x === 1) return y; if (y === 1) return x; if (x === y) return x;
      return this.gate(OP.AND, x, y);
    }
    OR(x, y) {
      if (x === 1 || y === 1) return 1;
      if (x === 0) return y; if (y === 0) return x; if (x === y) return x;
      return this.gate(OP.OR, x, y);
    }
    XOR(x, y) {
      if (x === 0) return y; if (y === 0) return x;
      if (x === 1) return this.NOT(y); if (y === 1) return this.NOT(x);
      if (x === y) return 0;
      return this.gate(OP.XOR, x, y);
    }
    XNOR(x, y) { return this.NOT(this.XOR(x, y)); }
    NAND(x, y) { return this.NOT(this.AND(x, y)); }
    NOR(x, y) { return this.NOT(this.OR(x, y)); }

    reduce(list, f) {                       // balanced tree of 2-input gates
      list = list.slice();
      if (!list.length) return null;
      while (list.length > 1) {
        const n = [];
        for (let i = 0; i < list.length; i += 2) n.push(i + 1 < list.length ? f.call(this, list[i], list[i + 1]) : list[i]);
        list = n;
      }
      return list[0];
    }
    andN(l) { const r = this.reduce(l, this.AND); return r === null ? 1 : r; }
    orN(l) { const r = this.reduce(l, this.OR); return r === null ? 0 : r; }

    MUX(s, a0, a1) {                         // s ? a1 : a0
      if (a0 === a1) return a0;
      return this.OR(this.AND(a0, this.NOT(s)), this.AND(a1, s));
    }
    muxBus(s, A, B) { return A.map((a, i) => this.MUX(s, a, B[i])); }
    andBus(A, s) { return A.map(a => this.AND(a, s)); }
    constBus(v, n) { const r = []; for (let i = 0; i < n; i++) r.push((v >> i) & 1); return r; }

    inc(A) { let c = 1; return A.map(x => { const s = this.XOR(x, c); c = this.AND(x, c); return s; }); }
    dec(A) { let br = 1; return A.map(x => { const s = this.XOR(x, br); br = this.AND(this.NOT(x), br); return s; }); }
    eqConst(A, v) { return this.andN(A.map((x, i) => ((v >> i) & 1) ? x : this.NOT(x))); }

    decoder(A, n) {                          // one-hot decoder, outputs 0..n-1
      const rec = (bits, lim) => {
        if (bits.length === 1) return [this.NOT(bits[0]), bits[0]].slice(0, lim);
        const h = bits.length >> 1, lo = bits.slice(0, h), hi = bits.slice(h);
        const L = rec(lo, Math.min(lim, 1 << h)), H = rec(hi, Math.ceil(lim / (1 << h)));
        const out = [];
        for (let i = 0; i < lim; i++) out.push(this.AND(L[i & ((1 << h) - 1)], H[i >> h]));
        return out;
      };
      return rec(A, Math.min(n, 1 << A.length));
    }
    rom(addr, table, width) {                // sum-of-products ROM
      const dec = this.decoder(addr, table.length);
      const out = [];
      for (let bit = 0; bit < width; bit++)
        out.push(this.orN(dec.filter((_, i) => (table[i] >> bit) & 1)));
      return out;
    }

    // D flip-flop out of gates: master latch (open while clk=0) + slave latch (open while clk=1)
    reg(name) {
      const keep = this.cur; if (name) this.section(name);
      const r = { q: this.raw(OP.OR, -1, -1), d: null, mod: this.cur };
      this.cur = keep; this.regs.push(r); return r;
    }
    setD(r, d) {
      r.d = d;
      const keep = this.cur; this.cur = r.mod;
      const M = this.raw(OP.OR, -1, -1);
      const m1 = this.raw(OP.AND, d, this.nclk);
      const m2 = this.raw(OP.AND, M, this.clk, 1);   // latch keeps its value (feedback)
      this.a[M] = m1; this.b[M] = m2;
      const s1 = this.raw(OP.AND, M, this.clk, 1);   // master → slave (the register boundary)
      const s2 = this.raw(OP.AND, r.q, this.nclk, 1);// slave keeps its value (feedback)
      this.a[r.q] = s1; this.b[r.q] = s2;
      this.cur = keep;
    }
    regBus(n, name) { const r = []; for (let i = 0; i < n; i++) r.push(this.reg(name)); return r; }
    q(R) { return R.map(r => r.q); }
    setBus(R, D) { R.forEach((r, i) => this.setD(r, D[i])); }
  }

  // ─────────────────────────────── piece shapes ───────────────────────────────
  // 4×4 boxes, every rotation pushed up so that row 0 of the box is never empty.
  function shapeTable() {
    const base = [
      { n: 4, cells: [[1, 0], [1, 1], [1, 2], [1, 3]] },          // I
      { n: 2, cells: [[0, 0], [0, 1], [1, 0], [1, 1]] },          // O
      { n: 3, cells: [[0, 1], [1, 0], [1, 1], [1, 2]] },          // T
      { n: 3, cells: [[0, 1], [0, 2], [1, 0], [1, 1]] },          // S
      { n: 3, cells: [[0, 0], [0, 1], [1, 1], [1, 2]] },          // Z
      { n: 3, cells: [[0, 0], [1, 0], [1, 1], [1, 2]] },          // J
      { n: 3, cells: [[0, 2], [1, 0], [1, 1], [1, 2]] },          // L
    ];
    const table = new Array(32).fill(0);                          // address = type | rot<<3
    base.forEach((p, t) => {
      let cells = p.cells;
      for (let rot = 0; rot < 4; rot++) {
        const top = Math.min(...cells.map(c => c[0]));
        let m = 0;
        for (const [r, c] of cells) m |= 1 << ((r - top) * 4 + (c + (p.n === 2 ? 1 : 0)));
        table[t | (rot << 3)] = m;
        cells = cells.map(([r, c]) => [c, p.n - 1 - r]);         // rotate clockwise
      }
    });
    return table;
  }

  // ─────────────────────────────── game circuit ───────────────────────────────
  const W = 16, H = 32;          // screen / playfield
  const EW = 24, EH = 36;        // board extended with 4 wall columns each side and 4 floor rows

  function buildGame() {
    const g = new Builder();
    g.section('wejścia');
    const rst = g.input('reset');
    const kL = g.input('left'), kR = g.input('right'), kD = g.input('down'),
          kU = g.input('up'), kRot = g.input('rotate');
    const nrst = g.NOT(rst);

    // ── state registers ──
    const board = []; for (let r = 0; r < H; r++) board.push(g.regBus(W, 'pamięć planszy'));
    const PS = 'rejestry klocka';
    const rActive = g.reg(PS), rOver = g.reg(PS);
    const rType = g.regBus(3, PS), rRot = g.regBus(2, PS), rX = g.regBus(5, PS), rY = g.regBus(6, PS);
    const rPhase = g.regBus(2, 'licznik fazy');
    const RQ = 'kolejka ruchów';
    const rPd = g.reg(RQ), rHd = g.reg(RQ), rPrt = g.reg(RQ), rPl = g.reg(RQ), rPr = g.reg(RQ);
    const KB = 'klawiatura';
    const prevL = g.reg(KB), prevR = g.reg(KB), prevU = g.reg(KB), prevRot = g.reg(KB);
    const rRep = g.regBus(7, KB), rGrav = g.regBus(8, 'grawitacja'), rLfsr = g.regBus(16, 'losowanie (LFSR)'),
          rLines = g.regBus(10, 'licznik linii');

    const B = board.map(row => g.q(row));
    const active = rActive.q, over = rOver.q;
    const type = g.q(rType), rot = g.q(rRot), X = g.q(rX), Y = g.q(rY);
    const phase = g.q(rPhase), grav = g.q(rGrav), rep = g.q(rRep), lfsr = g.q(rLfsr), lines = g.q(rLines);
    g.section('rejestry klocka');
    const run = g.AND(active, g.NOT(over));

    // ── phase sequencer: 0 = down, 1 = rotate, 2 = left, 3 = right ──
    g.section('licznik fazy');
    const [ph0, ph1, ph2, ph3] = g.decoder(phase, 4);

    // ── keyboard: edge detectors + auto-repeat for left/right ──
    g.section('klawiatura');
    const edge = (k, p) => g.AND(k, g.NOT(p.q));
    const eL = edge(kL, prevL), eR = edge(kR, prevR), eU = edge(kU, prevU), eRot = edge(kRot, prevRot);
    const held = g.OR(kL, kR), anyEdge = g.OR(eL, eR);
    const repFull = g.andN(rep);
    const fire = g.AND(g.AND(held, repFull), g.NOT(anyEdge));
    const repNext = g.muxBus(repFull, g.inc(rep), g.constBus(100, 7));
    const repD = g.andBus(repNext, g.AND(held, g.NOT(anyEdge)));
    const evL = g.OR(eL, g.AND(kL, fire)), evR = g.OR(eR, g.AND(kR, fire));

    // ── gravity: faster every 8 cleared lines ──
    g.section('grawitacja');
    const hiLines = g.orN(lines.slice(5));
    const ge1 = g.orN([lines[3], lines[4], hiLines]);
    const ge2 = g.OR(lines[4], hiLines);
    const ge3 = g.OR(g.AND(lines[3], lines[4]), hiLines);
    const tick = g.andN([g.andN(grav.slice(0, 5)), g.OR(grav[5], ge3), g.OR(grav[6], ge2), g.OR(grav[7], ge1)]);
    const softTick = g.AND(kD, g.andN(grav.slice(0, 4)));

    // ── pending requests (each waits for its phase) ──
    g.section('kolejka ruchów');
    const pdIn = g.orN([rPd.q, tick, softTick]);
    const reqRot = g.OR(rPrt.q, eRot), reqL = g.OR(rPl.q, evL), reqR = g.OR(rPr.q, evR);
    const doDown = g.AND(ph0, g.OR(pdIn, rHd.q));
    const doRot = g.AND(ph1, reqRot), doL = g.AND(ph2, reqL), doR = g.AND(ph3, reqR);
    const req = g.AND(run, g.orN([doDown, doRot, doL, doR]));

    // ── candidate position for this phase ──
    g.section('pozycja kandydata');
    const cY = g.muxBus(ph0, Y, g.inc(Y));
    const cRot = g.muxBus(ph1, rot, g.inc(rot));
    const cX = g.muxBus(ph2, g.muxBus(ph3, X, g.inc(X)), g.dec(X));

    // ── piece ROM (two copies: current piece and candidate) ──
    g.section('ROM kształtów');
    const table = shapeTable();
    const curMask = g.rom(type.concat(rot), table, 16);
    const candMask = g.rom(type.concat(cRot), table, 16);

    // ── collision detector: candidate piece vs. board + walls + floor ──
    g.section('detektor kolizji');
    const cCol = g.decoder(cX, EW), cRow = g.decoder(cY, EH);
    const srow = [];
    for (let k = 0; k < 4; k++) {
      srow.push([]);
      for (let e = 0; e < EW; e++) {
        const t = [];
        for (let j = 0; j < 4; j++) if (e - j >= 0) t.push(g.AND(candMask[k * 4 + j], cCol[e - j]));
        srow[k].push(g.orN(t));
      }
    }
    const hits = [];
    for (let r = 0; r < EH; r++) for (let e = 0; e < EW; e++) {
      const t = [];
      for (let k = 0; k < 4; k++) if (r - k >= 0) t.push(g.AND(cRow[r - k], srow[k][e]));
      const cand = g.orN(t);
      const solid = (r >= H || e < 4 || e >= 4 + W) ? 1 : B[r][e - 4];
      hits.push(g.AND(cand, solid));
    }
    const collide = g.orN(hits);

    // ── current piece drawn onto the 16×32 grid ──
    g.section('rysowanie klocka');
    const col = g.decoder(X, EW), row = g.decoder(Y, H);
    const prow = [];
    for (let k = 0; k < 4; k++) {
      prow.push([]);
      for (let c = 0; c < W; c++) {
        const t = [];
        for (let j = 0; j < 4; j++) t.push(g.AND(curMask[k * 4 + j], col[c + 4 - j]));
        prow[k].push(g.orN(t));
      }
    }
    const cell = [];
    for (let r = 0; r < H; r++) {
      cell.push([]);
      for (let c = 0; c < W; c++) {
        const t = [];
        for (let k = 0; k < 4; k++) if (r - k >= 0) t.push(g.AND(row[r - k], prow[k][c]));
        cell[r].push(g.AND(g.orN(t), active));
      }
    }

    // ── move / lock ──
    g.section('rejestry klocka');
    const commit = g.AND(req, g.NOT(collide));
    const lock = g.AND(g.AND(run, doDown), collide);

    // ── board: merge locked piece, then remove the lowest full row (one per clock) ──
    g.section('kasowanie linii');
    const B1 = B.map((rowB, r) => rowB.map((b, c) => g.OR(b, g.AND(lock, cell[r][c]))));
    const full = B1.map(rowB => g.andN(rowB));
    const below = new Array(H);
    below[H - 1] = full[H - 1];
    for (let r = H - 2; r >= 0; r--) below[r] = g.OR(full[r], below[r + 1]);
    const anyFull = below[0];
    for (let r = 0; r < H; r++)
      for (let c = 0; c < W; c++) {
        const above = r > 0 ? B1[r - 1][c] : 0;
        g.setD(board[r][c], g.AND(g.MUX(below[r], B1[r][c], above), nrst));
      }

    // ── spawn ──
    g.section('losowanie (LFSR)');
    const spawn = g.andN([g.NOT(active), g.NOT(anyFull), g.NOT(over)]);
    const l3 = lfsr.slice(0, 3), is7 = g.andN(l3);
    const rnd = g.muxBus(is7, l3, [lfsr[3], lfsr[4], 0]);

    g.section('rejestry klocka');
    const setR = (R, v) => g.setBus(R, g.andBus(v, nrst));
    setR(rType, g.muxBus(spawn, type, rnd));
    setR(rRot, g.muxBus(spawn, g.muxBus(commit, rot, cRot), [0, 0]));
    setR(rX, g.muxBus(spawn, g.muxBus(commit, X, cX), g.constBus(10, 5)));
    setR(rY, g.muxBus(spawn, g.muxBus(commit, Y, cY), g.constBus(0, 6)));
    setR([rActive], [g.OR(g.AND(active, g.NOT(lock)), spawn)]);
    setR([rOver], [g.OR(over, g.AND(lock, g.eqConst(Y, 0)))]);
    setR(rPhase, g.inc(phase));

    setR([rPd], [g.AND(pdIn, g.NOT(ph0))]);
    setR([rHd], [g.AND(g.OR(rHd.q, g.AND(eU, run)), g.NOT(lock))]);
    setR([rPrt], [g.AND(reqRot, g.NOT(ph1))]);
    setR([rPl], [g.AND(reqL, g.NOT(ph2))]);
    setR([rPr], [g.AND(reqR, g.NOT(ph3))]);
    setR([prevL, prevR, prevU, prevRot], [kL, kR, kU, kRot]);
    setR(rRep, repD);
    setR(rGrav, g.inc(grav));
    g.section('losowanie (LFSR)');
    const fbBit = g.XNOR(g.XNOR(g.XNOR(lfsr[15], lfsr[14]), lfsr[12]), lfsr[3]);
    setR(rLfsr, [fbBit].concat(lfsr.slice(0, 15)));
    g.section('licznik linii');
    setR(rLines, g.muxBus(anyFull, lines, g.inc(lines)));

    // ── outputs ──
    g.section('ekran');
    for (let r = 0; r < H; r++)
      for (let c = 0; c < W; c++) g.output(`px_${r}_${c}`, g.OR(B[r][c], cell[r][c]));
    lines.forEach((n, i) => g.output('lines' + i, n));
    g.output('over', over); g.output('active', active);
    phase.forEach((n, i) => g.output('phase' + i, n));
    X.forEach((n, i) => g.output('x' + i, n));
    Y.forEach((n, i) => g.output('y' + i, n));
    type.forEach((n, i) => g.output('type' + i, n));
    rot.forEach((n, i) => g.output('rot' + i, n));
    g.output('collide', collide); g.output('lock', lock);
    return g;
  }

  // ─────────────────────── levelise + flatten for simulation ───────────────────────
  function compile(g) {
    const N = g.op.length;
    // keep only gates that drive an output (dead-gate removal)
    const live = new Uint8Array(N);
    const stack = Object.values(g.outputs).concat(Object.values(g.inputs), [0, 1]);
    while (stack.length) {
      const x = stack.pop();
      if (x < 0 || live[x]) continue;
      live[x] = 1;
      if (g.a[x] >= 0) stack.push(g.a[x]);
      if (g.b[x] >= 0) stack.push(g.b[x]);
    }
    // topological order, ignoring feedback wires (they read last half-cycle's value)
    const indeg = new Int32Array(N), users = Array.from({ length: N }, () => []);
    for (let i = 0; i < N; i++) {
      if (!live[i]) continue;
      if (g.a[i] >= 0 && !(g.fb[i] & 1)) { indeg[i]++; users[g.a[i]].push(i); }
      if (g.b[i] >= 0 && !(g.fb[i] & 2)) { indeg[i]++; users[g.b[i]].push(i); }
    }
    const order = [];
    for (let i = 0; i < N; i++) if (live[i] && indeg[i] === 0) order.push(i);
    for (let h = 0; h < order.length; h++)
      for (const u of users[order[h]]) if (--indeg[u] === 0) order.push(u);
    const nLive = live.reduce((s, v) => s + v, 0);
    if (order.length !== nLive) throw new Error('combinational loop in netlist');

    const map = new Int32Array(N).fill(-1);
    order.forEach((old, i) => (map[old] = i));
    const op = new Uint8Array(order.length), A = new Int32Array(order.length), Bv = new Int32Array(order.length);
    const mod = new Uint16Array(order.length), fb = new Uint8Array(order.length);
    order.forEach((old, i) => {
      op[i] = g.op[old]; mod[i] = g.mod[old]; fb[i] = g.fb[old];
      A[i] = g.a[old] >= 0 ? map[g.a[old]] : 0;
      Bv[i] = g.b[old] >= 0 ? map[g.b[old]] : 0;
    });
    let first = 0;                                   // first gate that actually needs evaluating
    while (first < op.length && op[first] <= OP.IN) first++;
    const counts = {};
    for (let i = 0; i < op.length; i++) counts[OP_NAME[op[i]]] = (counts[OP_NAME[op[i]]] || 0) + 1;
    const remap = o => Object.fromEntries(Object.entries(o).map(([k, v]) => [k, map[v]]));
    return {
      op, A, B: Bv, first, size: op.length, counts, mod, fb, modNames: g.modNames.slice(),
      flipflops: g.regs.filter(r => live[r.q]).length,
      inputs: remap(g.inputs), outputs: remap(g.outputs),
    };
  }

  class Sim {
    constructor(c) {
      this.c = c;
      this.v = new Uint8Array(c.size);
      this.v[c.op.indexOf(OP.C1)] = 1;
      this.cycles = 0;
    }
    set(name, val) { this.v[this.c.inputs[name]] = val ? 1 : 0; }
    get(name) { return this.v[this.c.outputs[name]]; }
    pass() {
      const { op, A, B, size, first } = this.c, v = this.v;
      for (let i = first; i < size; i++) {
        switch (op[i]) {
          case 3: v[i] = v[A[i]] ^ 1; break;
          case 4: v[i] = v[A[i]] & v[B[i]]; break;
          case 5: v[i] = v[A[i]] | v[B[i]]; break;
          case 6: v[i] = v[A[i]] ^ v[B[i]]; break;
          case 7: v[i] = (v[A[i]] & v[B[i]]) ^ 1; break;
          case 8: v[i] = (v[A[i]] | v[B[i]]) ^ 1; break;
          case 9: v[i] = v[A[i]] ^ v[B[i]] ^ 1; break;
        }
      }
    }
    clock() {                     // one full clock period: rising edge, then falling edge
      this.set('clk', 1); this.pass();
      this.set('clk', 0); this.pass();
      this.cycles++;
    }
  }

  const api = { OP, OP_NAME, Builder, buildGame, compile, Sim, shapeTable, W, H };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.GateBlocks = api;
})(this);
