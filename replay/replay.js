/*
 * Two Flags Chess — Game Replay Viewer
 *
 * Parses a game string copied straight from the engine's tournament log
 * (e.g. "e2e4(20) d7d5(10) e4d5(120) ...") and replays it move by move.
 * The board/capture/en-passant logic mirrors board/BitBoard.java exactly,
 * so pawns advance and disappear from the board precisely as they did in
 * the real game.
 */

// ---------------------------------------------------------------------------
// Sample games (verified legal) — selectable from the dropdown.
// ---------------------------------------------------------------------------
const SAMPLE_GAMES = {
  promotion:
    "e2e4(20) d7d5(10) e4d5(120) e7e6(95) d5e6(210) f7e6(60) d2d4(80) " +
    "e6e5(55) d4e5(180) c7c5(150) e5e6(260) c5c4(240) e6e7(400) c4c3(380) e7e8(10000)",
  enpassant:
    "a2a3(5) e7e5(-10) a3a4(0) e5e4(-25) d2d4(15) e4d3(-120) f2f3(-110) " +
    "d3e2(-260) f3f4(-300) e2e1(-10000)",
};

// ---------------------------------------------------------------------------
// Parsing
// ---------------------------------------------------------------------------
// Accepts tokens like "e2e4", "e2e4(120)" separated by any whitespace.
// Returns [{ move, from, to, eval }] where from/to are 0..63 (a1 = 0).
function parseGame(text) {
  const plies = [];
  const re = /([a-h][1-8])([a-h][1-8])(?:\((-?\d+)\))?/g;
  let m;
  while ((m = re.exec(text)) !== null) {
    plies.push({
      move: m[1] + m[2],
      from: toSquare(m[1]),
      to: toSquare(m[2]),
      eval: m[3] !== undefined ? parseInt(m[3], 10) : null,
    });
  }
  return plies;
}

function toSquare(sq) {
  const file = sq.charCodeAt(0) - 97; // 'a'
  const rank = sq.charCodeAt(1) - 49; // '1'
  return rank * 8 + file;
}

function squareName(i) {
  return String.fromCharCode(97 + (i % 8)) + (Math.floor(i / 8) + 1);
}

// ---------------------------------------------------------------------------
// Game simulation — mirrors BitBoard.applyMove. Builds a snapshot after each
// ply so stepping forward/back is just an array lookup.
// ---------------------------------------------------------------------------
function buildStates(plies) {
  // board[i] = 'W' | 'B' | null,  index 0 = a1 .. 63 = h8
  let board = new Array(64).fill(null);
  for (let f = 0; f < 8; f++) {
    board[8 + f] = "W"; // rank 2
    board[48 + f] = "B"; // rank 7
  }
  let epSquare = -1;

  const states = [
    {
      board: board.slice(),
      last: null,
      eval: null,
      captured: { W: [], B: [] }, // pawns removed from each side so far
      winner: null,
    },
  ];

  const captured = { W: [], B: [] };

  for (const ply of plies) {
    const { from, to } = ply;
    const fromRank = Math.floor(from / 8);
    const toRank = Math.floor(to / 8);
    const diff = Math.abs(toRank - fromRank);
    const isWhite = board[from] === "W";
    let capturedSquare = -1;
    let enPassant = false;

    board[from] = null;

    if (isWhite) {
      if (to === epSquare && (to % 8) !== (from % 8)) {
        capturedSquare = to - 8; // pawn captured en passant sits behind landing
        enPassant = true;
      } else if (board[to] === "B") {
        capturedSquare = to;
      }
      if (capturedSquare >= 0) {
        board[capturedSquare] = null;
        captured.B.push(capturedSquare);
      }
      board[to] = "W";
      epSquare = fromRank === 1 && diff === 2 ? from + 8 : -1;
    } else {
      if (to === epSquare && (to % 8) !== (from % 8)) {
        capturedSquare = to + 8;
        enPassant = true;
      } else if (board[to] === "W") {
        capturedSquare = to;
      }
      if (capturedSquare >= 0) {
        board[capturedSquare] = null;
        captured.W.push(capturedSquare);
      }
      board[to] = "B";
      epSquare = fromRank === 6 && diff === 2 ? from - 8 : -1;
    }

    // Win detection for the Two Flags variant.
    let winner = null;
    const whiteCount = board.filter((p) => p === "W").length;
    const blackCount = board.filter((p) => p === "B").length;
    if (board.slice(56, 64).includes("W")) winner = "White"; // reached rank 8
    else if (board.slice(0, 8).includes("B")) winner = "Black"; // reached rank 1
    else if (blackCount === 0) winner = "White"; // captured all black pawns
    else if (whiteCount === 0) winner = "Black";

    states.push({
      board: board.slice(),
      last: { from, to, color: isWhite ? "W" : "B", capturedSquare, enPassant },
      eval: ply.eval,
      captured: { W: captured.W.slice(), B: captured.B.slice() },
      winner,
    });

    if (winner) break;
  }

  return states;
}

