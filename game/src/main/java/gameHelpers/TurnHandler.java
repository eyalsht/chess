package gameHelpers;

import board.ChessBoard;
import ai.AIWorker;
import ai.MoveGenerator;
import ai.GameLogger;
import client.GameClient;
import client.GameSession;
import java.io.IOException;

/**
 * Handles turn execution for both our moves and opponent moves.
 *
 * Clean Code principles:
 * - Single Responsibility: Only handles turn logic
 * - Small methods: Each aspect of a turn is separate
 * - Clear separation: Our turn vs opponent turn
 */
public class TurnHandler {
    private final GameClient client;
    private final GameSession session;
    private final AIWorker aiWorker;
    private final GameLogger logger;
    private final MoveValidator validator;

    public TurnHandler(GameClient client, GameSession session,
                       AIWorker aiWorker, GameLogger logger) {
        this.client = client;
        this.session = session;
        this.aiWorker = aiWorker;
        this.logger = logger;
        this.validator = new MoveValidator(client, session);
    }

    /**
     * Executes our turn (AI generates and plays move).
     *
     * @return true if game continues, false if game ended
     */
    public boolean executeOurTurn(ChessBoard board, GameContext context) throws IOException {
        long startTime = System.currentTimeMillis();
        context.incrementMoveCount();

        String move = generateMove(board);
        if (move == null) {
            handleNoMoveAvailable();
            return false;
        }

        sendAndApplyMove(move, board);
        recordTiming(startTime);
        logMove(move);

        return !checkGameEnded(board, context);
    }

    /**
     * Executes opponent's turn (receive and validate move).
     *
     * @return true if game continues, false if game ended
     */
    public boolean executeOpponentTurn(ChessBoard board, GameContext context) throws IOException {
        String message = session.readNextMessage();

        if (isExitMessage(message)) {
            context.setGameResult("WIN");
            return false;
        }

        if (isGameOverMessage(message, context)) {
            return false;
        }

        // Handle tournament/reset messages
        if (isTournamentMessage(message)) {
            System.err.println("Received tournament control message: " + message);
            context.setGameResult("UNKNOWN");
            return false;
        }

        String validMove = validator.validateWithRetries(board, message);
        if (validMove == null) {
            handleInvalidMove(context);
            return false;
        }

        applyOpponentMove(validMove, board);

        return !checkGameEnded(board, context);
    }

    private String generateMove(ChessBoard board) {
        long remaining = session.getRemainTimeMs();
        String move = aiWorker.getBestMove(Math.max(remaining, 10000));

        if (move == null) {
            move = getEmergencyMove(board);
        }

        return move;
    }

    private String getEmergencyMove(ChessBoard board) {
        java.util.List<MoveGenerator.Move> moves =
                MoveGenerator.generateMoves(board.getBitBoard());
        return moves.isEmpty() ? null : moves.get(0).toAlgebraic();
    }

    private void sendAndApplyMove(String move, ChessBoard board) throws IOException {
        client.sendMessage(move);
        board.applyMove(move);
    }

    private void recordTiming(long startTime) {
        long elapsed = System.currentTimeMillis() - startTime;
        session.recordMoveTime(startTime);
        aiWorker.recordMoveTime(elapsed);
    }

    private void logMove(String move) {
        if (logger != null) {
            logger.recordMove(move, aiWorker.getBestScore(),
                    aiWorker.getCurrentDepth(), aiWorker.getNodesSearched());
        }
    }

    private boolean checkGameEnded(ChessBoard board, GameContext context) {
        int winStatus = board.getBitBoard().checkWinStatus();
        if (winStatus == 0) {
            return false;
        }

        boolean weWon = (context.weAreWhite() && winStatus > 0) ||
                (!context.weAreWhite() && winStatus < 0);
        context.setGameResult(weWon ? "WIN" : "LOSS");
        sendExit();
        return true;
    }

    private void handleNoMoveAvailable() throws IOException {
        client.sendMessage("exit");
    }

    private boolean isExitMessage(String message) {
        return message.equals("exit");
    }

    private boolean isGameOverMessage(String message, GameContext context) {
        if (!message.startsWith("GameOver")) {
            return false;
        }

        String color = context.weAreWhite() ? "WHITE" : "BLACK";
        boolean weWon = message.contains(color);
        context.setGameResult(weWon ? "WIN" : "LOSS");
        return true;
    }

    private boolean isTournamentMessage(String message) {
        return message.equals("Begin") ||
               message.startsWith("TOURNAMENT") ||
               message.equals("Reset") ||
               message.startsWith("Setup");
    }

    private void handleInvalidMove(GameContext context) throws IOException {
        System.err.println("Opponent disqualified for repeated invalid moves");
        if (logger != null) {
            logger.endGame("WIN", "opponent_cheated");
        }
        client.sendMessage("exit");
        context.setGameResult("WIN");
    }

    private void applyOpponentMove(String move, ChessBoard board) {
        board.applyMove(move);
        aiWorker.updatePosition(board.getBitBoard(), move);
    }

    private void sendExit() {
        try {
            client.sendMessage("exit");
            session.readNextMessage(); // Consume response
        } catch (Exception e) {
            // Game ending
        }
    }
}