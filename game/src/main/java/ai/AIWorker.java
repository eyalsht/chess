package ai;

import board.BitBoard;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.Condition;

/**
 * Background AI worker thread that continuously searches for the best move.
 * Can be interrupted when a new position is provided or when a move is needed.
 */
public class AIWorker implements Runnable {

    private final MiniMaxSearch search;
    private final TimeManager timeManager;

    // Thread control
    private final AtomicBoolean running;
    private final AtomicBoolean searching;
    private final ReentrantLock lock;
    private final Condition newPositionAvailable;
    private final Condition searchComplete;

    // Current position and results
    private final AtomicReference<BitBoard> currentPosition;
    private final AtomicReference<MoveGenerator.Move> bestMove;
    private volatile int currentDepth;
    private volatile boolean weAreWhite;

    // Pondering state
    private volatile boolean pondering;
    private volatile String ponderMoveStr;

    // Saved stats from real search (ponder overwrites search internals)
    private volatile int savedBestScore;
    private volatile long savedNodesSearched;
    private volatile int savedDepth;

    // Ponder statistics
    private volatile int ponderHits;
    private volatile int ponderMisses;
    private volatile int ponderSkips;

    // Search parameters
    private static final int MAX_DEPTH = 30;
    private static final long DEFAULT_TIME_MS = 5000;

    public AIWorker(boolean weAreWhite) {
        this(weAreWhite, new TranspositionTable());
    }

    public AIWorker(boolean weAreWhite, TranspositionTable sharedTable) {
        this.search = new MiniMaxSearch(sharedTable);
        this.timeManager = new TimeManager(30 * 60 * 1000); // Default 30 minutes
        this.weAreWhite = weAreWhite;

        this.running = new AtomicBoolean(true);
        this.searching = new AtomicBoolean(false);
        this.lock = new ReentrantLock();
        this.newPositionAvailable = lock.newCondition();
        this.searchComplete = lock.newCondition();

        this.currentPosition = new AtomicReference<>(null);
        this.bestMove = new AtomicReference<>(null);
        this.currentDepth = 0;
    }

