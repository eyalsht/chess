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
     * Initialize the board from the server's Setup command.
     * Format: "Setup Wa2 Wb2 Bg7 ..." where W/B is color, followed by square.
     *
     * @param setupStr The raw setup string from the server
     */
    public void initFromSetup(String setupStr) {
        bitBoard.clear();

        // Strip "Setup " prefix
        String pieces = setupStr.startsWith("Setup ") ? setupStr.substring(6) : setupStr;
        String[] tokens = pieces.trim().split("\\s+");

        for (String token : tokens) {
            if (token.length() < 3) continue;
            char color = token.charAt(0);
            String square = token.substring(1);
            int sq = BitBoard.toSquare(square);

            if (color == 'W') {
                bitBoard.setWhitePawn(sq);
            } else if (color == 'B') {
                bitBoard.setBlackPawn(sq);
            }
        }

        bitBoard.setWhiteToMove(true);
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
