package ai;

/**
 * Time management for the chess AI.
 * Allocates time for each move based on remaining time and game state.
 */
public class TimeManager {

    // always keep time in reserve (ms)
    private static final long SAFETY_BUFFER_MS = 500;

    // min time per move (ms) don't think less than this
    private static final long MIN_MOVE_TIME_MS = 100;

    // max time per move as fraction of remaining time
    private static final double MAX_TIME_FRACTION = 0.10;

    // max time per move (ms) - never think longer than this
    private static final long MAX_MOVE_TIME_MS = 3000;

    // estimated moves remaining in game
    private static final int ESTIMATED_GAME_LENGTH = 20;

    private long totalTimeMs;
    private long usedTimeMs;
    private int movesPlayed;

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
        // when  low on time, use min
        if (remainingTime <= SAFETY_BUFFER_MS + MIN_MOVE_TIME_MS) {
            return MIN_MOVE_TIME_MS;
        }
        // estimate moves remaining
        int movesRemaining = Math.max(10, ESTIMATED_GAME_LENGTH - movesPlayed);
        long baseTime = (remainingTime - SAFETY_BUFFER_MS) / movesRemaining;
        // max remaining time
        long maxTime = (long) ((remainingTime - SAFETY_BUFFER_MS) * MAX_TIME_FRACTION);
        // use min of base time or max time
        long allocatedTime = Math.min(baseTime, maxTime);
        // find the right time to use
        allocatedTime = Math.min(allocatedTime, MAX_MOVE_TIME_MS);
        allocatedTime = Math.max(allocatedTime, MIN_MOVE_TIME_MS);

        return allocatedTime;
    }

    /**
     * Record time used for a move.
     */
    public void recordMoveTime(long timeUsedMs) {
        this.usedTimeMs += timeUsedMs;
        this.movesPlayed++;
    }
    public long getRemainingTime() {
        return Math.max(0, totalTimeMs - usedTimeMs);
    }

    public void setTotalTime(long totalTimeMs) {
        this.totalTimeMs = totalTimeMs;
    }

    public void setUsedTime(long usedTimeMs) {
        this.usedTimeMs = usedTimeMs;
    }

    public int getMovesPlayed() {
        return movesPlayed;
    }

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
