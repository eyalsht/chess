package board;

/**
 * Manages both BitBoard (for AI) and DisplayBoard (for visualization).
 * Keeps them synchronized after each move.
 */
public class ChessBoard {

    private BitBoard bitBoard;
    private DisplayBoard displayBoard;

    public ChessBoard() {
        bitBoard = new BitBoard();
        displayBoard = new DisplayBoard();
    }

    /**
     * Initialize to standard starting position.
     */
    public void initStartPosition() {
        bitBoard.initStartPosition();
        displayBoard.syncFrom(bitBoard);
    }

    /**
     * Apply a move in server format "a2a3".
     * Updates both board representations.
     */
    public void applyMove(String move) {
        bitBoard.applyMove(move);
        displayBoard.syncFrom(bitBoard);
    }

    /**
     * Get the BitBoard for AI calculations.
     */
    public BitBoard getBitBoard() {
        return bitBoard;
    }

    /**
     * Get the DisplayBoard for visualization.
     */
    public DisplayBoard getDisplayBoard() {
        return displayBoard;
    }

    /**
     * Print current board state to console.
     */
    public void printBoard() {
        displayBoard.print();
    }

    /**
     * Print board with move info.
     */
    public void printBoard(String lastMove, boolean wasWhiteMove) {
        String color = wasWhiteMove ? "White" : "Black";
        System.out.println(color + " played: " + lastMove);
        displayBoard.print();
        System.out.println();
    }

    /**
     * Check whose turn it is.
     */
    public boolean isWhiteToMove() {
        return bitBoard.isWhiteToMove();
    }

    /**
     * Set the turn.
     */
    public void setWhiteToMove(boolean white) {
        bitBoard.setWhiteToMove(white);
    }

    /**
     * Create a copy for AI search.
     */
    public BitBoard copyBitBoard() {
        return bitBoard.copy();
    }
}
