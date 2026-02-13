package gameHelpers;

/**
 * Represents the type of player in a chess game.
 *
 * Following Clean Code principles:
 * - Type-safe enum instead of strings or integers
 * - Clear, descriptive names
 */
public enum PlayerType {
    HUMAN("Human Player"),
    AGENT("AI Agent");

    private final String displayName;

    PlayerType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}