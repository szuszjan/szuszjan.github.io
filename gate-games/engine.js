/* Gate engine — netlist builder + simulator for games built ONLY from 2-input logic gates.
 *
 * Primitive cells: NOT, AND, OR, XOR, NAND, NOR, XNOR (plus constant 0/1 and input pins).
 * Memory is made of gates too: every flip-flop is a master–slave pair of gated latches,
 * each latch = OR(AND(D, EN), AND(Q, NOT EN)) with Q fed back into itself.
 *
 * This file contains:
 *   1. Builder – a tiny netlist generator (constant folding, gate sharing, NOT-merging)
 *   2. compile – levelises the netlist into flat typed arrays for a fast simulator
 *   3. Sim     – evaluates the gates; one clock = two passes (clk=1, clk=0)
 * The games themselves are in games.js.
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
    eqBus(A, B) { return this.andN(A.map((x, i) => this.XNOR(x, B[i]))); }
    add(A, B) {                              // ripple-carry adder, same width as A
      let c = 0;
      return A.map((x, i) => { const y = B[i] || 0, t = this.XOR(x, y); const s = this.XOR(t, c); c = this.OR(this.AND(x, y), this.AND(t, c)); return s; });
    }
    sub(A, B) {                              // A − B, returns { d, borrow }
      let c = 1;
      const d = A.map((x, i) => { const y = this.NOT(B[i] || 0), t = this.XOR(x, y); const s = this.XOR(t, c); c = this.OR(this.AND(x, y), this.AND(t, c)); return s; });
      return { d, borrow: this.NOT(c) };
    }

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

  const api = { OP, OP_NAME, Builder, compile, Sim };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.GateEngine = api;
})(this);
