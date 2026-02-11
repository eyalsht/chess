package ai;

import board.BitBoard;
import java.util.Random;

/**
 * Zobrist hashing for fast position identification.
 * Uses 64-bit random numbers XORed together to create a unique hash for each position.
 *
 * For pawn-only chess:
 * - 2 colors x 64 squares = 128 piece/square combinations
 * - 1 value for side to move
 * - 8 values for en passant file
 */
public class ZobristHash {

    // Fixed seed for reproducibility
    private static final long SEED = 0x1234567890ABCDEFL;

    // Random numbers for each piece/square: [color][square]
    // 0 = white, 1 = black
    private static final long[][] PIECE_KEYS = new long[2][64];

    // Random number for side to move (XOR when black to move)
    private static final long SIDE_TO_MOVE;

    // Random numbers for en passant file (0-7, or -1 for none)
    private static final long[] EP_FILE_KEYS = new long[8];

    static {
        Random rand = new Random(SEED);

        // Initialize piece/square keys
        for (int color = 0; color < 2; color++) {
            for (int sq = 0; sq < 64; sq++) {
                PIECE_KEYS[color][sq] = rand.nextLong();
            }
        }

        // Side to move key
        SIDE_TO_MOVE = rand.nextLong();

        // En passant file keys
        for (int file = 0; file < 8; file++) {
            EP_FILE_KEYS[file] = rand.nextLong();
        }
    }

    /**
     * Compute the full Zobrist hash for a position.
     */
    public static long computeHash(BitBoard board) {
        long hash = 0L;

        // Hash white pawns
        long white = board.getWhitePawns();
        while (white != 0) {
            int sq = BitBoard.lsb(white);
            hash ^= PIECE_KEYS[0][sq];
            white = BitBoard.popLsb(white);
        }

        // Hash black pawns
        long black = board.getBlackPawns();
        while (black != 0) {
            int sq = BitBoard.lsb(black);
            hash ^= PIECE_KEYS[1][sq];
            black = BitBoard.popLsb(black);
        }

        // Hash side to move
        if (!board.isWhiteToMove()) {
            hash ^= SIDE_TO_MOVE;
        }

        // Hash en passant
        int ep = board.getEpSquare();
        if (ep >= 0) {
            int file = ep % 8;
            hash ^= EP_FILE_KEYS[file];
        }

        return hash;
    }

    /**
     * Incrementally update hash for a move.
     * Much faster than recomputing from scratch.
     *
     * @param hash Current hash before move
     * @param from Source square
     * @param to Destination square
     * @param isWhiteMove True if white is making the move
     * @param capturedSquare Square of captured piece (-1 if no capture)
     * @param oldEpSquare Previous en passant square (-1 if none)
     * @param newEpSquare New en passant square (-1 if none)
     * @return Updated hash after move
     */
    public static long updateHash(long hash, int from, int to,
                                   boolean isWhiteMove, int capturedSquare,
                                   int oldEpSquare, int newEpSquare) {
        int movingColor = isWhiteMove ? 0 : 1;
        int capturedColor = isWhiteMove ? 1 : 0;

        // Remove piece from source
        hash ^= PIECE_KEYS[movingColor][from];

        // Add piece to destination
        hash ^= PIECE_KEYS[movingColor][to];

        // Remove captured piece if any
        if (capturedSquare >= 0) {
            hash ^= PIECE_KEYS[capturedColor][capturedSquare];
        }

        // Toggle side to move
        hash ^= SIDE_TO_MOVE;

        // Update en passant
        if (oldEpSquare >= 0) {
            hash ^= EP_FILE_KEYS[oldEpSquare % 8];
        }
        if (newEpSquare >= 0) {
            hash ^= EP_FILE_KEYS[newEpSquare % 8];
        }

        return hash;
    }

    /**
     * Get the key for toggling side to move.
     */
    public static long getSideToMoveKey() {
        return SIDE_TO_MOVE;
    }

    /**
     * Get the key for a specific piece on a square.
     */
    public static long getPieceKey(boolean isWhite, int square) {
        return PIECE_KEYS[isWhite ? 0 : 1][square];
    }

    /**
     * Get the key for an en passant file.
     */
    public static long getEpKey(int file) {
        if (file < 0 || file > 7) return 0L;
        return EP_FILE_KEYS[file];
    }
}
