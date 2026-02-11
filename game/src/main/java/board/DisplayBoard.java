package board;

/**
 * Simple 8x8 text display board for visualizing pawn positions.
 * W = white pawn, B = black pawn, . = empty square
 */
public class DisplayBoard {

    private char[][] board;

    public static final char WHITE_PAWN = 'W';
    public static final char BLACK_PAWN = 'B';
    public static final char EMPTY = '.';

    public DisplayBoard() {
        board = new char[8][8];
        clear();
    }

    public void clear() {
        for (int rank = 0; rank < 8; rank++) {
            for (int file = 0; file < 8; file++) {
                board[rank][file] = EMPTY;
            }
        }
    }

    /**
     * Sync display from a BitBoard.
     */
    public void syncFrom(BitBoard bitBoard) {
        clear();

        long white = bitBoard.getWhitePawns();
        long black = bitBoard.getBlackPawns();

        for (int sq = 0; sq < 64; sq++) {
            long mask = 1L << sq;
            int file = sq % 8;
            int rank = sq / 8;

            if ((white & mask) != 0) {
                board[rank][file] = WHITE_PAWN;
            } else if ((black & mask) != 0) {
                board[rank][file] = BLACK_PAWN;
            }
        }
    }

    /**
     * Get piece at position.
     */
    public char getPiece(int file, int rank) {
        return board[rank][file];
    }

    /**
     * Set piece at position.
     */
    public void setPiece(int file, int rank, char piece) {
        board[rank][file] = piece;
    }

    /**
     * Print the board to console.
     * Shows rank 8 at top, rank 1 at bottom (standard view).
     */
    public void print() {
        System.out.println("  a b c d e f g h");
        System.out.println("  ---------------");
        for (int rank = 7; rank >= 0; rank--) {
            System.out.print((rank + 1) + "|");
            for (int file = 0; file < 8; file++) {
                System.out.print(board[rank][file] + " ");
            }
            System.out.println("|" + (rank + 1));
        }
        System.out.println("  ---------------");
        System.out.println("  a b c d e f g h");
    }

    /**
     * Get board as string (for logging).
     */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("  a b c d e f g h\n");
        sb.append("  ---------------\n");
        for (int rank = 7; rank >= 0; rank--) {
            sb.append(rank + 1).append("|");
            for (int file = 0; file < 8; file++) {
                sb.append(board[rank][file]).append(" ");
            }
            sb.append("|").append(rank + 1).append("\n");
        }
        sb.append("  ---------------\n");
        sb.append("  a b c d e f g h");
        return sb.toString();
    }
}
