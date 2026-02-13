package gameHelpers;

import java.util.Scanner;

/**
 * Handles initial user interaction and game configuration for the chess game.
 *
 * Follows Clean Code and SOLID principles:
 * - Single Responsibility: Only handles user interaction and configuration
 * - Small, focused methods (each does one thing)
 * - Descriptive method names that reveal intent
 * - No business logic - delegates to appropriate classes
 */
public class GameLauncher {

    private static final String DEFAULT_SETUP = "Wa2 Wb2 Wc2 Wd2 We2 Wf2 Wg2 Wh2 Ba7 Bb7 Bc7 Bd7 Be7 Bf7 Bg7 Bh7";
    private static final Scanner scanner = new Scanner(System.in);

    /**
     * Launches the game configuration process.
     * Main entry point that orchestrates the configuration flow.
     *
     * @return gameHelpers.GameConfiguration object containing user's choices
     */
    public static GameConfiguration launch() {
        displayWelcomeBanner();
        int choice = getMenuChoice();
        return createConfigurationFromChoice(choice);
    }

    /**
     * Displays the welcome banner and menu options.
     * Separated for clarity and easy modification.
     */
    private static void displayWelcomeBanner() {
        System.out.println("═══════════════════════════════════════════════");
        System.out.println("        CHESS GAME - CONFIGURATION MENU        ");
        System.out.println("═══════════════════════════════════════════════");
        System.out.println();
        System.out.println("Please select a game mode:");
        System.out.println();
        System.out.println("  1. Human vs Agent");
        System.out.println("  2. Agent vs Agent");
        System.out.println("  3. Custom Setup");
        System.out.println();
        System.out.println("═══════════════════════════════════════════════");
    }

    /**
     * Gets and validates the user's menu choice.
     * Keeps prompting until a valid choice (1-3) is entered.
     *
     * @return Valid menu choice (1, 2, or 3)
     */
    private static int getMenuChoice() {
        while (true) {
            System.out.print("Enter your choice (1-3): ");

            if (!scanner.hasNextInt()) {
                scanner.nextLine(); // Clear invalid input
                displayInvalidChoiceMessage();
                continue;
            }

            int choice = scanner.nextInt();
            scanner.nextLine(); // Consume newline

            if (isValidChoice(choice)) {
                return choice;
            }

            displayInvalidChoiceMessage();
        }
    }

    /**
     * Validates if the choice is within acceptable range.
     * Extracted to separate method for clarity and potential reuse.
     *
     * @param choice The user's input
     * @return true if choice is 1, 2, or 3
     */
    private static boolean isValidChoice(int choice) {
        return choice >= 1 && choice <= 3;
    }

    /**
     * Displays error message for invalid input.
     * Centralized message handling.
     */
    private static void displayInvalidChoiceMessage() {
        System.out.println(" Invalid choice. Please enter 1, 2, or 3.");
        System.out.println();
    }

    /**
     * Creates appropriate gameHelpers.GameConfiguration based on user's menu choice.
     * Factory-like method that delegates to specific configuration creators.
     *
     * @param choice The validated menu choice
     * @return Configured gameHelpers.GameConfiguration object
     */
    private static GameConfiguration createConfigurationFromChoice(int choice) {
        return switch (choice) {
            case 1 -> createHumanVsAgentConfiguration();
            case 2 -> createAgentVsAgentConfiguration();
            case 3 -> createCustomConfiguration();
            default -> throw new IllegalStateException("Unexpected choice: " + choice);
        };
    }

    /**
     * Creates configuration for Human vs Agent game.
     * Uses default board setup.
     */
    private static GameConfiguration createHumanVsAgentConfiguration() {
        System.out.println("\n✓ Selected: Human vs Agent");
        PlayerType humanColor = chooseHumanColor();

        PlayerType whitePlayer = (humanColor == PlayerType.HUMAN) ? PlayerType.HUMAN : PlayerType.AGENT;
        PlayerType blackPlayer = (humanColor == PlayerType.HUMAN) ? PlayerType.AGENT : PlayerType.HUMAN;

        System.out.println("Using default board setup.");
        return new GameConfiguration(whitePlayer, blackPlayer, DEFAULT_SETUP);
    }

    /**
     * Prompts user to choose which color they want to play as.
     *
     * @return gameHelpers.PlayerType.HUMAN (the actual color will be determined by the caller)
     */
    private static PlayerType chooseHumanColor() {
        System.out.println("\nChoose your color:");
        System.out.println("  1. Play as White");
        System.out.println("  2. Play as Black");

        while (true) {
            System.out.print("Enter choice (1-2): ");

            if (!scanner.hasNextInt()) {
                scanner.nextLine();
                System.out.println(" Invalid input. Please enter 1 or 2.");
                continue;
            }

            int colorChoice = scanner.nextInt();
            scanner.nextLine();

            if (colorChoice == 1 || colorChoice == 2) {
                return PlayerType.HUMAN; // Color assignment handled by caller
            }

            System.out.println(" Invalid choice. Please enter 1 or 2.");
        }
    }

    /**
     * Creates configuration for Agent vs Agent game.
     * Uses default board setup.
     */
    private static GameConfiguration createAgentVsAgentConfiguration() {
        System.out.println("\n✓ Selected: Agent vs Agent");
        System.out.println("Using default board setup.");
        return new GameConfiguration(PlayerType.AGENT, PlayerType.AGENT, DEFAULT_SETUP);
    }

    /**
     * Creates configuration with custom board setup.
     * Prompts user to paste their setup string.
     */
    private static GameConfiguration createCustomConfiguration() {
        System.out.println("\n✓ Selected: Custom Setup");
        System.out.println();
        System.out.println("Enter your custom setup string:");
        System.out.println("Format: Wa2 Wb2 Bg7 Bh7 ... (W=White, B=Black, followed by square)");
        System.out.println("Or press Enter to use default setup.");
        System.out.print("> ");

        String setupString = scanner.nextLine().trim();

        if (setupString.isEmpty()) {
            System.out.println("Using default setup.");
            setupString = DEFAULT_SETUP;
        } else {
            System.out.println("✓ Custom setup accepted.");
        }

        // For custom setup, default to Agent vs Agent
        System.out.println("Player configuration: Agent vs Agent");
        return new GameConfiguration(PlayerType.AGENT, PlayerType.AGENT, setupString);
    }

    /**
     * Displays the final configuration summary.
     * Useful for user confirmation before starting the game.
     *
     * @param config The game configuration to display
     */
    public static void displayConfigurationSummary(GameConfiguration config) {
        System.out.println();
        System.out.println("═══════════════════════════════════════════════");
        System.out.println("           GAME CONFIGURATION SUMMARY          ");
        System.out.println("═══════════════════════════════════════════════");
        System.out.println("White: " + config.getWhitePlayer());
        System.out.println("Black: " + config.getBlackPlayer());
        System.out.println("Setup: " + config.getBoardSetup());
        System.out.println("═══════════════════════════════════════════════");
        System.out.println();
    }

    /**
     * Example usage demonstrating the launcher.
     */
    public static void main(String[] args) {
        GameConfiguration config = launch();
        displayConfigurationSummary(config);

        // At this point, pass config to your game engine
        System.out.println("Ready to start game with configuration:");
        System.out.println(config);
    }
}