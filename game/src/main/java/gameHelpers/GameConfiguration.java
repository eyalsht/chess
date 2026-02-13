package gameHelpers;

/**
 * Data Transfer Object (DTO) that encapsulates game configuration.
 *
 * Immutable design following Clean Code principles:
 * - All fields are final (immutability)
 * - Validation in constructor
 * - Clear, intention-revealing names
 * - Single responsibility: hold configuration data
 */
public final class GameConfiguration {

    private final PlayerType whitePlayer;
    private final PlayerType blackPlayer;
    private final String boardSetup;

    /**
     * Creates a new game configuration.
     *
     * @param whitePlayer The type of player controlling white pieces
     * @param blackPlayer The type of player controlling black pieces
     * @param boardSetup  The board setup string (format: "Wa2 Wb2 Bg7...")
     * @throws IllegalArgumentException if any parameter is invalid
     */
    public GameConfiguration(PlayerType whitePlayer, PlayerType blackPlayer, String boardSetup) {
        validateConfiguration(whitePlayer, blackPlayer, boardSetup);

        this.whitePlayer = whitePlayer;
        this.blackPlayer = blackPlayer;
        this.boardSetup = boardSetup;
    }

    /**
     * Validates all configuration parameters.
     * Extracted to separate method following Single Responsibility Principle.
     */
    private void validateConfiguration(PlayerType whitePlayer, PlayerType blackPlayer, String boardSetup) {
        if (whitePlayer == null) {
            throw new IllegalArgumentException("White player type cannot be null");
        }
        if (blackPlayer == null) {
            throw new IllegalArgumentException("Black player type cannot be null");
        }
        if (boardSetup == null || boardSetup.trim().isEmpty()) {
            throw new IllegalArgumentException("Board setup cannot be null or empty");
        }
    }

    public PlayerType getWhitePlayer() {
        return whitePlayer;
    }

    public PlayerType getBlackPlayer() {
        return blackPlayer;
    }

    public String getBoardSetup() {
        return boardSetup;
    }

    /**
     * Checks if the game is Human vs Agent.
     */
    public boolean isHumanVsAgent() {
        return (whitePlayer == PlayerType.HUMAN && blackPlayer == PlayerType.AGENT) ||
               (whitePlayer == PlayerType.AGENT && blackPlayer == PlayerType.HUMAN);
    }

    /**
     * Checks if the game is Agent vs Agent.
     */
    public boolean isAgentVsAgent() {
        return whitePlayer == PlayerType.AGENT && blackPlayer == PlayerType.AGENT;
    }

    @Override
    public String toString() {
        return String.format("gameHelpers.GameConfiguration[White: %s, Black: %s, Setup: %s]",
                whitePlayer, blackPlayer,
                boardSetup.length() > 30 ? boardSetup.substring(0, 30) + "..." : boardSetup);
    }
}