// ---------------------------------------------------------------------------
// Viewer
// ---------------------------------------------------------------------------
class ReplayViewer {
  constructor() {
    this.plies = [];
    this.states = [];
    this.index = 0;
    this.playing = false;
    this.timer = null;

    this.boardEl = document.getElementById("board");
    this.evalFillEl = document.getElementById("eval-fill");
    this.evalLabelEl = document.getElementById("eval-label");
    this.moveListEl = document.getElementById("move-list");
    this.bannerEl = document.getElementById("banner");
    this.plyLabelEl = document.getElementById("ply-label");
    this.trayWEl = document.getElementById("tray-white");
    this.trayBEl = document.getElementById("tray-black");
    this.scrubber = document.getElementById("scrubber");

    this.buildBoardSquares();
    this.wireControls();
  }

  buildBoardSquares() {
    this.boardEl.innerHTML = "";
    this.squareEls = new Array(64);
    // Render rank 8 (top) down to rank 1 (bottom), files a..h.
    for (let rank = 7; rank >= 0; rank--) {
      for (let file = 0; file < 8; file++) {
        const idx = rank * 8 + file;
        const sq = document.createElement("div");
        sq.className =
          "square " + ((rank + file) % 2 === 0 ? "dark" : "light");
        sq.dataset.idx = idx;
        if (file === 0) {
          const r = document.createElement("span");
          r.className = "coord rank";
          r.textContent = rank + 1;
          sq.appendChild(r);
        }
        if (rank === 0) {
          const f = document.createElement("span");
          f.className = "coord file";
          f.textContent = String.fromCharCode(97 + file);
          sq.appendChild(f);
        }
        this.boardEl.appendChild(sq);
        this.squareEls[idx] = sq;
      }
    }
  }

  wireControls() {
    document.getElementById("btn-first").onclick = () => this.goTo(0);
    document.getElementById("btn-prev").onclick = () =>
      this.goTo(this.index - 1);
    document.getElementById("btn-next").onclick = () =>
      this.goTo(this.index + 1);
    document.getElementById("btn-last").onclick = () =>
      this.goTo(this.states.length - 1);
    document.getElementById("btn-play").onclick = () => this.togglePlay();

    this.scrubber.oninput = (e) => {
      this.pause();
      this.goTo(parseInt(e.target.value, 10));
    };

    document.getElementById("btn-load").onclick = () => {
      const txt = document.getElementById("game-input").value;
      this.loadGame(txt);
    };
    document.getElementById("sample-select").onchange = (e) => {
      const key = e.target.value;
      if (SAMPLE_GAMES[key]) {
        document.getElementById("game-input").value = SAMPLE_GAMES[key];
        this.loadGame(SAMPLE_GAMES[key]);
      }
    };

    document.addEventListener("keydown", (e) => {
      if (e.target.tagName === "TEXTAREA") return;
      if (e.key === "ArrowRight") this.goTo(this.index + 1);
      else if (e.key === "ArrowLeft") this.goTo(this.index - 1);
      else if (e.key === " ") {
        e.preventDefault();
        this.togglePlay();
      }
    });
  }

  loadGame(text) {
    const plies = parseGame(text);
    if (plies.length === 0) {
      this.bannerEl.textContent = "No valid moves found in input.";
      this.bannerEl.className = "banner error show";
      return;
    }
    this.plies = plies;
    this.states = buildStates(plies);
    this.index = 0;
    this.pause();
    this.scrubber.max = this.states.length - 1;
    this.renderMoveList();
    this.goTo(0);
  }

  renderMoveList() {
    this.moveListEl.innerHTML = "";
    // Group plies into full moves: "1. e2e4 d7d5"
    for (let i = 0; i < this.plies.length; i++) {
      if (i % 2 === 0) {
        const num = document.createElement("span");
        num.className = "move-num";
        num.textContent = i / 2 + 1 + ".";
        this.moveListEl.appendChild(num);
      }
      const cell = document.createElement("button");
      cell.className = "move-cell";
      cell.textContent = this.plies[i].move;
      cell.dataset.ply = i + 1; // state index this move produces
      cell.onclick = () => {
        this.pause();
        this.goTo(i + 1);
      };
      this.moveListEl.appendChild(cell);
    }
  }

