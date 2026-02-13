package gameHelpers;

import board.ChessBoard;

/**
 * Example demonstrating how to integrate gameHelpers.GameLauncher with your chess game.
 *
 * This shows the clean separation of concerns:
 * - gameHelpers.GameLauncher handles user input
 * - gameHelpers.GameConfiguration carries the validated data
 * - Main game logic consumes the configuration
 */
public class GameLauncherExample {

    public static void main(String[] args) {
        // Step 1: Launch configuration menu (handles ALL user interaction)
        GameConfiguration config = GameLauncher.launch();

        // Step 2: Display summary for user confirmation
        GameLauncher.displayConfigurationSummary(config);

        // Step 3: Use the configuration to initialize the game
        initializeGame(config);
    }

    /**
     * Initializes the game using the provided configuration.
     * This method would contain your actual game logic.
     */
    private static void initializeGame(GameConfiguration config) {
        System.out.println("Initializing game...");

        // Create chess board
        ChessBoard board = new ChessBoard();

        // Initialize board with the setup from configuration
        board.initFromSetup(config.getBoardSetup());

        // Get player types
        PlayerType whitePlayer = config.getWhitePlayer();
        PlayerType blackPlayer = config.getBlackPlayer();

        System.out.println("✓ Board initialized");
        System.out.println("✓ White player: " + whitePlayer);
        System.out.println("✓ Black player: " + blackPlayer);

        // Now start your game loop based on player types
        if (config.isAgentVsAgent()) {
            System.out.println("Starting Agent vs Agent match...");
            // startAgentVsAgentGame(board);
        } else if (config.isHumanVsAgent()) {
            System.out.println("Starting Human vs Agent match...");
            // startHumanVsAgentGame(board, whitePlayer == gameHelpers.PlayerType.HUMAN);
        }
    }
}
