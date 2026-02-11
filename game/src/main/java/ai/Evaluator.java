package ai;

import board.BitBoard;

/**
 * Position evaluation for Two Flags (pawn-only chess).
 * Returns score from White's perspective (positive = white advantage).
 *
 * Win conditions:
 * - Reach rank 8 (white) or rank 1 (black)
 * - Wipe out all opponent pawns
 * - Opponent has no legal moves (stalemate = loss)
 */
public class Evaluator {

    // Evaluation constants
    public static final int INFINITY = 100000;
    public static final int MATE_SCORE = 99000;

    // Material value
    private static final int PAWN_VALUE = 100;

    // Advancement bonuses by rank (from white's perspective)
    // Higher ranks = closer to promotion = more valuable
    private static final int[] WHITE_ADVANCEMENT = {
        0,    // rank 1 (impossible for pawn)
        0,    // rank 2 (starting position)
        10,   // rank 3
        20,   // rank 4
        40,   // rank 5
        70,   // rank 6
        120,  // rank 7 (one move from promotion)
        0     // rank 8 (already won)
    };

    private static final int[] BLACK_ADVANCEMENT = {
        0,    // rank 1 (already won)
        120,  // rank 2 (one move from goal)
        70,   // rank 3
        40,   // rank 4
        20,   // rank 5
        10,   // rank 6
        0,    // rank 7 (starting position)
        0     // rank 8 (impossible for pawn)
    };

    // Passed pawn bonus (no opposing pawns blocking or attacking)
    private static final int PASSED_PAWN_BONUS = 30;
    private static final int[] PASSED_PAWN_RANK_BONUS = {0, 0, 10, 20, 40, 80, 150, 0};

    // Connected pawn bonus (pawns protecting each other)
    private static final int CONNECTED_PAWN_BONUS = 15;

    // Isolated pawn penalty (no friendly pawns on adjacent files)
    private static final int ISOLATED_PAWN_PENALTY = -20;

    // Doubled pawn penalty (multiple pawns on same file)
    private static final int DOUBLED_PAWN_PENALTY = -15;

    // Mobility bonus per legal move
    private static final int MOBILITY_BONUS = 5;

    // File masks for pawn structure evaluation
    private static final long[] FILE_MASKS = new long[8];
    private static final long[] ADJACENT_FILES = new long[8];

    static {
        for (int file = 0; file < 8; file++) {
            FILE_MASKS[file] = BitBoard.FILE_A << file;

            long adjacent = 0L;
            if (file > 0) adjacent |= FILE_MASKS[file - 1];
            if (file < 7) adjacent |= FILE_MASKS[file + 1];
            ADJACENT_FILES[file] = adjacent;
        }
    }

    /**
     * Evaluate position from white's perspective.
     * @return positive = white advantage, negative = black advantage
     */
    public int evaluate(BitBoard board) {
        // Check for terminal positions first
        int winStatus = board.checkWinStatus();
        if (winStatus != 0) {
            return winStatus > 0 ? MATE_SCORE : -MATE_SCORE;
        }

        int score = 0;

        long whitePawns = board.getWhitePawns();
        long blackPawns = board.getBlackPawns();

        // Material
        score += PAWN_VALUE * (BitBoard.popCount(whitePawns) - BitBoard.popCount(blackPawns));

        // Positional evaluation
        score += evaluateWhitePawns(whitePawns, blackPawns);
        score -= evaluateBlackPawns(blackPawns, whitePawns);

        // Mobility (simplified - just count available moves)
        score += evaluateMobility(board);

        return score;
    }

    /**
     * Evaluate white pawn positions.
     */
    private int evaluateWhitePawns(long whitePawns, long blackPawns) {
        int score = 0;
        long pawns = whitePawns;

        while (pawns != 0) {
            int sq = BitBoard.lsb(pawns);
            int rank = sq / 8;
            int file = sq % 8;

            // Advancement bonus
            score += WHITE_ADVANCEMENT[rank];

            // Passed pawn check
            if (isWhitePassedPawn(sq, blackPawns)) {
                score += PASSED_PAWN_BONUS + PASSED_PAWN_RANK_BONUS[rank];
            }

            // Connected pawn check
            if (isConnectedPawn(sq, whitePawns, true)) {
                score += CONNECTED_PAWN_BONUS;
            }

            // Isolated pawn check
            if ((whitePawns & ADJACENT_FILES[file]) == 0) {
                score += ISOLATED_PAWN_PENALTY;
            }

            pawns = BitBoard.popLsb(pawns);
        }

        // Doubled pawns penalty
        score += countDoubledPawns(whitePawns) * DOUBLED_PAWN_PENALTY;

        return score;
    }

    /**
     * Evaluate black pawn positions.
     */
    private int evaluateBlackPawns(long blackPawns, long whitePawns) {
        int score = 0;
        long pawns = blackPawns;

        while (pawns != 0) {
            int sq = BitBoard.lsb(pawns);
            int rank = sq / 8;
            int file = sq % 8;

            // Advancement bonus (towards rank 1)
            score += BLACK_ADVANCEMENT[rank];

            // Passed pawn check
            if (isBlackPassedPawn(sq, whitePawns)) {
                score += PASSED_PAWN_BONUS + PASSED_PAWN_RANK_BONUS[7 - rank];
            }

            // Connected pawn check
            if (isConnectedPawn(sq, blackPawns, false)) {
                score += CONNECTED_PAWN_BONUS;
            }

            // Isolated pawn check
            if ((blackPawns & ADJACENT_FILES[file]) == 0) {
                score += ISOLATED_PAWN_PENALTY;
            }

            pawns = BitBoard.popLsb(pawns);
        }

        // Doubled pawns penalty
        score += countDoubledPawns(blackPawns) * DOUBLED_PAWN_PENALTY;

        return score;
    }

