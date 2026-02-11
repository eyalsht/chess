package ai;

/**
 * Time management for the chess AI.
 * Allocates time for each move based on remaining time and game state.
 */
public class TimeManager {

    // Safety buffer - always keep this much time in reserve (ms)
    private static final long SAFETY_BUFFER_MS = 500;

    // Minimum time per move (ms) - don't think less than this
    private static final long MIN_MOVE_TIME_MS = 100;

    // Maximum time per move as fraction of remaining time
    private static final double MAX_TIME_FRACTION = 0.10;

    // Hard cap on time per move (ms) - never think longer than this
    private static final long MAX_MOVE_TIME_MS = 3000;

    // Estimated moves remaining in game (pawn chess games are short)
    private static final int ESTIMATED_GAME_LENGTH = 20;

    private long totalTimeMs;      // Total time for entire game
    private long usedTimeMs;       // Time already used
    private int movesPlayed;       // Number of moves played

    public TimeManager(long totalTimeMs) {
        this.totalTimeMs = totalTimeMs;
        this.usedTimeMs = 0;
        this.movesPlayed = 0;
    }

    /**
     * Get the time allocated for the next move (in milliseconds).
     */
    public long getTimeForMove() {
        long remainingTime = getRemainingTime();

        // If very low on time, use minimum
        if (remainingTime <= SAFETY_BUFFER_MS + MIN_MOVE_TIME_MS) {
            return MIN_MOVE_TIME_MS;
        }

        // Estimate moves remaining
        int movesRemaining = Math.max(10, ESTIMATED_GAME_LENGTH - movesPlayed);

        // Base allocation: divide remaining time by estimated moves
        long baseTime = (remainingTime - SAFETY_BUFFER_MS) / movesRemaining;

        // Cap at maximum fraction of remaining time
        long maxTime = (long) ((remainingTime - SAFETY_BUFFER_MS) * MAX_TIME_FRACTION);

        // Use the smaller of base time and max time
        long allocatedTime = Math.min(baseTime, maxTime);

        // Apply hard cap and minimum
        allocatedTime = Math.min(allocatedTime, MAX_MOVE_TIME_MS);
        allocatedTime = Math.max(allocatedTime, MIN_MOVE_TIME_MS);

        return allocatedTime;
    }

    /**
     * Get time for move with position complexity adjustment.
     *
     * @param numMoves Number of legal moves in position
     * @param isImportant True if position seems important (e.g., captures available)
     */
    public long getTimeForMove(int numMoves, boolean isImportant) {
        long baseTime = getTimeForMove();

        // Adjust for complexity
        double multiplier = 1.0;

        // More moves = more complex = more time
        if (numMoves > 10) {
            multiplier *= 1.2;
        } else if (numMoves < 5) {
            multiplier *= 0.8;
        }

        // Important positions get more time
        if (isImportant) {
            multiplier *= 1.3;
        }

        long adjustedTime = (long) (baseTime * multiplier);

        // Don't exceed max fraction of remaining time
        long maxTime = (long) ((getRemainingTime() - SAFETY_BUFFER_MS) * MAX_TIME_FRACTION);
        adjustedTime = Math.min(adjustedTime, maxTime);

        return Math.max(adjustedTime, MIN_MOVE_TIME_MS);
    }

    /**
     * Record time used for a move.
     */
    public void recordMoveTime(long timeUsedMs) {
        this.usedTimeMs += timeUsedMs;
        this.movesPlayed++;
    }

    /**
     * Get remaining time in milliseconds.
     */
    public long getRemainingTime() {
        return Math.max(0, totalTimeMs - usedTimeMs);
    }

    /**
     * Check if time is critically low.
     */
    public boolean isTimeCritical() {
        return getRemainingTime() < totalTimeMs * 0.1;
    }

    /**
     * Check if time is low (< 20% remaining).
     */
    public boolean isTimeLow() {
        return getRemainingTime() < totalTimeMs * 0.2;
    }

    /**
     * Check if we should abort search immediately.
     */
    public boolean shouldAbort() {
        return getRemainingTime() <= SAFETY_BUFFER_MS;
    }

    /**
     * Update total time (in case of time controls).
     */
    public void setTotalTime(long totalTimeMs) {
        this.totalTimeMs = totalTimeMs;
    }

    /**
     * Update used time from external source.
     */
    public void setUsedTime(long usedTimeMs) {
        this.usedTimeMs = usedTimeMs;
    }

    /**
     * Get number of moves played.
     */
    public int getMovesPlayed() {
        return movesPlayed;
    }

    /**
     * Get percentage of time remaining.
     */
    public double getTimeRemainingPercent() {
        if (totalTimeMs <= 0) return 0;
        return 100.0 * getRemainingTime() / totalTimeMs;
    }

    @Override
    public String toString() {
        return String.format("TimeManager[total=%dms, used=%dms, remaining=%dms (%.1f%%), moves=%d]",
                totalTimeMs, usedTimeMs, getRemainingTime(), getTimeRemainingPercent(), movesPlayed);
    }
}
