package board;

/**
 * Bitboard for Two Flags game (pawns only).
 * Uses 2 longs - one for white pawns, one for black pawns.
 *
 * Bit layout (LSB = a1, MSB = h8):
 *   a1=0, b1=1, ..., h1=7
 *   a2=8, b2=9, ..., h2=15
 *   ...
 *   a8=56, b8=57, ..., h8=63
 */
public class BitBoard {

    private long whitePawns;
    private long blackPawns;
    private boolean whiteToMove;
    private int epSquare = -1; // En Passant target square (-1 if none)

    // masks for speed
    public static final long FILE_A = 0x0101010101010101L;
    public static final long FILE_H = 0x8080808080808080L;
    public static final long NOT_FILE_A = ~FILE_A;
    public static final long NOT_FILE_H = ~FILE_H;
    public static final long RANK_1 = 0x00000000000000FFL;
    public static final long RANK_2 = 0x000000000000FF00L;
    public static final long RANK_7 = 0x00FF000000000000L;
    public static final long RANK_8 = 0xFF00000000000000L;

    public BitBoard() {
        whitePawns = 0L;
        blackPawns = 0L;
        whiteToMove = true;
    }

    /**
     * Initialize to standard pawn starting positions.
     */
    public void initStartPosition() {
        whitePawns = RANK_2;
        blackPawns =RANK_7;
        whiteToMove = true;
        epSquare = -1;
    }

    /**
     * Parse and apply a move from server format "a2a3".
     * Delegates to the optimized int-based method.
     */
    public void applyMove(String move) {
        if (move.length() < 4) return;
        int from = toSquare(move.substring(0, 2));
        int to = toSquare(move.substring(2, 4));
        applyMove(from, to);
    }

    /**
     * Optimized move application for AI search.
     * Handles regular moves, double pushes (sets EP), and en passant captures.
     */
    public void applyMove(int from, int to) {
        long fromMask = 1L << from;
        long toMask = 1L << to;

        int fromRank = from / 8;
        int toRank = to / 8;
        int diff = Math.abs(toRank - fromRank);

        // Determine which color is moving
        boolean isWhiteMove = (whitePawns & fromMask) != 0;

        if (isWhiteMove) {
            whitePawns &= ~fromMask; // remove from source
            whitePawns |= toMask;    // place at destination

            // Check for en passant capture
            if (to == epSquare) {
                // Captured pawn is one rank behind the landing square (for white capturing, it's below)
                int capturedSquare = to - 8;
                blackPawns &= ~(1L << capturedSquare);
            } else {
                blackPawns &= ~toMask; // regular capture if any
            }

            // Check for double push (from rank 2 to rank 4)
            if (fromRank == 1 && diff == 2) {
                epSquare = from + 8; // EP target is the square the pawn passed through
            } else {
                epSquare = -1;
            }
        } else if ((blackPawns & fromMask) != 0) {
            blackPawns &= ~fromMask;
            blackPawns |= toMask;

            // Check for en passant capture
            if (to == epSquare) {
                // Captured pawn is one rank behind the landing square (for black capturing, it's above)
                int capturedSquare = to + 8;
                whitePawns &= ~(1L << capturedSquare);
            } else {
                whitePawns &= ~toMask; // regular capture if any
            }

            // Check for double push (from rank 7 to rank 5)
            if (fromRank == 6 && diff == 2) {
                epSquare = from - 8; // EP target is the square the pawn passed through
            } else {
                epSquare = -1;
            }
        }

        whiteToMove = !whiteToMove;
    }

    /**
     * Convert algebraic notation (e.g., "a2") to square index (0-63).
     */
    public static int toSquare(String sq) {
        int file = sq.charAt(0) - 'a';
        int rank = sq.charAt(1) - '1';
        return rank * 8 + file;
    }

    /**
     * Convert square index to algebraic notation.
     */
    public static String toAlgebraic(int square) {
        return "" + (char)('a' + (square % 8)) + (char)('1' + (square / 8));
    }

    // ============ Fast accessors for AI ============

    public long getWhitePawns() {
        return whitePawns;
    }

    public long getBlackPawns() {
        return blackPawns;
    }

    public long getAllPieces() {
        return whitePawns | blackPawns;
    }

    public long getEmptySquares() {
        return ~(whitePawns | blackPawns);
    }

    public boolean isWhiteToMove() {
        return whiteToMove;
    }

    public void setWhiteToMove(boolean white) {
        this.whiteToMove = white;
    }

    // ============ Pawn move generation (for AI) ============

    /**
     * Generate all white pawn single pushes.
     */
    public long whiteForwardMoves() {
        return (whitePawns << 8) & getEmptySquares();
    }

    /**
     * Generate all black pawn single pushes.
     */
    public long blackForwardMoves() {
        return (blackPawns >>> 8) & getEmptySquares();
    }

    /**
     * Generate white pawn captures to the left (northwest).
     */
    public long whiteCapturesLeft() {
        return ((whitePawns & NOT_FILE_A) << 7) & blackPawns;
    }

