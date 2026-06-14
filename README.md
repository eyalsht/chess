<div align="center">

# ♟ Two Flags Chess AI Engine

**A tournament-grade game AI for the Two Flags chess variant — bitboards, alpha-beta search, and concurrent pondering, in pure Java.**

![Java](https://img.shields.io/badge/Java-25-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-3.x-C71A36?style=for-the-badge&logo=apache-maven&logoColor=white)
![Search](https://img.shields.io/badge/Search-Minimax%20%2B%20Alpha--Beta-2C3E50?style=for-the-badge)
![Pondering](https://img.shields.io/badge/Threading-Concurrent%20Pondering-2C3E50?style=for-the-badge)

<br/>

### 🎬 Interactive Game Replay Viewer

A zero-dependency, browser-based replay that animates any logged game — pawns advance, captures vanish from the board, and a live eval bar tracks the engine's assessment.

<a href="https://eyalsht.github.io/chess/replay/">
  <img src="assets/replay-preview.svg" alt="Two Flags Chess game replay viewer" width="760"/>
</a>

[**▶ Launch the live demo**](https://eyalsht.github.io/chess/replay/) &nbsp;·&nbsp; [Replay docs](#-game-replay-viewer)

</div>

---

## Table of Contents

- [Game Replay Viewer](#-game-replay-viewer)
- [Project Overview](#project-overview)
- [AI Engine](#ai-engine)
- [Object-Oriented Architecture](#object-oriented-architecture)
- [Performance](#performance)
- [Usage](#usage)
- [Build](#build)

---

## 🎬 Game Replay Viewer

The engine logs every tournament game as a compact move string. The replay viewer
turns that string back into a playable, animated game in the browser — no build
step, no dependencies, just open `replay/index.html`.

```
┌─ Paste a logged game ──────────────────────────────────────────────┐
│  e2e4(20) d7d5(10) e4d5(120) e7e6(95) d5e6(210) f7e6(60) ...        │
└────────────────────────────────────────────────────────────────────┘
                                  │
                                  ▼  parsed client-side
   ┌──────────────┐   ┌────────────────────┐   ┌────────────────────┐
   │  Eval bar     │   │   Animated board    │   │   Move list         │
   │  +2.6         │   │   pawns push / get   │   │   1. e2e4  d7d5     │
   │  ▓▓▓▓▓░░       │   │   captured & vanish  │   │   2. e4d5  e7e6 ◀   │
   └──────────────┘   └────────────────────┘   └────────────────────┘
```

**Features**

- **Reads the logs directly** — paste a `Move sequence` line straight from a
  tournament log. The `(eval)` annotations drive a live evaluation bar.
- **Faithful board logic** — move, capture, double-push, and **en passant**
  handling mirror `BitBoard.java`, so a captured pawn disappears from exactly
  the square it did in the real game.
- **Full playback controls** — first / previous / play-pause / next / last, a
  speed slider, a draggable scrubber, and keyboard shortcuts (`←` `→` `Space`).
- **Clickable move list** — jump to any ply; the current move stays highlighted.
- **Outcome detection** — recognizes a win by reaching the opponent's back rank
  or by capturing every enemy pawn, and shows a result banner.
- **Captured-pawn trays** and a modern, responsive dark theme.

**Run it locally**

```bash
# Any static file server works — no build required.
cd replay && python3 -m http.server 8000
# then open http://localhost:8000
```

Or simply double-click `replay/index.html`. Two verified sample games (a
promotion race and an en-passant finish) are bundled in the dropdown, or paste
your own from a log file.

---

## Project Overview

Two Flags Chess is a pawn-only chess variant in which a player wins by either advancing a pawn to the opponent's back rank or capturing all enemy pawns. The game is played over a TCP connection against a remote server, with strict per-game time controls.

This engine is built to compete in tournament settings: it manages its own clock, handles opponent validation and disqualification, supports multi-game tournament sessions, and logs game statistics automatically.

**Academic context:** University of Haifa — Advanced Algorithms and AI  
**Language:** Java 25 | **Build tool:** Maven

---

## AI Engine

### 1. Bitboard Representation

All board state is encoded in two 64-bit `long` integers — one for each color. Every move generation operation is a single bitwise expression, making the engine extremely cache-efficient and avoiding heap allocations in the hot path.

```java
// Single-push targets for white — one bitwise operation
public long whiteForwardMoves() {
    return (whitePawns << 8) & getEmptySquares();
}

// Double-pushes — restricted to rank 2, intermediate square must be empty
public long whiteDoublePushes() {
    long empty = getEmptySquares();
    long singlePush = (whitePawns << 8) & empty;
    return ((singlePush & 0x0000000000FF0000L) << 8) & empty;
}
```

En passant, captures, and double pushes are all generated as bitmask expressions. The `MoveGenerator` iterates these masks using `Long.numberOfTrailingZeros` to extract individual squares.

### 2. Iterative Deepening with Alpha-Beta Pruning

The search runs iterative deepening: it completes depth 1, then depth 2, and so on until the time budget is exhausted. The best move from the last fully completed iteration is always returned, guaranteeing a valid response even under time pressure.

```
Depth 1 -> Depth 2 -> ... -> Depth N (time limit reached)
           Best move from last completed depth is used
```

Alpha-beta pruning eliminates subtrees that provably cannot influence the result. With strong move ordering, this reduces the effective branching factor from approximately 8 to 2–3, enabling searches to reach 10–15 plies within typical time budgets.

```java
// Alpha-beta cutoff — prune when window collapses
if (alpha >= beta) {
    ttFlag = TranspositionTable.LOWER_BOUND;
    break;
}
```

### 3. Transposition Table

A 1,048,576-entry hash table caches previously evaluated positions. Each entry stores the search depth, a score, a flag (exact / lower bound / upper bound), the best move found, and a search-age timestamp for replacement decisions.

Positions are identified by Zobrist hashes — a 64-bit key built by XORing random values for each piece-square combination, side to move, and en passant file.

**Incremental hashing** updates the key after each move using six XOR operations, avoiding a full recomputation:

```java
public static long updateHash(long hash, int from, int to,
                               boolean isWhiteMove, int capturedSquare,
                               int oldEpSquare, int newEpSquare) {
    hash ^= PIECE_KEYS[movingColor][from];   // remove piece from source
    hash ^= PIECE_KEYS[movingColor][to];     // place piece at destination
    if (capturedSquare >= 0)
        hash ^= PIECE_KEYS[capturedColor][capturedSquare]; // remove captured
    hash ^= SIDE_TO_MOVE;                    // toggle side
    if (oldEpSquare >= 0) hash ^= EP_FILE_KEYS[oldEpSquare % 8];
    if (newEpSquare >= 0) hash ^= EP_FILE_KEYS[newEpSquare % 8];
    return hash;
}
```

### 4. Move Ordering

Before the alpha-beta loop, moves are scored and sorted to maximize pruning efficiency:

| Priority | Move Type       | Score     |
|----------|-----------------|-----------|
| 1        | TT best move    | 10,000    |
| 2        | Captures        | 1,000     |
| 3        | Advanced pushes | rank x 10 |

The transposition table move is searched first at every node, which is the single most effective move ordering technique.

### 5. Quiescence Search

At leaf nodes, rather than evaluating immediately, the engine continues searching capture-only moves to an additional depth of 6. This eliminates the horizon effect — the risk of evaluating a position just before an obvious capture is played.

The stand-pat score provides a lower bound: if the static evaluation already exceeds beta, the position is returned without searching captures.

### 6. Multi-Factor Static Evaluation

The evaluation function scores positions from White's perspective across several terms:

| Term           | Description                                                       | Weight       |
|----------------|-------------------------------------------------------------------|--------------|
| Material       | Pawn count differential                                           | 100 cp/pawn  |
| Advancement    | Non-linear rank bonus                                             | 0–120 cp     |
| Passed pawn    | No blocking or attacking opponent pawn ahead on same/adj. file    | 30–180 cp    |
| Connected pawn | Protected by or protecting a friendly pawn diagonally            | +15 cp       |
| Isolated pawn  | No friendly pawns on adjacent files                               | −20 cp       |
| Doubled pawn   | Multiple pawns on the same file                                   | −15 cp extra |
| Mobility       | Legal move count differential                                     | +5 cp/move   |

### 7. Pondering (Thinking on Opponent's Time)

After making a move, the engine queries the transposition table for the predicted opponent reply and immediately begins searching the resulting position on a background thread. When the opponent responds:

- **Ponder hit:** The predicted move was played. The search result is used directly or refined in the remaining time.
- **Ponder miss:** The search is aborted and a fresh search begins.
- **Ponder skip:** No TT entry exists or the predicted move is not legal; pondering is skipped.

```
Our move played
    -> TT probe: predicted opponent reply?
    -> Yes: launch background search on predicted position
    -> Opponent plays:
         Predicted  ->  PONDER HIT  (result reused)
         Different  ->  PONDER MISS (fresh search)
         No entry   ->  PONDER SKIP
```

Ponder statistics (hits / misses / skips) are reported at the end of each game.

### 8. Time Management

`TimeManager` allocates time per move based on remaining clock and estimated moves remaining. It enforces a safety buffer, a per-move ceiling, and a maximum fraction of remaining time to prevent time forfeiture.

```java
int movesRemaining = Math.max(10, ESTIMATED_GAME_LENGTH - movesPlayed);
long baseTime = (remainingTime - SAFETY_BUFFER_MS) / movesRemaining;
long maxTime  = (long)((remainingTime - SAFETY_BUFFER_MS) * MAX_TIME_FRACTION);
long allocated = Math.min(Math.min(baseTime, maxTime), MAX_MOVE_TIME_MS);
```

---

## Object-Oriented Architecture

The engine is structured around clean separation of concerns, with each class carrying a single responsibility. Dependencies are injected rather than constructed inline, and data-carrying objects are immutable where appropriate.

### Package Structure

```
Main.java                         Entry point; routes to interactive / single / tournament mode

ai/
  AIWorker.java                   Runnable background thread; owns the search lifecycle
  MiniMaxSearch.java              Iterative deepening alpha-beta with quiescence search
  Evaluator.java                  Pure static evaluation; no search logic
  MoveGenerator.java              Stateless bitboard move generation
  TranspositionTable.java         Fixed-size hash table with aging-based replacement
  ZobristHash.java                Static utility; incremental and full hash computation
  TimeManager.java                Clock tracking and per-move time allocation
  GameLogger.java                 Tournament logging and interesting-game detection

board/
  BitBoard.java                   Core bitboard state; all move generation primitives
  ChessBoard.java                 Facade: keeps BitBoard and DisplayBoard synchronized
  DisplayBoard.java               ASCII visualization layer; decoupled from logic

client/
  GameClient.java                 TCP socket wrapper; send/receive line protocol
  GameSession.java                Protocol handshake, setup parsing, time tracking

gameHelpers/
  GameConfiguration.java          Immutable DTO: player types and board setup
  GameContext.java                 Mutable game-state holder: color, move count, result
  GameInitializer.java             Constructs and wires AI, board, and logger for a game
  GameLauncher.java                CLI configuration menu; produces GameConfiguration
  TurnHandler.java                 Per-turn execution for both sides
  MoveValidator.java               Opponent move validation with retry and disqualification
  PlayerType.java                  Enum: HUMAN / AGENT
```

### Key Design Decisions

**Immutable Data Transfer Object — `GameConfiguration`**

Configuration is captured once at startup and never mutated. All fields are `final`, and validation occurs in the constructor, making invalid state unrepresentable.

```java
public final class GameConfiguration {
    private final PlayerType whitePlayer;
    private final PlayerType blackPlayer;
    private final String boardSetup;

    public GameConfiguration(PlayerType white, PlayerType black, String setup) {
        validateConfiguration(white, black, setup); // throws on invalid input
        this.whitePlayer = white;
        this.blackPlayer = black;
        this.boardSetup  = setup;
    }
}
```

**Mutable Game-State Container — `GameContext`**

In contrast to the configuration, `GameContext` tracks the evolving state of an active game (move count, result, color). Its mutability is intentional and scoped: it is created per-game and discarded when the game ends.

**Facade Pattern — `ChessBoard`**

`ChessBoard` wraps both `BitBoard` (used by the AI) and `DisplayBoard` (used for output) and keeps them synchronized after every move. Consumers reference only `ChessBoard`, remaining unaware of the internal split.

```java
public void applyMove(String move) {
    bitBoard.applyMove(move);
    displayBoard.syncFrom(bitBoard); // always in sync
}
```

**Dependency Injection — `GameInitializer`**

`GameInitializer` receives the session, transposition table, logger, and configuration via constructor. It constructs the `AIWorker` with the shared transposition table and starts the daemon thread. This design makes the wiring explicit and testable without hidden global state.

```java
public class GameInitializer {
    public GameInitializer(GameSession session, TranspositionTable tt,
                           GameLogger logger, GameConfiguration config) { ... }

    public AIWorker initializeAI(boolean weAreWhite) {
        AIWorker worker = new AIWorker(weAreWhite, transpositionTable);
        worker.setTotalTime((long) session.getTotalTime() * 60_000);
        Thread thread = new Thread(worker);
        thread.setDaemon(true);
        thread.start();
        return worker;
    }
}
```

**Single-Responsibility Decomposition**

Turn logic is split across three classes: `TurnHandler` executes moves, `MoveValidator` validates opponent input with retry and disqualification logic, and `GameContext` records state. None of these classes performs network I/O, board logic, or AI search — those are fully delegated.

**Concurrent `AIWorker`**

`AIWorker` implements `Runnable` and runs on a daemon thread for the duration of each game. It uses a `ReentrantLock` with two `Condition` variables (`newPositionAvailable` and `searchComplete`) to coordinate with the main thread without busy-waiting.

```java
// Main thread: signal a new position to search
lock.lock();
try {
    currentPosition.set(board.copy());
    bestMove.set(null);
    searching.set(true);
    newPositionAvailable.signal();
} finally {
    lock.unlock();
}

// Worker thread: signal when search is complete
lock.lock();
try {
    bestMove.set(move);
    searching.set(false);
    searchComplete.signalAll();
} finally {
    lock.unlock();
}
```

---

## Performance

| Metric                  | Value                                       |
|-------------------------|---------------------------------------------|
| Move generation         | < 1 µs per position (bitwise operations)    |
| Typical search depth    | 10–15 plies within a 3-second budget        |
| Alpha-beta pruning gain | ~60x over naive minimax with good ordering  |
| Transposition table     | 1,048,576 entries (~64 MB)                  |
| Hash update cost        | 6 XOR operations per move                   |
| Ponder hit rate         | 40–60% in competitive play                  |

---

## Usage

### Single Game

```bash
java -jar target/Chess-1.0-SNAPSHOT.jar <server-ip> <port>
```

### Tournament Mode

Plays multiple consecutive games and writes a structured log file.

```bash
java -jar target/Chess-1.0-SNAPSHOT.jar <ip> <port> <difficulty> <randomPlies> <gameCount> <logFile>

# Example: 20-game tournament at HARD difficulty
java -jar target/Chess-1.0-SNAPSHOT.jar 127.0.0.1 5000 HARD 2 20 results.log
```

### Interactive Mode

Launches a configuration menu before connecting, allowing selection of game mode and board setup.

```bash
java -jar target/Chess-1.0-SNAPSHOT.jar --interactive <ip> <port>
```

```
CHESS GAME - CONFIGURATION MENU
════════════════════════════════════════════════
  1. Human vs Agent
  2. Agent vs Agent
  3. Custom Setup
════════════════════════════════════════════════
```

---

## Build

Requires Java 25 and Maven 3.x.

```bash
mvn clean package
# Output: target/Chess-1.0-SNAPSHOT.jar
```

---

## Author

Eyal — Computer Science, University of Haifa
