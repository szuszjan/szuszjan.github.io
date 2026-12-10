/* Game library — every game is a netlist of 2-input gates built with GateEngine.Builder.
 * Common pins: inputs up/down/left/right/a/reset + clk, outputs px_<row>_<col> (16×32), score*, over.
 * Generator code runs once to wire gates; nothing here runs while a game is being played. */
(function (root) {
  'use strict';
  const E = root.GateEngine || require('./engine.js');
  const W = 16, H = 32, KEYS = ['up', 'down', 'left', 'right', 'a'];

  // ───────────────────────── shared building blocks ─────────────────────────
  function base() {
    const g = new E.Builder();
    g.section('wejścia');
    const k = {}; for (const n of KEYS) k[n] = g.input(n);
    const rstIn = g.input('reset');
    const prev = {}; for (const n of KEYS) prev[n] = g.reg('klawiatura');
    g.section('klawiatura');
    const e = {}; for (const n of KEYS) e[n] = g.AND(k[n], g.NOT(prev[n].q));   // rising-edge detectors
    const over = g.reg('stan gry'), started = g.reg('stan gry');
    g.section('stan gry');
    const rst = g.OR(rstIn, g.AND(over.q, e.a));                                // A after game over = new game
    const nrst = g.NOT(rst);
    const arr = x => Array.isArray(x) ? x : [x];
    const setR = (R, v) => g.setBus(arr(R), g.andBus(arr(v), nrst));
    for (const n of KEYS) setR(prev[n], k[n]);
    setR(started, 1);
    const B = { g, k, e, over, started, nrst, setR, start: g.NOT(started.q), overQ: over.q };
    B.run = g.AND(started.q, g.NOT(over.q));
    return B;
  }
  function lfsr(B) {                       // 16-bit XNOR LFSR, never reset (keeps randomness between games)
    const { g } = B, R = g.regBus(16, 'losowanie (LFSR)'), q = g.q(R);
    g.section('losowanie (LFSR)');
    const fb = g.XNOR(g.XNOR(g.XNOR(q[15], q[14]), q[12]), q[3]);
    g.setBus(R, [fb].concat(q.slice(0, 15)));
    return q;
  }
  function level3(B, bits, shift) {        // min(bits >> shift, 7)
    const { g } = B, hi = g.orN(bits.slice(shift + 3));
    return bits.slice(shift, shift + 3).map(b => g.OR(b, hi));
  }
  function ticker(B, lvl, table, name = 'tempo') {   // pulse every table[lvl] clocks
    const { g, setR } = B, R = g.regBus(7, name), q = g.q(R);
    g.section(name);
    const lim = g.rom(lvl, table, 7);
    const tick = g.eqBus(q, lim);
    setR(R, g.andBus(g.inc(q), g.NOT(tick)));
    return tick;
  }
  function autoRepeat(B, pairs, first, reload) {     // held key repeats: first after (128-first), then every (128-reload)
    const { g, setR } = B, R = g.regBus(7, 'klawiatura'), rep = g.q(R);
    g.section('klawiatura');
    const held = g.orN(pairs.map(p => p[0])), anyEdge = g.orN(pairs.map(p => p[1]));
    const full = g.andN(rep);
    const fire = g.AND(g.AND(held, full), g.NOT(anyEdge));
    const next = g.muxBus(anyEdge, g.muxBus(full, g.inc(rep), g.constBus(reload, 7)), g.constBus(first, 7));
    setR(R, g.andBus(next, held));
    return pairs.map(([k, e]) => g.OR(e, g.AND(k, fire)));
  }
  function counter(B, n, en, name) {
    const { g, setR } = B, R = g.regBus(n, name), q = g.q(R);
    g.section(name);
    setR(R, g.muxBus(en, q, g.inc(q)));
    return q;
  }
  function outputs(B, px, score, extra) {
    const { g } = B;
    g.section('ekran');
    for (let r = 0; r < H; r++) for (let c = 0; c < W; c++) g.output(`px_${r}_${c}`, px[r][c]);
    score.forEach((n, i) => g.output('score' + i, n));
    g.output('over', B.overQ);
    for (const [name, bus] of Object.entries(extra)) (Array.isArray(bus) ? bus : [bus]).forEach((n, i) => g.output(Array.isArray(bus) ? name + i : name, n));
    return g;
  }
  const grid = f => Array.from({ length: H }, (_, r) => Array.from({ length: W }, (_, c) => f(r, c)));

  // ═══════════════════════════════ 1. KLOCKI ═══════════════════════════════
  function shapeTable() {                  // 4×4 boxes, each rotation pushed up so box row 0 is never empty
    const base = [
      { n: 4, cells: [[1, 0], [1, 1], [1, 2], [1, 3]] }, { n: 2, cells: [[0, 0], [0, 1], [1, 0], [1, 1]] },
      { n: 3, cells: [[0, 1], [1, 0], [1, 1], [1, 2]] }, { n: 3, cells: [[0, 1], [0, 2], [1, 0], [1, 1]] },
      { n: 3, cells: [[0, 0], [0, 1], [1, 1], [1, 2]] }, { n: 3, cells: [[0, 0], [1, 0], [1, 1], [1, 2]] },
      { n: 3, cells: [[0, 2], [1, 0], [1, 1], [1, 2]] },
    ];
    const table = new Array(32).fill(0);
    base.forEach((p, t) => {
      let cells = p.cells;
      for (let rot = 0; rot < 4; rot++) {
        const top = Math.min(...cells.map(c => c[0]));
        let m = 0;
        for (const [r, c] of cells) m |= 1 << ((r - top) * 4 + (c + (p.n === 2 ? 1 : 0)));
        table[t | (rot << 3)] = m;
        cells = cells.map(([r, c]) => [c, p.n - 1 - r]);
      }
    });
    return table;
  }

  function buildKlocki() {
    const B = base(), { g, k, e, setR, nrst } = B;
    const EW = 24, EH = 36;                      // board + 4 wall columns each side + 4 floor rows
    const board = []; for (let r = 0; r < H; r++) board.push(g.regBus(W, 'pamięć planszy'));
    const PS = 'rejestry klocka';
    const rActive = g.reg(PS);
    const rType = g.regBus(3, PS), rRot = g.regBus(2, PS), rX = g.regBus(5, PS), rY = g.regBus(6, PS);
    const rPhase = g.regBus(2, 'licznik fazy');
    const RQ = 'kolejka ruchów';
    const rPd = g.reg(RQ), rHd = g.reg(RQ), rPrt = g.reg(RQ), rPl = g.reg(RQ), rPr = g.reg(RQ);
    const rGrav = g.regBus(8, 'grawitacja'), rLines = g.regBus(10, 'licznik linii');
    const lf = lfsr(B);

    const Bq = board.map(row => g.q(row));
    const active = rActive.q, over = B.overQ;
    const type = g.q(rType), rot = g.q(rRot), X = g.q(rX), Y = g.q(rY);
    const phase = g.q(rPhase), grav = g.q(rGrav), lines = g.q(rLines);
    g.section(PS);
    const run = g.AND(active, g.NOT(over));

    g.section('licznik fazy');
    const [ph0, ph1, ph2, ph3] = g.decoder(phase, 4);   // 0 down, 1 rotate, 2 left, 3 right
    const [evL, evR] = autoRepeat(B, [[k.left, e.left], [k.right, e.right]], 0, 100);

    g.section('grawitacja');
    const hiLines = g.orN(lines.slice(5));
    const ge1 = g.orN([lines[3], lines[4], hiLines]), ge2 = g.OR(lines[4], hiLines);
    const ge3 = g.OR(g.AND(lines[3], lines[4]), hiLines);
    const tick = g.andN([g.andN(grav.slice(0, 5)), g.OR(grav[5], ge3), g.OR(grav[6], ge2), g.OR(grav[7], ge1)]);
    const softTick = g.AND(k.down, g.andN(grav.slice(0, 4)));

    g.section(RQ);
    const pdIn = g.orN([rPd.q, tick, softTick]);
    const reqRot = g.OR(rPrt.q, e.a), reqL = g.OR(rPl.q, evL), reqR = g.OR(rPr.q, evR);
    const doDown = g.AND(ph0, g.OR(pdIn, rHd.q));
    const doRot = g.AND(ph1, reqRot), doL = g.AND(ph2, reqL), doR = g.AND(ph3, reqR);
    const req = g.AND(run, g.orN([doDown, doRot, doL, doR]));

    g.section('pozycja kandydata');
    const cY = g.muxBus(ph0, Y, g.inc(Y));
    const cRot = g.muxBus(ph1, rot, g.inc(rot));
    const cX = g.muxBus(ph2, g.muxBus(ph3, X, g.inc(X)), g.dec(X));

    g.section('ROM kształtów');
    const table = shapeTable();
    const curMask = g.rom(type.concat(rot), table, 16);
    const candMask = g.rom(type.concat(cRot), table, 16);

    g.section('detektor kolizji');
    const cCol = g.decoder(cX, EW), cRow = g.decoder(cY, EH);
    const srow = [];
    for (let kk = 0; kk < 4; kk++) {
      srow.push([]);
      for (let ee = 0; ee < EW; ee++) {
        const t = [];
        for (let j = 0; j < 4; j++) if (ee - j >= 0) t.push(g.AND(candMask[kk * 4 + j], cCol[ee - j]));
        srow[kk].push(g.orN(t));
      }
    }
    const hits = [];
    for (let r = 0; r < EH; r++) for (let ee = 0; ee < EW; ee++) {
      const t = [];
      for (let kk = 0; kk < 4; kk++) if (r - kk >= 0) t.push(g.AND(cRow[r - kk], srow[kk][ee]));
      const solid = (r >= H || ee < 4 || ee >= 4 + W) ? 1 : Bq[r][ee - 4];
      hits.push(g.AND(g.orN(t), solid));
    }
    const collide = g.orN(hits);

    g.section('rysowanie klocka');
    const col = g.decoder(X, EW), row = g.decoder(Y, H);
    const prow = [];
    for (let kk = 0; kk < 4; kk++) {
      prow.push([]);
      for (let c = 0; c < W; c++) {
        const t = [];
        for (let j = 0; j < 4; j++) t.push(g.AND(curMask[kk * 4 + j], col[c + 4 - j]));
        prow[kk].push(g.orN(t));
      }
    }
    const cell = grid((r, c) => {
      const t = [];
      for (let kk = 0; kk < 4; kk++) if (r - kk >= 0) t.push(g.AND(row[r - kk], prow[kk][c]));
      return g.AND(g.orN(t), active);
    });

    g.section(PS);
    const commit = g.AND(req, g.NOT(collide));
    const lock = g.AND(g.AND(run, doDown), collide);

    g.section('kasowanie linii');
    const B1 = Bq.map((rowB, r) => rowB.map((b, c) => g.OR(b, g.AND(lock, cell[r][c]))));
    const full = B1.map(rowB => g.andN(rowB));
    const below = new Array(H);
    below[H - 1] = full[H - 1];
    for (let r = H - 2; r >= 0; r--) below[r] = g.OR(full[r], below[r + 1]);
    const anyFull = below[0];
    for (let r = 0; r < H; r++) for (let c = 0; c < W; c++)
      g.setD(board[r][c], g.AND(g.MUX(below[r], B1[r][c], r > 0 ? B1[r - 1][c] : 0), nrst));

    g.section('losowanie (LFSR)');
    const spawn = g.andN([g.NOT(active), g.NOT(anyFull), g.NOT(over)]);
    const l3 = lf.slice(0, 3), is7 = g.andN(l3);
    const rnd = g.muxBus(is7, l3, [lf[3], lf[4], 0]);

    g.section(PS);
    setR(rType, g.muxBus(spawn, type, rnd));
    setR(rRot, g.muxBus(spawn, g.muxBus(commit, rot, cRot), [0, 0]));
    setR(rX, g.muxBus(spawn, g.muxBus(commit, X, cX), g.constBus(10, 5)));
    setR(rY, g.muxBus(spawn, g.muxBus(commit, Y, cY), g.constBus(0, 6)));
    setR(rActive, g.OR(g.AND(active, g.NOT(lock)), spawn));
    g.section('stan gry');
    setR(B.over, g.OR(over, g.AND(lock, g.eqConst(Y, 0))));
    g.section('licznik fazy');
    setR(rPhase, g.inc(phase));
    g.section(RQ);
    setR(rPd, g.AND(pdIn, g.NOT(ph0)));
    setR(rHd, g.AND(g.OR(rHd.q, g.AND(e.up, run)), g.NOT(lock)));
    setR(rPrt, g.AND(reqRot, g.NOT(ph1)));
    setR(rPl, g.AND(reqL, g.NOT(ph2)));
    setR(rPr, g.AND(reqR, g.NOT(ph3)));
    g.section('grawitacja');
    setR(rGrav, g.inc(grav));
    g.section('licznik linii');
    setR(rLines, g.muxBus(anyFull, lines, g.inc(lines)));

    return outputs(B, grid((r, c) => g.OR(Bq[r][c], cell[r][c])), lines,
      { x: X, y: Y, rot, type, phase, active, collide, lock });
  }

  // ═══════════════════════════════ 2. WĄŻ ═══════════════════════════════
  // Every cell stores how many more moves it stays part of the snake (6 bits).
  // The head cell gets the snake's length, every other cell counts down by one per move.
  function buildWaz() {
    const B = base(), { g, k, setR, start } = B;
    const lf = lfsr(B);
    const life = grid(() => g.regBus(6, 'ciało węża'));
    const P = 'głowa i kierunek';
    const rHx = g.regBus(4, P), rHy = g.regBus(5, P), rDir = g.regBus(2, P), rNd = g.regBus(2, P), rLen = g.regBus(6, P);
    const F = 'jabłko';
    const rFx = g.regBus(4, F), rFy = g.regBus(5, F), rFv = g.reg(F);
    const rScore = g.regBus(10, 'wynik'), rBlink = g.regBus(7, 'miganie');
    const L = grid((r, c) => g.q(life[r][c]));
    const hx = g.q(rHx), hy = g.q(rHy), dir = g.q(rDir), len = g.q(rLen), fx = g.q(rFx), fy = g.q(rFy), fv = rFv.q;
    const score = g.q(rScore), blinkC = g.q(rBlink);
    const run = B.run;

    g.section(P);
    const keysDir = [k.up, k.right, k.down, k.left];    // 0 up, 1 right, 2 down, 3 left
    let nd = g.q(rNd);
    for (let i = 0; i < 4; i++) {
      const take = g.AND(keysDir[i], g.NOT(g.eqConst(dir, (i + 2) & 3)));   // no turning back into yourself
      nd = g.muxBus(take, nd, g.constBus(i, 2));
    }
    const tick = ticker(B, level3(B, score, 2), [100, 88, 78, 68, 60, 52, 46, 40]);
    g.section(P);
    const move = g.AND(tick, run);
    const [du, dr, dd, dl] = g.decoder(nd, 4);
    const nhx = g.muxBus(dr, g.muxBus(dl, hx, g.dec(hx)), g.inc(hx));    // edges wrap around
    const nhy = g.muxBus(dd, g.muxBus(du, hy, g.dec(hy)), g.inc(hy));

    g.section('kolizja z ciałem');
    const ry = g.decoder(nhy, H), cx = g.decoder(nhx, W);
    const head = grid((r, c) => g.AND(ry[r], cx[c]));
    const nz = grid((r, c) => g.orN(L[r][c]));
    const hitSelf = g.orN(head.flat().map((h, i) => g.AND(h, g.orN(L[i >> 4][i & 15].slice(1)))));   // life ≥ 2
    g.section(F);
    const eat = g.andN([fv, g.eqBus(nhx, fx), g.eqBus(nhy, fy)]);
    g.section(P);
    const die = g.AND(move, hitSelf), step = g.AND(move, g.NOT(hitSelf));
    const grow = g.AND(step, eat);
    const lenNext = g.muxBus(g.AND(grow, g.NOT(g.andN(len))), len, g.inc(len));

    g.section('ciało węża');
    const decAll = g.AND(step, g.NOT(eat));
    for (let r = 0; r < H; r++) for (let c = 0; c < W; c++) {
      const v = L[r][c];
      const dn = g.muxBus(g.AND(decAll, nz[r][c]), v, g.dec(v));
      setR(life[r][c], g.muxBus(g.AND(step, head[r][c]), dn, lenNext));
    }

    g.section(F);
    const cfx = lf.slice(0, 4), cfy = lf.slice(4, 9);
    const fr = g.decoder(cfy, H), fc = g.decoder(cfx, W);
    const busy = g.OR(g.orN(nz.flat().map((n, i) => g.AND(n, g.AND(fr[i >> 4], fc[i & 15])))), g.AND(g.eqBus(cfx, hx), g.eqBus(cfy, hy)));
    const place = g.andN([run, g.NOT(fv), g.NOT(busy)]);
    setR(rFx, g.muxBus(place, fx, cfx));
    setR(rFy, g.muxBus(place, fy, cfy));
    setR(rFv, g.OR(g.AND(fv, g.NOT(grow)), place));

    g.section(P);
    setR(rHx, g.muxBus(start, g.muxBus(step, hx, nhx), g.constBus(8, 4)));
    setR(rHy, g.muxBus(start, g.muxBus(step, hy, nhy), g.constBus(24, 5)));
    setR(rDir, g.muxBus(start, g.muxBus(step, dir, nd), [0, 0]));
    setR(rNd, g.muxBus(start, nd, [0, 0]));
    setR(rLen, g.muxBus(start, lenNext, g.constBus(3, 6)));
    g.section('stan gry');
    setR(B.over, g.OR(B.overQ, die));
    g.section('wynik');
    setR(rScore, g.muxBus(grow, score, g.inc(score)));
    g.section('miganie');
    setR(rBlink, g.inc(blinkC));

    g.section('ekran');
    const blink = blinkC[6];
    const hr = g.decoder(hy, H), hc = g.decoder(hx, W);
    const showBody = g.OR(blink, g.NOT(B.overQ)), showFood = g.AND(fv, g.OR(blink, B.overQ));
    const ar = g.decoder(fy, H), ac = g.decoder(fx, W);
    const px = grid((r, c) => g.OR(
      g.AND(g.OR(nz[r][c], g.AND(g.AND(hr[r], hc[c]), B.started.q)), showBody),
      g.AND(showFood, g.AND(ar[r], ac[c]))));
    return outputs(B, px, score, { hx, hy, dir, len, fx, fy, fv, tick });
  }

  // ═══════════════════════════════ 3. CEGŁY ═══════════════════════════════
  function buildCegly() {
    const B = base(), { g, k, e, setR, start } = B;
    const lf = lfsr(B);
    const R0 = 3, NR = 6;                                  // brick rows 3..8
    const gone = []; for (let r = 0; r < NR; r++) gone.push(g.regBus(W, 'ściana cegieł'));
    const P = 'piłka', Q = 'paletka';
    const rP = g.regBus(4, Q), rBx = g.regBus(4, P), rBy = g.regBus(5, P), rDx = g.reg(P), rDy = g.reg(P), rHeld = g.reg(P);
    const rLives = g.regBus(2, 'życia'), rScore = g.regBus(10, 'wynik'), rBlink = g.regBus(7, 'miganie');
    const p = g.q(rP), bx = g.q(rBx), by = g.q(rBy), dx = rDx.q, dy = rDy.q, held = rHeld.q;   // dx=1 left, dy=1 up
    const lives = g.q(rLives), score = g.q(rScore), blinkC = g.q(rBlink);
    const G = gone.map(row => g.q(row));
    const run = B.run;

    const [evL, evR] = autoRepeat(B, [[k.left, e.left], [k.right, e.right]], 60, 114);
    g.section(Q);
    const pL = g.AND(g.AND(evL, run), g.NOT(g.eqConst(p, 0))), pR = g.AND(g.AND(evR, run), g.NOT(g.eqConst(p, 12)));
    const pNext = g.muxBus(start, g.muxBus(pL, g.muxBus(pR, p, g.inc(p)), g.dec(p)), g.constBus(6, 4));
    setR(rP, pNext);

    const tick = ticker(B, level3(B, score, 4), [40, 36, 33, 30, 27, 24, 21, 19]);
    g.section(P);
    const step = g.andN([tick, run, g.NOT(held)]);
    const launch = g.andN([run, held, g.OR(e.a, e.up)]);
    const flipX = g.MUX(dx, g.eqConst(bx, 15), g.eqConst(bx, 0));
    const dx1 = g.XOR(dx, flipX);
    const nx = g.muxBus(dx1, g.inc(bx), g.dec(bx));
    const dy1 = g.XOR(dy, g.AND(dy, g.eqConst(by, 1)));      // row 0 is the status line
    const ny = g.muxBus(dy1, g.inc(by), g.dec(by));
    const off = g.sub(nx, p);
    const onPad = g.andN([g.NOT(off.borrow), g.NOT(off.d[2]), g.NOT(off.d[3])]);
    const padHit = g.andN([g.NOT(dy1), g.eqConst(by, 29), onPad]);
    const miss = g.AND(step, g.eqConst(by, 31));

    g.section('ściana cegieł');
    const nyr = g.decoder(ny, H), nxc = g.decoder(nx, W);
    const hitCell = [];
    for (let r = 0; r < NR; r++) { hitCell.push([]); for (let c = 0; c < W; c++) hitCell[r].push(g.AND(nyr[R0 + r], nxc[c])); }
    const brickHit = g.AND(g.orN(hitCell.flat().map((h, i) => g.AND(h, g.NOT(G[i >> 4][i & 15])))), g.NOT(padHit));
    const smash = g.AND(step, brickHit);
    const cleared = g.andN(G.flat());
    for (let r = 0; r < NR; r++) for (let c = 0; c < W; c++)
      setR(gone[r][c], g.AND(g.OR(G[r][c], g.AND(smash, hitCell[r][c])), g.NOT(cleared)));

    g.section(P);
    const heldNext = g.orN([start, g.AND(held, g.NOT(launch)), miss, cleared]);
    const padDx = g.MUX(g.eqConst(off.d, 0), g.MUX(g.eqConst(off.d, 3), dx1, 0), 1);
    const sBx = g.muxBus(padHit, g.muxBus(brickHit, nx, bx), bx);   // straight up off the paddle: breaks the diagonal parity
    const sBy = g.muxBus(padHit, g.muxBus(brickHit, ny, by), g.constBus(28, 5));
    const sDy = g.MUX(padHit, g.MUX(brickHit, dy1, g.NOT(dy1)), 1);
    const sDx = g.MUX(padHit, dx1, padDx);
    setR(rBx, g.muxBus(heldNext, g.muxBus(step, bx, sBx), g.inc(pNext)));
    setR(rBy, g.muxBus(heldNext, g.muxBus(step, by, sBy), g.constBus(29, 5)));
    setR(rDy, g.MUX(heldNext, g.MUX(step, dy, sDy), 1));
    setR(rDx, g.MUX(launch, g.MUX(step, dx, sDx), lf[0]));
    setR(rHeld, heldNext);
    g.section('życia');
    const livesNext = g.muxBus(start, g.muxBus(miss, lives, g.dec(lives)), [1, 1]);
    setR(rLives, livesNext);
    g.section('stan gry');
    setR(B.over, g.OR(B.overQ, g.AND(miss, g.eqConst(lives, 1))));
    g.section('wynik');
    setR(rScore, g.muxBus(smash, score, g.inc(score)));
    g.section('miganie');
    setR(rBlink, g.inc(blinkC));

    g.section('ekran');
    const ballR = g.decoder(by, H), ballC = g.decoder(bx, W), padC = g.decoder(p, W);
    const showPad = g.OR(blinkC[6], g.NOT(B.overQ));
    const lifeOn = [g.OR(lives[0], lives[1]), lives[1], g.AND(lives[0], lives[1])];
    const px = grid((r, c) => {
      const t = [g.AND(ballR[r], ballC[c])];
      if (r >= R0 && r < R0 + NR) t.push(g.NOT(G[r - R0][c]));
      if (r === 30) t.push(g.AND(showPad, g.orN([0, 1, 2, 3].filter(j => c - j >= 0).map(j => padC[c - j]))));
      if (r === 0 && c >= 11 && (15 - c) % 2 === 0) t.push(lifeOn[(15 - c) / 2]);
      return g.orN(t);
    });
    return outputs(B, px, score, { p, bx, by, dx, dy, held, lives });
  }

  // ═══════════════════════════════ 4. UNIK ═══════════════════════════════
  function buildUnik() {
    const B = base(), { g, k, e, setR, start } = B;
    const lf = lfsr(B);
    const road = grid(() => g.reg('droga (rejestr przesuwny)'));
    const C = 'samochód';
    const rCx = g.regBus(4, C), rRow = g.regBus(2, 'generator przeszkód'), rScore = g.regBus(12, 'wynik'), rBlink = g.regBus(7, 'miganie');
    const Rq = grid((r, c) => road[r][c].q);
    const cx = g.q(rCx), rowC = g.q(rRow), score = g.q(rScore), blinkC = g.q(rBlink);
    const run = B.run;

    const [evL, evR] = autoRepeat(B, [[k.left, e.left], [k.right, e.right]], 60, 116);
    g.section(C);
    const mL = g.andN([evL, run, g.NOT(g.eqConst(cx, 1))]), mR = g.andN([evR, run, g.NOT(g.eqConst(cx, 12))]);
    setR(rCx, g.muxBus(start, g.muxBus(mL, g.muxBus(mR, cx, g.inc(cx)), g.dec(cx)), g.constBus(7, 4)));

    const lvl = level3(B, score, 6);
    const base_t = ticker(B, lvl, [56, 50, 44, 39, 34, 30, 26, 22]);
    const fast = g.AND(k.down, g.NOT(g.OR(lvl[2], g.AND(lvl[1], lvl[0]))));   // ↓ = gas (until level 3)
    const tick = g.AND(g.OR(base_t, g.AND(fast, g.andN(blinkC.slice(0, 4)))), run);

    g.section('generator przeszkód');
    const spawn = g.AND(tick, g.eqConst(rowC, 0));
    setR(rRow, g.muxBus(tick, rowC, g.inc(rowC)));
    const obst = (v, wide) => {               // x = 1..12, width 2 or 3
      const x = g.add(g.add(v.slice(0, 3).concat([0]), [0, 0, v[3], 0]), [1, 0, 0, 0]);
      const xh = g.decoder(x, W);
      return Array.from({ length: W }, (_, c) => g.orN([xh[c], c > 0 ? xh[c - 1] : 0, c > 1 ? g.AND(wide, xh[c - 2]) : 0]));
    };
    const o1 = obst(lf.slice(0, 4), lf[4]);
    const second = g.AND(g.OR(lvl[1], lvl[2]), lf[5]);
    const o2 = obst(lf.slice(8, 12), lf[12]);
    const newRow = o1.map((x, c) => g.AND(g.OR(x, g.AND(second, o2[c])), spawn));

    g.section('droga (rejestr przesuwny)');
    for (let r = 0; r < H; r++) for (let c = 0; c < W; c++) {
      const from = c === 0 || c === W - 1 ? 0 : (r === 0 ? newRow[c] : Rq[r - 1][c]);
      setR(road[r][c], g.MUX(tick, Rq[r][c], from));
    }

    g.section(C);
    const carC = g.decoder(cx, W);
    const at = (c, o) => (c - o >= 0 ? carC[c - o] : 0);
    const shape = [[1], [0, 1, 2], [1], [0, 2]];          // rows 28..31
    const car = grid((r, c) => r < 28 ? 0 : g.orN(shape[r - 28].map(o => at(c, o))));
    const crash = g.AND(B.started.q, g.orN(car.flat().map((x, i) => g.AND(x, Rq[i >> 4][i & 15]))));
    g.section('stan gry');
    setR(B.over, g.OR(B.overQ, crash));
    g.section('wynik');
    setR(rScore, g.muxBus(tick, score, g.inc(score)));
    g.section('miganie');
    setR(rBlink, g.inc(blinkC));

    g.section('ekran');
    const sc = g.decoder(rowC, 4);
    const showCar = g.OR(blinkC[5], g.NOT(B.overQ));
    const px = grid((r, c) => {
      if (c === 0 || c === W - 1) return g.orN([0, 1, 2, 3].filter(s => ((r - s) & 3) < 2).map(s => sc[s]));   // moving kerb
      return g.OR(Rq[r][c], g.AND(car[r][c], showCar));
    });
    return outputs(B, px, score, { cx, row: rowC, crash, tick });
  }

  // ─────────────────────────────── catalogue ───────────────────────────────
  const dirFmt = v => ['↑', '→', '↓', '←'][v];
  const GAMES = [
    { id: 'klocki', name: 'Klocki', build: buildKlocki, scoreBits: 10, scoreName: 'linie',
      blurb: 'Spadające klocki: 7 kształtów w pamięci ROM, detektor kolizji ze ścianami, kasowanie pełnych linii.',
      keys: { left: 'ruch', right: 'ruch', down: 'szybciej', up: 'zrzut', a: 'obrót' },
      regs: [['X', 'x', 5, v => v - 4], ['Y', 'y', 6], ['obrót', 'rot', 2], ['typ', 'type', 3, v => 'IOTSZJL'[v] || '?'],
             ['faza', 'phase', 2, v => ['dół', 'obrót', 'lewo', 'prawo'][v]]],
      flags: [['aktywny', 'active'], ['kolizja', 'collide']],
      how: 'Licznik fazy co takt wybiera inny ruch: w dół, obrót, w lewo, w prawo. Układ liczy pozycję kandydata, nakłada kształt z ROM-u na planszę ze ścianami i podłogą i bramkami AND sprawdza, czy coś się pokrywa. Pełny wiersz wykrywa drzewo AND z 16 wejść, a łańcuch OR przesuwa wiersze nad nim w dół.' },
    { id: 'waz', name: 'Wąż', build: buildWaz, scoreBits: 10, scoreName: 'jabłka',
      blurb: 'Wąż na planszy bez ścian: każde pole pamięta, ile ruchów jeszcze będzie częścią ciała.',
      keys: { left: 'skręt', right: 'skręt', up: 'skręt', down: 'skręt', a: 'nowa gra' },
      regs: [['głowa X', 'hx', 4], ['głowa Y', 'hy', 5], ['kierunek', 'dir', 2, dirFmt], ['długość', 'len', 6],
             ['jabłko X', 'fx', 4], ['jabłko Y', 'fy', 5]],
      flags: [['jabłko jest', 'fv'], ['krok', 'tick']],
      how: 'Każde z 512 pól ma 6-bitowy licznik. Głowa zapisuje w nowym polu długość węża, a wszystkie pozostałe pola co ruch odejmują 1 — ogon znika sam. Po zjedzeniu jabłka liczniki stoją jeden ruch, więc wąż rośnie. Jabłko losuje LFSR, a układ powtarza losowanie, dopóki trafia na ciało.' },
    { id: 'cegly', name: 'Cegły', build: buildCegly, scoreBits: 10, scoreName: 'cegły',
      blurb: 'Odbijanie piłki paletką i rozbijanie ściany cegieł. Trzy życia, coraz szybsza piłka.',
      keys: { left: 'paletka', right: 'paletka', up: 'start piłki', a: 'start piłki' },
      regs: [['paletka', 'p', 4], ['piłka X', 'bx', 4], ['piłka Y', 'by', 5], ['życia', 'lives', 2]],
      flags: [['w lewo', 'dx'], ['w górę', 'dy'], ['na paletce', 'held']],
      how: 'Piłka to dwa rejestry pozycji i dwa bity kierunku. Komparatory sprawdzają ściany, odejmowanie pozycji paletki mówi, w którą jej część trafiła piłka, a dekoder pozycji wskazuje cegłę do skasowania. Gdy znikną wszystkie cegły, ściana odbudowuje się w jednym takcie.' },
    { id: 'unik', name: 'Unik', build: buildUnik, scoreBits: 12, scoreName: 'metry',
      blurb: 'Wyścig z omijaniem przeszkód: droga to rejestr przesuwny 32×16 przewijany w dół.',
      keys: { left: 'skręt', right: 'skręt', down: 'gaz', a: 'nowa gra' },
      regs: [['samochód', 'cx', 4], ['wiersz', 'row', 2]],
      flags: [['krok drogi', 'tick'], ['zderzenie', 'crash']],
      how: 'Droga to 512 przerzutników połączonych w rejestr przesuwny: co krok każdy wiersz przepisuje wiersz nad sobą. Co czwarty wiersz generator z LFSR-a i dekodera rysuje przeszkodę, a od 128 m czasem dwie. Zderzenie to OR iloczynów pikseli samochodu i drogi.' },
  ];

  const api = { GAMES, shapeTable, W, H };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.GateGames = api;
})(this);
