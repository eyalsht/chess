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

            // Perform search
            try {
                long timeForMove = timeManager.getTimeForMove();
                System.err.println("AI thinking for " + timeForMove + "ms...");

                MoveGenerator.Move move = search.search(position, MAX_DEPTH, timeForMove);

                lock.lock();
                try {
                    bestMove.set(move);
                    currentDepth = search.getCurrentDepth();
                    searching.set(false);
                    searchComplete.signalAll();
                } finally {
                    lock.unlock();
                }

            } catch (Exception e) {
                System.err.println("AI search error: " + e.getMessage());
                e.printStackTrace();
                searching.set(false);
            }
        }
    }

    /**
     * Update the position for the AI to think about.
     * Called after each move (ours or opponent's).
     *
     * @param board New position to analyze
     * @param opponentMove The move that was just played (null if it's our first move)
     */
    public void updatePosition(BitBoard board, String opponentMove) {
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
     * Get the best score from the last search.
     */
    public int getBestScore() {
        return search.getBestScore();
    }

    /**
     * Get the number of nodes searched in the last search.
     */
    public long getNodesSearched() {
        return search.getNodesSearched();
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
     * Get search statistics.
     */
    public String getStats() {
        return String.format("Depth: %d, Nodes: %d, TT hits: %.1f%%",
                currentDepth,
                search.getNodesSearched(),
                search.getTransTable().getHitRate());
    }
}
