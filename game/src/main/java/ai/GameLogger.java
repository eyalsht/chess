package ai;

import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Logs game statistics and identifies interesting games for documentation.
 */
public class GameLogger {

    private final String logFilePath;
    private final PrintWriter writer;
    private final List<GameRecord> games;

    // Current game tracking
    private int currentGameNumber;
    private String difficulty;
    private int randomPlies;
    private boolean weAreWhite;
    private long gameStartTime;
    private int maxDepthReached;
    private long totalNodesSearched;
    private int moveCount;
    private List<String> moves;
    private List<Integer> evaluations;
    private int biggestAdvantage;
    private int biggestDisadvantage;
    private boolean hadComeback;
    private String outcome;

    public GameLogger(String logFilePath) throws IOException {
        this.logFilePath = logFilePath;
        this.writer = new PrintWriter(new FileWriter(logFilePath, true));
        this.games = new ArrayList<>();
        this.moves = new ArrayList<>();
        this.evaluations = new ArrayList<>();

        // Write header
        writer.println("=" .repeat(80));
        writer.println("CHESS AI TOURNAMENT LOG");
        writer.println("Started: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        writer.println("=".repeat(80));
        writer.println();
        writer.flush();
    }

    public void startGame(int gameNumber, String difficulty, int randomPlies, boolean weAreWhite) {
        this.currentGameNumber = gameNumber;
        this.difficulty = difficulty;
        this.randomPlies = randomPlies;
        this.weAreWhite = weAreWhite;
        this.gameStartTime = System.currentTimeMillis();
        this.maxDepthReached = 0;
        this.totalNodesSearched = 0;
        this.moveCount = 0;
        this.moves.clear();
        this.evaluations.clear();
        this.biggestAdvantage = 0;
        this.biggestDisadvantage = 0;
        this.hadComeback = false;
        this.outcome = "unknown";
    }

    public void recordMove(String move, int evaluation, int depth, long nodes) {
        moves.add(move);
        evaluations.add(evaluation);
        moveCount++;

        if (depth > maxDepthReached) {
            maxDepthReached = depth;
        }
        totalNodesSearched += nodes;

        // Track advantage swings
        if (evaluation > biggestAdvantage) {
            biggestAdvantage = evaluation;
        }
        if (evaluation < biggestDisadvantage) {
            biggestDisadvantage = evaluation;
        }

        // Detect comeback: was losing badly, now winning
        if (evaluations.size() >= 2) {
            int prevEval = evaluations.get(evaluations.size() - 2);
            if ((prevEval < -200 && evaluation > 100) || (prevEval > 200 && evaluation < -100)) {
                hadComeback = true;
            }
        }
    }

    public void endGame(String outcome, String reason) {
        this.outcome = outcome;
        long duration = System.currentTimeMillis() - gameStartTime;

        GameRecord record = new GameRecord(
            currentGameNumber, difficulty, randomPlies, weAreWhite,
            outcome, reason, moveCount, maxDepthReached, totalNodesSearched,
            duration, biggestAdvantage, biggestDisadvantage, hadComeback,
            new ArrayList<>(moves), new ArrayList<>(evaluations)
        );
        games.add(record);

        // Determine if this game is interesting
        boolean isInteresting = isInterestingGame(record);

        // Log the game
        logGame(record, isInteresting);
    }

    private boolean isInterestingGame(GameRecord record) {
        // Quick decisive win (< 20 moves)
        if (record.outcome.equals("WIN") && record.moveCount < 20) {
            return true;
        }

        // Long battle (> 50 moves)
        if (record.moveCount > 50) {
            return true;
        }

        // Comeback game
        if (record.hadComeback) {
            return true;
        }

        // Large evaluation swings (exciting game)
        if (record.biggestAdvantage > 300 && record.biggestDisadvantage < -300) {
            return true;
        }

        // Very deep search achieved
        if (record.maxDepthReached >= 15) {
            return true;
        }

        // Hard difficulty loss (learning opportunity)
        if (record.difficulty.equals("HARD") && record.outcome.equals("LOSS")) {
            return true;
        }

        // Easy difficulty loss (concerning)
        if (record.difficulty.equals("EASY") && record.outcome.equals("LOSS")) {
            return true;
        }

        return false;
    }

    private void logGame(GameRecord record, boolean isInteresting) {
        writer.println("-".repeat(60));
        if (isInteresting) {
            writer.println("*** INTERESTING GAME ***");
        }
        writer.printf("Game #%d | Difficulty: %s | Random Plies: %d%n",
            record.gameNumber, record.difficulty, record.randomPlies);
        writer.printf("Playing as: %s | Outcome: %s (%s)%n",
            record.weAreWhite ? "WHITE" : "BLACK", record.outcome, record.reason);
        writer.printf("Moves: %d | Max Depth: %d | Nodes: %,d | Time: %.1fs%n",
            record.moveCount, record.maxDepthReached, record.nodesSearched, record.durationMs / 1000.0);
        writer.printf("Eval Range: [%d, %d] | Comeback: %s%n",
            record.biggestDisadvantage, record.biggestAdvantage, record.hadComeback ? "YES" : "no");

        if (isInteresting) {
            writer.println();
            writer.println("Move sequence:");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < record.moves.size(); i++) {
                if (i > 0 && i % 10 == 0) {
                    writer.println(sb.toString());
                    sb = new StringBuilder();
                }
                sb.append(String.format("%s(%d) ", record.moves.get(i), record.evaluations.get(i)));
            }
            if (sb.length() > 0) {
                writer.println(sb.toString());
            }

            // Add analysis notes
            writer.println();
            writer.println("Analysis:");
            if (record.outcome.equals("WIN") && record.moveCount < 20) {
                writer.println("- Quick victory - opponent made critical mistake early");
            }
            if (record.hadComeback) {
                writer.println("- Comeback game - recovered from bad position");
            }
            if (record.moveCount > 50) {
                writer.println("- Long endgame battle - good technique required");
            }
            if (record.maxDepthReached >= 15) {
                writer.println("- Deep search achieved - complex position well analyzed");
            }
            if (record.difficulty.equals("EASY") && record.outcome.equals("LOSS")) {
                writer.println("- CONCERNING: Lost an easy game - needs investigation");
            }
        }

        writer.println();
        writer.flush();
    }