    @Override
    public void run() {
        while (running.get()) {
            BitBoard position = null;

            lock.lock();
            try {
                // Wait for a new position
                while (running.get() && currentPosition.get() == null) {
                    try {
                        newPositionAvailable.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }

                if (!running.get()) {
                    break;
                }

                position = currentPosition.getAndSet(null);
                if (position == null) {
                    continue;
                }

                searching.set(true);
            } finally {
                lock.unlock();
            }

            // ===== PHASE 1: Real Search =====
            try {
                long timeForMove = timeManager.getTimeForMove();
                System.err.println("AI thinking for " + timeForMove + "ms...");

                MoveGenerator.Move move = search.search(position, MAX_DEPTH, timeForMove);

                // Save real search stats BEFORE ponder could overwrite them
                savedBestScore = search.getBestScore();
                savedNodesSearched = search.getNodesSearched();
                savedDepth = search.getCurrentDepth();

                lock.lock();
                try {
                    bestMove.set(move);
                    currentDepth = savedDepth;
                    searching.set(false);
                    searchComplete.signalAll();
                } finally {
                    lock.unlock();
                }

                // ===== PHASE 2: Ponder Search =====
                if (running.get() && move != null && currentPosition.get() == null) {
                    doPonder(position, move);
                }

            } catch (Exception e) {
                System.err.println("AI search error: " + e.getMessage());
                e.printStackTrace();
                lock.lock();
                try {
                    searching.set(false);
                    searchComplete.signalAll();
                } finally {
                    lock.unlock();
                }
            }
        }
    }

    /**
     * Start a ponder search: predict opponent's reply and search the resulting position.
     * Populates the TT with entries useful for our next real search.
     * Runs until interrupted by updatePosition() calling search.abort(), or until
     * the position is terminal / no prediction is available.
     *
     * @param positionBeforeOurMove The position we just searched
     * @param ourMove The move we chose
     */
    private void doPonder(BitBoard positionBeforeOurMove, MoveGenerator.Move ourMove) {
        // Step 1: Apply our move to get the position the opponent faces
        BitBoard afterOurMove = positionBeforeOurMove.copy();
        afterOurMove.applyMove(ourMove.from, ourMove.to);

        // Step 2: Check if the game is already over after our move
        if (afterOurMove.checkWinStatus() != 0) {
            return;
        }

        // Step 3: Look up the TT for the opponent's expected response
        long hashAfterOurMove = ZobristHash.computeHash(afterOurMove);
        TranspositionTable.TTEntry ttEntry = search.getTransTable().probe(hashAfterOurMove);

        if (ttEntry == null || !ttEntry.hasMove()) {
            ponderSkips++;
            System.err.println("Ponder: no TT entry for opponent position, skipping");
            return;
        }

        MoveGenerator.Move predictedOpponentMove = ttEntry.getMove();

        // Step 4: Verify the predicted move is legal
        java.util.List<MoveGenerator.Move> legalMoves = MoveGenerator.generateMoves(afterOurMove);
        boolean isLegal = false;
        for (MoveGenerator.Move legal : legalMoves) {
            if (legal.from == predictedOpponentMove.from && legal.to == predictedOpponentMove.to) {
                isLegal = true;
                break;
            }
        }

        if (!isLegal) {
            ponderSkips++;
            System.err.println("Ponder: predicted move " + predictedOpponentMove.toAlgebraic() + " is not legal, skipping");
            return;
        }

        // Step 5: Apply predicted opponent move to get the ponder position
        BitBoard ponderPosition = afterOurMove.copy();
        ponderPosition.applyMove(predictedOpponentMove.from, predictedOpponentMove.to);

        if (ponderPosition.checkWinStatus() != 0) {
            return;
        }

        // Step 6: Set pondering state (order matters: ponderMoveStr before pondering for visibility)
        ponderMoveStr = predictedOpponentMove.toAlgebraic();
        pondering = true;

        System.err.println("Ponder: searching after predicted opponent move " + ponderMoveStr);

        // Step 7: Run ponder search — aborted by search.abort() when updatePosition() is called.
        // Long.MAX_VALUE / 2 avoids overflow in time arithmetic inside search().
        search.search(ponderPosition, MAX_DEPTH, Long.MAX_VALUE / 2);

        System.err.println("Ponder: search ended (depth=" + search.getCurrentDepth()
                + ", nodes=" + search.getNodesSearched() + ")");

        pondering = false;
        ponderMoveStr = null;
    }

    /**
     * Update the position for the AI to think about.
     * Called after each move (ours or opponent's).
     * If pondering, aborts the ponder search and logs hit/miss.
     *
     * @param board New position to analyze
     * @param opponentMove The move that was just played (null if it's our first move)
     */
    public void updatePosition(BitBoard board, String opponentMove) {
        // Abort any running search (real or ponder) immediately.
        // search.abort() just sets a volatile boolean — safe without lock.
        if (pondering) {
            if (opponentMove != null && ponderMoveStr != null) {
                if (opponentMove.equals(ponderMoveStr)) {
                    ponderHits++;
                    System.err.println("*** PONDER HIT *** predicted: " + ponderMoveStr);
                } else {
                    ponderMisses++;
                    System.err.println("Ponder miss: predicted " + ponderMoveStr + ", actual " + opponentMove);
                }
            }
        }
        search.abort();

        lock.lock();
        try {
            // Store the new position
            currentPosition.set(board.copy());
            bestMove.set(null);
            currentDepth = 0;
            searching.set(true); // Mark searching so getBestMove waits for the new search

            // Wake up the worker thread
            newPositionAvailable.signal();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Get the best move found so far.
     * Blocks for up to maxWaitMs if no move is ready.
     *
     * @param maxWaitMs Maximum time to wait for a move
     * @return Best move in algebraic notation, or null if none found
     */
    public String getBestMove(long maxWaitMs) {
        lock.lock();
        try {
            long deadline = System.currentTimeMillis() + maxWaitMs;

            // Wait for search to complete or timeout
            while (searching.get() && System.currentTimeMillis() < deadline) {
                try {
                    long remaining = deadline - System.currentTimeMillis();
                    if (remaining > 0) {
                        searchComplete.await(java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(remaining),
                                java.util.concurrent.TimeUnit.NANOSECONDS);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            MoveGenerator.Move move = bestMove.get();
            return move != null ? move.toAlgebraic() : null;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Get the best move immediately without waiting.
     * Returns null if no move is ready.
     */
    public String getBestMoveNow() {
        MoveGenerator.Move move = bestMove.get();
        return move != null ? move.toAlgebraic() : null;
    }

    /**
     * Search for a move with a specific time limit.
     * Blocks until search is complete or time expires.
     *
     * @param board Position to search
     * @param timeLimitMs Time limit in milliseconds
     * @return Best move in algebraic notation
     */
    public String searchMove(BitBoard board, long timeLimitMs) {
        MoveGenerator.Move move = search.search(board.copy(), MAX_DEPTH, timeLimitMs);
        return move != null ? move.toAlgebraic() : null;
    }

    /**
     * Set whether we are playing as white.
     */
    public void setWeAreWhite(boolean weAreWhite) {
        this.weAreWhite = weAreWhite;
    }

    /**
     * Set the total game time.
     */
    public void setTotalTime(long totalTimeMs) {
        timeManager.setTotalTime(totalTimeMs);
    }

    /**
     * Record time used for a move.
     */
    public void recordMoveTime(long timeMs) {
        timeManager.recordMoveTime(timeMs);
    }

    /**
     * Get current search depth.
     */
    public int getCurrentDepth() {
        return currentDepth;
    }

    /**
     * Get the best score from the last real search (not ponder).
     */
    public int getBestScore() {
        return savedBestScore;
    }

    /**
     * Get the number of nodes searched in the last real search (not ponder).
     */
    public long getNodesSearched() {
        return savedNodesSearched;
    }

    /**
     * Check if AI is currently searching.
     */
    public boolean isSearching() {
        return searching.get();
    }

    /**
     * Stop the AI worker thread.
     */
    public void shutdown() {
        running.set(false);
        search.abort(); // Stop any running search (real or ponder)

        lock.lock();
        try {
            newPositionAvailable.signalAll();
            searchComplete.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Clear the transposition table.
     */
    public void clearCache() {
        search.clearTransTable();
    }

    /**
     * Check if AI is currently pondering.
     */
    public boolean isPondering() {
        return pondering;
    }

    /**
     * Get ponder hit count.
     */
    public int getPonderHits() {
        return ponderHits;
    }

    /**
     * Get ponder miss count.
     */
    public int getPonderMisses() {
        return ponderMisses;
    }

    /**
     * Get ponder skip count (no prediction available).
     */
    public int getPonderSkips() {
        return ponderSkips;
    }

    /**
     * Get search statistics.
     */
    public String getStats() {
        return String.format("Depth: %d, Nodes: %d, TT hits: %.1f%%, Ponder: %d hits/%d misses/%d skips",
                currentDepth,
                savedNodesSearched,
                search.getTransTable().getHitRate(),
                ponderHits, ponderMisses, ponderSkips);
    }
}
