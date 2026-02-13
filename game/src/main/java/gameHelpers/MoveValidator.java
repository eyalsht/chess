package gameHelpers;

import board.ChessBoard;
import client.GameClient;
import client.GameSession;
import java.io.IOException;

import static ai.MoveGenerator.isValidMove;

/**
 * Validates chess moves and handles retry logic for invalid moves.
 *
 * Clean Code principles:
 * - Single Responsibility: Only validates moves
 * - Small methods: Each does one thing
 * - Clear naming: Method names reveal intent
 */
public class MoveValidator {
    private static final int MAX_RETRIES = 3;

    private final GameClient client;
    private final GameSession session;

    public MoveValidator(GameClient client, GameSession session) {
        this.client = client;
        this.session = session;
    }

    /**
     * Validates a move, allowing retries if invalid.
     *
     * @param board       The chess board
     * @param initialMove The first move attempt
     * @return Valid move or null if max retries exceeded
     * @throws IOException if network error occurs
     */
    public String validateWithRetries(ChessBoard board, String initialMove) throws IOException {
        String move = initialMove;

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            if (isValid(board, move)) {
                return move;
            }

            if (shouldRetry(attempt)) {
                move = requestRetry(move, attempt);
                if (isForfeit(move)) {
                    return null;
                }
            } else {
                logMaxRetriesExceeded();
                return null;
            }
        }

        return null;
    }

    private boolean isValid(ChessBoard board, String move) {
        return isValidMove(board, move);
    }

    private boolean shouldRetry(int attempt) {
        return attempt < MAX_RETRIES;
    }

    private String requestRetry(String invalidMove, int attempt) throws IOException {
        logInvalidMove(invalidMove, attempt);
        sendErrorMessage(invalidMove);
        return waitForNewMove();
    }

    private void logInvalidMove(String move, int attempt) {
        System.err.println("Opponent sent invalid move: " + move +
                " (Attempt " + attempt + "/" + MAX_RETRIES + ")");
    }

    private void sendErrorMessage(String invalidMove) throws IOException {
        String errorMsg = "INVALID_MOVE: " + invalidMove + " - Please send a valid move";
        client.sendMessage(errorMsg);
    }

    private String waitForNewMove() throws IOException {
        System.err.println("Waiting for opponent to send a valid move...");
        return session.readNextMessage();
    }

    private boolean isForfeit(String move) {
        if (move.equals("exit") || move.startsWith("GameOver")) {
            System.err.println("Opponent forfeited after invalid move");
            return true;
        }
        return false;
    }

    private void logMaxRetriesExceeded() {
        System.err.println("Max retries exceeded. Opponent disqualified for repeated invalid moves.");
    }
}