    public void writeSummary() {
        int wins = 0, losses = 0;
        int easyWins = 0, easyLosses = 0;
        int mediumWins = 0, mediumLosses = 0;
        int hardWins = 0, hardLosses = 0;
        int interestingCount = 0;

        for (GameRecord g : games) {
            if (g.outcome.equals("WIN")) {
                wins++;
                switch (g.difficulty) {
                    case "EASY": easyWins++; break;
                    case "MEDIUM": mediumWins++; break;
                    case "HARD": hardWins++; break;
                }
            } else {
                losses++;
                switch (g.difficulty) {
                    case "EASY": easyLosses++; break;
                    case "MEDIUM": mediumLosses++; break;
                    case "HARD": hardLosses++; break;
                }
            }
            if (isInterestingGame(g)) {
                interestingCount++;
            }
        }

        writer.println();
        writer.println("=".repeat(80));
        writer.println("TOURNAMENT SUMMARY");
        writer.println("=".repeat(80));
        writer.println();
        writer.printf("Total Games: %d%n", games.size());
        writer.printf("Overall: %d wins, %d losses (%.1f%% win rate)%n",
            wins, losses, 100.0 * wins / games.size());
        writer.println();
        writer.println("By Difficulty:");
        writer.printf("  EASY:   %d wins, %d losses%n", easyWins, easyLosses);
        writer.printf("  MEDIUM: %d wins, %d losses%n", mediumWins, mediumLosses);
        writer.printf("  HARD:   %d wins, %d losses%n", hardWins, hardLosses);
        writer.println();
        writer.printf("Interesting games: %d (%.1f%%)%n",
            interestingCount, 100.0 * interestingCount / games.size());
        writer.println();
        writer.println("Ended: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        writer.println("=".repeat(80));
        writer.flush();
    }

    public void close() {
        writeSummary();
        writer.close();
    }

    public int getWinCount() {
        return (int) games.stream().filter(g -> g.outcome.equals("WIN")).count();
    }

    public int getLossCount() {
        return (int) games.stream().filter(g -> g.outcome.equals("LOSS")).count();
    }

    public int getGameCount() {
        return games.size();
    }

    /**
     * Record for storing game data.
     */
    private static class GameRecord {
        final int gameNumber;
        final String difficulty;
        final int randomPlies;
        final boolean weAreWhite;
        final String outcome;
        final String reason;
        final int moveCount;
        final int maxDepthReached;
        final long nodesSearched;
        final long durationMs;
        final int biggestAdvantage;
        final int biggestDisadvantage;
        final boolean hadComeback;
        final List<String> moves;
        final List<Integer> evaluations;

        GameRecord(int gameNumber, String difficulty, int randomPlies, boolean weAreWhite,
                   String outcome, String reason, int moveCount, int maxDepthReached,
                   long nodesSearched, long durationMs, int biggestAdvantage,
                   int biggestDisadvantage, boolean hadComeback,
                   List<String> moves, List<Integer> evaluations) {
            this.gameNumber = gameNumber;
            this.difficulty = difficulty;
            this.randomPlies = randomPlies;
            this.weAreWhite = weAreWhite;
            this.outcome = outcome;
            this.reason = reason;
            this.moveCount = moveCount;
            this.maxDepthReached = maxDepthReached;
            this.nodesSearched = nodesSearched;
            this.durationMs = durationMs;
            this.biggestAdvantage = biggestAdvantage;
            this.biggestDisadvantage = biggestDisadvantage;
            this.hadComeback = hadComeback;
            this.moves = moves;
            this.evaluations = evaluations;
        }
    }
}