    /**
     * Generate white pawn captures to the right (northeast).
     */
    public long whiteCapturesRight() {
        return ((whitePawns & NOT_FILE_H) << 9) & blackPawns;
    }

    /**
     * Generate black pawn captures to the left (southwest).
     */
    public long blackCapturesLeft() {
        return ((blackPawns & NOT_FILE_H) >>> 7) & whitePawns;
    }

    /**
     * Generate black pawn captures to the right (southeast).
     */
    public long blackCapturesRight() {
        return ((blackPawns & NOT_FILE_A) >>> 9) & whitePawns;
    }

    /**
     * Generate white pawn double pushes (from rank 2 to rank 4).
     */
    public long whiteDoublePushes() {
        long empty = getEmptySquares();
        long singlePush = (whitePawns << 8) & empty;
        return ((singlePush & 0x0000000000FF0000L) << 8) & empty; // rank 3 -> rank 4
    }

    /**
     * Generate black pawn double pushes (from rank 7 to rank 5).
     */
    public long blackDoublePushes() {
        long empty = getEmptySquares();
        long singlePush = (blackPawns >>> 8) & empty;
        return ((singlePush & 0x0000FF0000000000L) >>> 8) & empty; // rank 6 -> rank 5
    }

    /**
     * Generate white en passant captures (returns bitboard of EP target squares white can capture).
     */
    public long whiteEnPassant() {
        if (epSquare < 0) return 0L;
        long epMask = 1L << epSquare;
        long leftAttack = ((whitePawns & NOT_FILE_A) << 7) & epMask;
        long rightAttack = ((whitePawns & NOT_FILE_H) << 9) & epMask;
        return leftAttack | rightAttack;
    }

    /**
     * Generate black en passant captures (returns bitboard of EP target squares black can capture).
     */
    public long blackEnPassant() {
        if (epSquare < 0) return 0L;
        long epMask = 1L << epSquare;
        long leftAttack = ((blackPawns & NOT_FILE_H) >>> 7) & epMask;
        long rightAttack = ((blackPawns & NOT_FILE_A) >>> 9) & epMask;
        return leftAttack | rightAttack;
    }

    /**
     * Get the en passant target square (-1 if none).
     */
    public int getEpSquare() {
        return epSquare;
    }

    /**
     * Set the en passant target square (for setup/testing).
     */
    public void setEpSquare(int square) {
        this.epSquare = square;
    }

    // ============ Bit manipulation helpers ============

    public static int lsb(long bb) {
        return Long.numberOfTrailingZeros(bb);
    }

    public static long popLsb(long bb) {
        return bb & (bb - 1);
    }

    public static int popCount(long bb) {
        return Long.bitCount(bb);
    }

    // ============ Copy for AI search ============

    public BitBoard copy() {
        BitBoard copy = new BitBoard();
        copy.whitePawns = this.whitePawns;
        copy.blackPawns = this.blackPawns;
        copy.whiteToMove = this.whiteToMove;
        copy.epSquare = this.epSquare;
        return copy;
    }

    /**
     * Set piece directly (for parsing setup).
     */
    public void setWhitePawn(int square) {
        whitePawns |= (1L << square);
    }

    public void setBlackPawn(int square) {
        blackPawns |= (1L << square);
    }

    public void clear() {
        whitePawns = 0L;
        blackPawns = 0L;
        epSquare = -1;
    }

    // ============ Game state helpers for AI ============

    /**
     * Check if the current player has any legal moves available.
     */
    public boolean hasLegalMoves() {
        if (whiteToMove) {
            return whiteForwardMoves() != 0
                || whiteDoublePushes() != 0
                || whiteCapturesLeft() != 0
                || whiteCapturesRight() != 0
                || whiteEnPassant() != 0;
        } else {
            return blackForwardMoves() != 0
                || blackDoublePushes() != 0
                || blackCapturesLeft() != 0
                || blackCapturesRight() != 0
                || blackEnPassant() != 0;
        }
    }

    /**
     * Check the win status of the game.
     * @return 1 if White wins, -1 if Black wins, 0 if game ongoing
     *
     * Win conditions:
     * - Reach End: White pawn on rank 8, or Black pawn on rank 1
     * - Wipeout: One side has no pawns left
     * - No Moves (Stalemate = Loss): Current player has no legal moves
     */
    public int checkWinStatus() {
        // Check reach end conditions
        if ((whitePawns & RANK_8) != 0) {
            return 1; // White wins - reached rank 8
        }
        if ((blackPawns & RANK_1) != 0) {
            return -1; // Black wins - reached rank 1
        }

        // Check wipeout conditions
        if (blackPawns == 0 && whitePawns != 0) {
            return 1; // White wins - wiped out all black pawns
        }
        if (whitePawns == 0 && blackPawns != 0) {
            return -1; // Black wins - wiped out all white pawns
        }

        // Check stalemate (no legal moves = loss for current player)
        if (!hasLegalMoves()) {
            if (whiteToMove) {
                return -1; // White has no moves, Black wins
            } else {
                return 1; // Black has no moves, White wins
            }
        }

        return 0; // Game ongoing
    }
}
