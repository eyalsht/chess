package ai;

/**
 * Transposition table for caching search results.
 * Uses Zobrist hashing to identify positions.
 *
 * Stores:
 * - Best move found
 * - Search depth
 * - Score and score type (exact, lower bound, upper bound)
 */
public class TranspositionTable {

    // Score type flags
    public static final int EXACT = 0;       // Exact score
    public static final int LOWER_BOUND = 1; // Score is at least this (beta cutoff)
    public static final int UPPER_BOUND = 2; // Score is at most this (alpha cutoff)

    // Default table size (number of entries, should be power of 2)
    private static final int DEFAULT_SIZE = 1 << 20; // ~1 million entries

    private final TTEntry[] table;
    private final int mask;

    // Statistics
    private long hits;
    private long misses;
    private long collisions;

    /**
     * A single entry in the transposition table.
     */
    public static class TTEntry {
        public long hash;         // Full Zobrist hash for verification
        public int depth;         // Search depth
        public int score;         // Evaluation score
        public int flag;          // EXACT, LOWER_BOUND, or UPPER_BOUND
        public int bestMoveFrom;  // Best move source square
        public int bestMoveTo;    // Best move destination square
        public int age;           // Search generation (for replacement)

        public TTEntry() {
            this.hash = 0;
            this.depth = -1;
            this.score = 0;
            this.flag = EXACT;
            this.bestMoveFrom = -1;
            this.bestMoveTo = -1;
            this.age = 0;
        }

        public boolean hasMove() {
            return bestMoveFrom >= 0 && bestMoveTo >= 0;
        }

        public MoveGenerator.Move getMove() {
            if (!hasMove()) return null;
            return new MoveGenerator.Move(bestMoveFrom, bestMoveTo);
        }
    }

    public TranspositionTable() {
        this(DEFAULT_SIZE);
    }

    public TranspositionTable(int size) {
        // Ensure size is power of 2
        int actualSize = 1;
        while (actualSize < size) {
            actualSize <<= 1;
        }

        this.table = new TTEntry[actualSize];
        this.mask = actualSize - 1;

        // Initialize entries
        for (int i = 0; i < actualSize; i++) {
            table[i] = new TTEntry();
        }

        this.hits = 0;
        this.misses = 0;
        this.collisions = 0;
    }

    /**
     * Probe the table for a position.
     *
     * @param hash Zobrist hash of the position
     * @return Entry if found and hash matches, null otherwise
     */
    public TTEntry probe(long hash) {
        int index = (int) (hash & mask);
        TTEntry entry = table[index];

        if (entry.hash == hash && entry.depth >= 0) {
            hits++;
            return entry;
        }

        misses++;
        return null;
    }

    /**
     * Store a position in the table.
     *
     * @param hash Zobrist hash
     * @param depth Search depth
     * @param score Evaluation score
     * @param flag Score type (EXACT, LOWER_BOUND, UPPER_BOUND)
     * @param bestMove Best move found (can be null)
     * @param age Current search generation
     */
    public void store(long hash, int depth, int score, int flag,
                      MoveGenerator.Move bestMove, int age) {
        int index = (int) (hash & mask);
        TTEntry entry = table[index];

        // Replacement strategy:
        // Always replace if:
        // 1. Entry is empty (depth < 0)
        // 2. New entry has higher depth
        // 3. Entry is from older search (different age)
        boolean shouldReplace = entry.depth < 0
                             || depth >= entry.depth
                             || entry.age != age;

        if (shouldReplace) {
            if (entry.hash != 0 && entry.hash != hash) {
                collisions++;
            }

            entry.hash = hash;
            entry.depth = depth;
            entry.score = score;
            entry.flag = flag;
            entry.age = age;

            if (bestMove != null) {
                entry.bestMoveFrom = bestMove.from;
                entry.bestMoveTo = bestMove.to;
            } else {
                entry.bestMoveFrom = -1;
                entry.bestMoveTo = -1;
            }
        }
    }

    /**
     * Clear the entire table.
     */
    public void clear() {
        for (TTEntry entry : table) {
            entry.hash = 0;
            entry.depth = -1;
            entry.bestMoveFrom = -1;
            entry.bestMoveTo = -1;
        }
        hits = 0;
        misses = 0;
        collisions = 0;
    }

    /**
     * Get the number of entries in use.
     */
    public int getUsage() {
        int count = 0;
        for (TTEntry entry : table) {
            if (entry.depth >= 0) {
                count++;
            }
        }
        return count;
    }

    /**
     * Get usage as percentage.
     */
    public double getUsagePercent() {
        return 100.0 * getUsage() / table.length;
    }

    /**
     * Get hit rate as percentage.
     */
    public double getHitRate() {
        long total = hits + misses;
        if (total == 0) return 0.0;
        return 100.0 * hits / total;
    }

    public long getHits() { return hits; }
    public long getMisses() { return misses; }
    public long getCollisions() { return collisions; }

    /**
     * Get table size.
     */
    public int size() {
        return table.length;
    }
}