  goTo(i) {
    i = Math.max(0, Math.min(i, this.states.length - 1));
    this.index = i;
    this.render();
    if (this.playing && i >= this.states.length - 1) this.pause();
  }

  togglePlay() {
    if (this.playing) this.pause();
    else this.play();
  }

  play() {
    if (this.index >= this.states.length - 1) this.goTo(0);
    this.playing = true;
    document.getElementById("btn-play").textContent = "⏸";
    const speed = parseInt(document.getElementById("speed").value, 10);
    this.timer = setInterval(() => {
      if (this.index >= this.states.length - 1) this.pause();
      else this.goTo(this.index + 1);
    }, speed);
  }

  pause() {
    this.playing = false;
    document.getElementById("btn-play").textContent = "▶";
    if (this.timer) clearInterval(this.timer);
    this.timer = null;
  }

  render() {
    const state = this.states[this.index];
    const board = state.board;

    for (let idx = 0; idx < 64; idx++) {
      const sq = this.squareEls[idx];
      const existing = sq.querySelector(".pawn");
      if (existing) existing.remove();
      sq.classList.remove("from", "to", "capture");

      if (board[idx]) {
        const pawn = document.createElement("div");
        pawn.className = "pawn " + (board[idx] === "W" ? "white" : "black");
        pawn.textContent = "♟";
        sq.appendChild(pawn);
      }
    }

    // Last-move highlight + capture marker.
    if (state.last) {
      this.squareEls[state.last.from].classList.add("from");
      this.squareEls[state.last.to].classList.add("to");
      const movedPawn = this.squareEls[state.last.to].querySelector(".pawn");
      if (movedPawn) {
        movedPawn.classList.remove("pop");
        void movedPawn.offsetWidth; // restart animation
        movedPawn.classList.add("pop");
      }
      if (state.last.capturedSquare >= 0) {
        this.squareEls[state.last.capturedSquare].classList.add("capture");
      }
    }

    this.renderEval(state.eval);
    this.renderTrays(state.captured);
    this.renderBanner(state);
    this.highlightMoveList();
    this.scrubber.value = this.index;
    this.plyLabelEl.textContent =
      this.index === 0
        ? "Start position"
        : `Move ${Math.ceil(this.index / 2)}${
            this.index % 2 === 1 ? " (White)" : " (Black)"
          } — ${this.plies[this.index - 1].move}`;
  }

  renderEval(cp) {
    if (cp === null || cp === undefined) {
      this.evalFillEl.style.height = "50%";
      this.evalLabelEl.textContent = "—";
      return;
    }
    // Logistic squashing so huge mate scores saturate near the ends.
    const frac = 1 / (1 + Math.exp(-cp / 400));
    this.evalFillEl.style.height = (frac * 100).toFixed(1) + "%";
    let label;
    if (Math.abs(cp) >= 9000) label = cp > 0 ? "+M" : "−M";
    else label = (cp > 0 ? "+" : "") + (cp / 100).toFixed(1);
    this.evalLabelEl.textContent = label;
  }

  renderTrays(captured) {
    // captured.B = black pawns white has taken; show them in white's tray.
    this.trayWEl.innerHTML = captured.B.map(() => '<span class="cap black">♟</span>').join("");
    this.trayBEl.innerHTML = captured.W.map(() => '<span class="cap white">♟</span>').join("");
  }

  renderBanner(state) {
    if (state.winner) {
      this.bannerEl.textContent = `🏁 ${state.winner} wins`;
      this.bannerEl.className = "banner win show";
    } else {
      this.bannerEl.className = "banner";
    }
  }

  highlightMoveList() {
    const cells = this.moveListEl.querySelectorAll(".move-cell");
    cells.forEach((c) => c.classList.remove("active"));
    if (this.index > 0) {
      const active = this.moveListEl.querySelector(
        `.move-cell[data-ply="${this.index}"]`
      );
      if (active) {
        active.classList.add("active");
        active.scrollIntoView({ block: "nearest" });
      }
    }
  }
}

// ---------------------------------------------------------------------------
// Boot
// ---------------------------------------------------------------------------
window.addEventListener("DOMContentLoaded", () => {
  const viewer = new ReplayViewer();
  const initial = SAMPLE_GAMES.promotion;
  document.getElementById("game-input").value = initial;
  viewer.loadGame(initial);
});
