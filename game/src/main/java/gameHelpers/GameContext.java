package gameHelpers;

/**
 * Holds the state of an ongoing chess game.
 *
 * Clean Code principles:
 * - Single Responsibility: Only manages game state
 * - Encapsulation: Private fields with public getters/setters
 * - No business logic - just data holder
 */
public class GameContext {
    private final boolean weAreWhite;
    private final int gameNumber;
    private final String difficulty;
    private int moveCount;
    private String gameResult;

    public GameContext(boolean weAreWhite, int gameNumber, String difficulty) {
        this.weAreWhite = weAreWhite;
        this.gameNumber = gameNumber;
        this.difficulty = difficulty;
        this.moveCount = 0;
        this.gameResult = "UNKNOWN";
    }

    public boolean weAreWhite() {
        return weAreWhite;
    }

    public int getGameNumber() {
        return gameNumber;
    }

    public String getDifficulty() {
        return difficulty;
    }

    public int getMoveCount() {
        return moveCount;
    }

    public void incrementMoveCount() {
        this.moveCount++;
    }

    public String getGameResult() {
        return gameResult;
    }

    public void setGameResult(String result) {
        this.gameResult = result;
    }

    public boolean isWin() {
        return "WIN".equals(gameResult);
    }

    public boolean isLoss() {
        return "LOSS".equals(gameResult);
    }
}