    /**
     * Check if a white pawn is a passed pawn.
     * A passed pawn has no opposing pawns ahead of it on same or adjacent files.
     */
    private boolean isWhitePassedPawn(int sq, long blackPawns) {
        int file = sq % 8;
        int rank = sq / 8;

        // Create mask for squares ahead on same and adjacent files
        long aheadMask = 0L;
        for (int r = rank + 1; r < 8; r++) {
            aheadMask |= 1L << (r * 8 + file);
            if (file > 0) aheadMask |= 1L << (r * 8 + file - 1);
            if (file < 7) aheadMask |= 1L << (r * 8 + file + 1);
        }

        return (blackPawns & aheadMask) == 0;
    }

    /**
     * Check if a black pawn is a passed pawn.
     */
    private boolean isBlackPassedPawn(int sq, long whitePawns) {
        int file = sq % 8;
        int rank = sq / 8;

        // Create mask for squares ahead (towards rank 1) on same and adjacent files
        long aheadMask = 0L;
        for (int r = rank - 1; r >= 0; r--) {
            aheadMask |= 1L << (r * 8 + file);
            if (file > 0) aheadMask |= 1L << (r * 8 + file - 1);
            if (file < 7) aheadMask |= 1L << (r * 8 + file + 1);
        }

        return (whitePawns & aheadMask) == 0;
    }

    /**
     * Check if a pawn is connected (protected by or protecting another pawn).
     */
    private boolean isConnectedPawn(int sq, long friendlyPawns, boolean isWhite) {
        int file = sq % 8;
        int rank = sq / 8;

        // Check diagonal neighbors (both directions)
        if (isWhite) {
            // Check pawns that protect this one (rank below, adjacent files)
            if (rank > 0) {
                if (file > 0 && ((friendlyPawns >> ((rank - 1) * 8 + file - 1)) & 1) != 0) return true;
                if (file < 7 && ((friendlyPawns >> ((rank - 1) * 8 + file + 1)) & 1) != 0) return true;
            }
            // Check pawns this one protects (rank above)
            if (rank < 7) {
                if (file > 0 && ((friendlyPawns >> ((rank + 1) * 8 + file - 1)) & 1) != 0) return true;
                if (file < 7 && ((friendlyPawns >> ((rank + 1) * 8 + file + 1)) & 1) != 0) return true;
            }
        } else {
            // For black, protection direction is reversed
            if (rank < 7) {
                if (file > 0 && ((friendlyPawns >> ((rank + 1) * 8 + file - 1)) & 1) != 0) return true;
                if (file < 7 && ((friendlyPawns >> ((rank + 1) * 8 + file + 1)) & 1) != 0) return true;
            }
            if (rank > 0) {
                if (file > 0 && ((friendlyPawns >> ((rank - 1) * 8 + file - 1)) & 1) != 0) return true;
                if (file < 7 && ((friendlyPawns >> ((rank - 1) * 8 + file + 1)) & 1) != 0) return true;
            }
        }

        return false;
    }

    /**
     * Count doubled pawns (multiple pawns on same file).
     */
    private int countDoubledPawns(long pawns) {
        int doubled = 0;
        for (int file = 0; file < 8; file++) {
            int pawnsOnFile = BitBoard.popCount(pawns & FILE_MASKS[file]);
            if (pawnsOnFile > 1) {
                doubled += pawnsOnFile - 1;
            }
        }
        return doubled;
    }

    /**
     * Evaluate mobility - number of legal moves.
     */
    private int evaluateMobility(BitBoard board) {
        int whiteMobility = 0;
        int blackMobility = 0;

        // Count white moves
        whiteMobility += BitBoard.popCount(board.whiteForwardMoves());
        whiteMobility += BitBoard.popCount(board.whiteDoublePushes());
        whiteMobility += BitBoard.popCount(board.whiteCapturesLeft());
        whiteMobility += BitBoard.popCount(board.whiteCapturesRight());

        // Count black moves
        blackMobility += BitBoard.popCount(board.blackForwardMoves());
        blackMobility += BitBoard.popCount(board.blackDoublePushes());
        blackMobility += BitBoard.popCount(board.blackCapturesLeft());
        blackMobility += BitBoard.popCount(board.blackCapturesRight());

        return (whiteMobility - blackMobility) * MOBILITY_BONUS;
    }

    /**
     * Quick evaluation for move ordering (captures, advancement).
     * Used for sorting moves in alpha-beta search.
     */
    public int evaluateMove(BitBoard board, MoveGenerator.Move move) {
        int score = 0;
        boolean isWhite = board.isWhiteToMove();

        // Capture bonus
        long toMask = 1L << move.to;
        if (isWhite) {
            if ((board.getBlackPawns() & toMask) != 0 || move.to == board.getEpSquare()) {
                score += 1000; // Captures are valuable
            }
        } else {
            if ((board.getWhitePawns() & toMask) != 0 || move.to == board.getEpSquare()) {
                score += 1000;
            }
        }

        // Advancement bonus
        int toRank = move.to / 8;
        if (isWhite) {
            score += toRank * 10; // Higher rank = better for white
        } else {
            score += (7 - toRank) * 10; // Lower rank = better for black
        }

        return score;
    }
}
