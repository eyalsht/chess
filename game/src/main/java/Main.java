import java.io.IOException;
import board.ChessBoard;
import ai.AIWorker;
import ai.TranspositionTable;
import ai.GameLogger;
import gameHelpers.*;
import client.*;



public class Main {
    // Shared resources
    private static final TranspositionTable SHARED_TT = new TranspositionTable();
    private static GameLogger gameLogger = null;
    private static GameConfiguration gameConfiguration = null;

    // Game state
    private static int currentGameNumber = 0;
    private static String currentDifficulty = "MEDIUM";
    private static int currentRandomPlies = 1;
    private static boolean tournamentMode = false;

    public static void main(String[] args) {
        GameMode mode = determineMode(args);

        switch (mode) {
            case INTERACTIVE -> runInteractiveMode(args);
            case TOURNAMENT -> runTournamentMode(args);
            case SINGLE_GAME -> runSingleGameMode(args);
            case INVALID -> displayUsageAndExit();
        }
    }

    // ========== Mode Determination ==========

    private static GameMode determineMode(String[] args) {
        if (isInteractiveMode(args)) return GameMode.INTERACTIVE;
        if (args.length < 2) return GameMode.INVALID;
        if (args.length >= 6) return GameMode.TOURNAMENT;
        return GameMode.SINGLE_GAME;
    }

    private static boolean isInteractiveMode(String[] args) {
        return args.length > 0 &&
                (args[0].equalsIgnoreCase("--interactive") ||
                        args[0].equalsIgnoreCase("--launcher"));
    }

    // ========== Interactive Mode ==========

    private static void runInteractiveMode(String[] args) {
        if (args.length < 3) {
            displayInteractiveUsage();
            System.exit(1);
        }

        String ip = args[1];
        int port = parsePort(args[2]);

        launchConfigurationMenu();
        runSingleGame(ip, port);
    }

    private static void launchConfigurationMenu() {
        System.out.println("\nStarting Chess Game in Interactive Mode...\n");
        gameConfiguration = GameLauncher.launch();
        GameLauncher.displayConfigurationSummary(gameConfiguration);
    }

    // ========== Tournament Mode ==========

    private static void runTournamentMode(String[] args) {
        TournamentConfig config = parseTournamentArgs(args);
        setupTournament(config);

        ConnectionInfo connection = connectToServer(config.ip, config.port);
        ChessBoard board = new ChessBoard();

        TournamentStats stats = playTournamentGames(connection, board, config.gameCount);

        closeConnection(connection);
        displayTournamentResults(stats, config.gameCount);
    }

    private static TournamentConfig parseTournamentArgs(String[] args) {
        return new TournamentConfig(
                args[0],
                parsePort(args[1]),
                args[2],
                Integer.parseInt(args[3]),
                Integer.parseInt(args[4]),
                args[5]
        );
    }

    private static void setupTournament(TournamentConfig config) {
        tournamentMode = true;
        currentDifficulty = config.difficulty;
        currentRandomPlies = config.randomPlies;

        try {
            gameLogger = new GameLogger(config.logFile);
        } catch (IOException e) {
            System.err.println("Could not create log file: " + e.getMessage());
        }
    }

    private static TournamentStats playTournamentGames(ConnectionInfo conn,
                                                        ChessBoard board,
                                                        int gameCount) {
        TournamentStats stats = new TournamentStats();

        for (int game = 1; game <= gameCount; game++) {
            currentGameNumber = game;
            boolean won = playOneGame(conn, board);
            stats.recordResult(won);
            displayProgress(stats);
        }

        return stats;
    }

    private static boolean playOneGame(ConnectionInfo conn, ChessBoard board) {
        try {
            String result = playGame(conn.client, conn.session, board);
            return result.equals("WIN");
        } catch (IOException e) {
            System.err.println("Game " + currentGameNumber + " error: " + e.getMessage());
            return false;
        }
    }

    private static void displayProgress(TournamentStats stats) {
        System.err.println("Progress: " + stats.wins + "/" + stats.totalGames() +
                " (" + String.format("%.1f", stats.winRate()) + "%)");
    }

    private static void displayTournamentResults(TournamentStats stats, int total) {
        if (gameLogger != null) {
            gameLogger.close();
        }

        System.err.println("\n========================================");
        System.err.println("TOURNAMENT COMPLETE");
        System.err.println("Final: " + stats.wins + " wins, " + stats.losses + " losses");
        System.err.println("Win rate: " + String.format("%.1f", 100.0 * stats.wins / total) + "%");
        System.err.println("========================================");
    }

    // ========== Single Game Mode ==========

    private static void runSingleGameMode(String[] args) {
        String ip = args[0];
        int port = parsePort(args[1]);
        runSingleGame(ip, port);
    }

    private static void runSingleGame(String ip, int port) {
        ConnectionInfo conn = connectToServer(ip, port);
        ChessBoard board = new ChessBoard();

        try {
            currentGameNumber = 1;
            playGame(conn.client, conn.session, board);
        } catch (IOException e) {
            System.err.println("Error: " + e.getMessage());
        } finally {
            closeConnection(conn);
        }

        System.err.println("Game Over - GG");
    }

    // ========== Core Game Logic ==========

    private static String playGame(GameClient client, GameSession session, ChessBoard board)
            throws IOException {
        String firstMessage = session.readNextMessage();
        boolean myTurn = firstMessage.equals("Begin");
        boolean weAreWhite = myTurn;

        GameContext context = new GameContext(weAreWhite, currentGameNumber, currentDifficulty);
        GameInitializer initializer = createInitializer(session);
        AIWorker aiWorker = initializeGame(initializer, board, context, weAreWhite);

        if (!myTurn) {
            myTurn = handleOpponentFirstMove(client, session, board, aiWorker, firstMessage, context);
            if (!myTurn) return context.getGameResult();
        } else {
            aiWorker.updatePosition(board.getBitBoard(), null);
        }

        TurnHandler turnHandler = new TurnHandler(client, session, aiWorker, gameLogger);
        runGameLoop(session, board, context, turnHandler, myTurn);

        return finishGame(aiWorker, context);
    }

    private static GameInitializer createInitializer(GameSession session) {
        return new GameInitializer(session, SHARED_TT, gameLogger, gameConfiguration);
    }

    private static AIWorker initializeGame(GameInitializer initializer, ChessBoard board,
                                            GameContext context, boolean weAreWhite) {
        initializer.logGameStart(context);
        AIWorker worker = initializer.initializeAI(weAreWhite);
        initializer.initializeBoard(board);
        return worker;
    }

    private static boolean handleOpponentFirstMove(GameClient client, GameSession session,
                                                     ChessBoard board, AIWorker aiWorker,
                                                     String message, GameContext context)
            throws IOException {
        if (isGameEndingMessage(message)) {
            handleEarlyGameEnd(message, context);
            aiWorker.shutdown();
            return false;
        }

        MoveValidator validator = new MoveValidator(client, session);
        String validMove = validator.validateWithRetries(board, message);

        if (validMove == null) {
            handleCheating(context);
            aiWorker.shutdown();
            return false;
        }

        board.applyMove(validMove);
        aiWorker.updatePosition(board.getBitBoard(), validMove);
        return true;
    }

    private static void runGameLoop(GameSession session, ChessBoard board,
                                     GameContext context, TurnHandler turnHandler,
                                     boolean startMyTurn) throws IOException {
        boolean myTurn = startMyTurn;

        while (!isTimeExpired(session)) {
            if (myTurn) {
                if (!turnHandler.executeOurTurn(board, context)) break;
                myTurn = false;
            } else {
                if (!turnHandler.executeOpponentTurn(board, context)) break;
                myTurn = true;
            }
        }

        if (isTimeExpired(session)) {
            context.setGameResult("LOSS");
        }
    }

    private static String finishGame(AIWorker aiWorker, GameContext context) {
        aiWorker.shutdown();
        logGameEnd(context, aiWorker);
        return context.getGameResult();
    }

    private static void logGameEnd(GameContext context, AIWorker aiWorker) {
        if (gameLogger != null) {
            gameLogger.endGame(context.getGameResult(), context.getMoveCount() + " moves");
        }

        System.err.println("Ponder stats: " + aiWorker.getPonderHits() + " hits, " +
                aiWorker.getPonderMisses() + " misses, " + aiWorker.getPonderSkips() + " skips");
        System.err.println("Game #" + context.getGameNumber() + " Result: " +
                context.getGameResult() + " (" + context.getMoveCount() + " moves)");
    }

    // ========== Helper Methods ==========

    private static boolean isGameEndingMessage(String message) {
        return message.equals("exit") || message.startsWith("GameOver");
    }

    private static void handleEarlyGameEnd(String message, GameContext context) {
        String result = message.contains("BLACK") ? "WIN" : "LOSS";
        context.setGameResult(result);
        if (gameLogger != null) {
            gameLogger.endGame(result, "opponent_resigned");
        }
    }

    private static void handleCheating(GameContext context) {
        context.setGameResult("WIN");
        if (gameLogger != null) {
            gameLogger.endGame("WIN", "opponent_cheated");
        }
    }

    private static boolean isTimeExpired(GameSession session) {
        return session.isGameOver();
    }

    private static ConnectionInfo connectToServer(String ip, int port) {
        GameClient client = new GameClient(ip, port);

        try {
            client.connect();
        } catch (IOException e) {
            System.err.println("Error connecting: " + e.getMessage());
            System.exit(1);
        }

        GameSession session = new GameSession(client);
        try {
            session.initialize();
        } catch (IOException e) {
            System.err.println("Error initializing: " + e.getMessage());
            closeClient(client);
            System.exit(1);
        }

        return new ConnectionInfo(client, session);
    }

    private static void closeConnection(ConnectionInfo conn) {
        closeClient(conn.client);
    }

    private static void closeClient(GameClient client) {
        try {
            client.close();
        } catch (IOException e) {
            // Ignore
        }
    }

    private static int parsePort(String portStr) {
        try {
            return Integer.parseInt(portStr);
        } catch (NumberFormatException e) {
            System.err.println("Error: Port must be a number");
            System.exit(1);
            return -1;
        }
    }

    // ========== Display Methods ==========

    private static void displayUsageAndExit() {
        System.err.println("Usage:");
        System.err.println("  Interactive:  java -jar Chess.jar --interactive <ip> <port>");
        System.err.println("  Single game:  java -jar Chess.jar <ip> <port>");
        System.err.println("  Tournament:   java -jar Chess.jar <ip> <port> <difficulty> <randomPlies> <gameCount> <logFile>");
        System.err.println();
        System.err.println("Interactive mode launches a menu to configure the game before connecting.");
        System.exit(1);
    }

    private static void displayInteractiveUsage() {
        System.err.println("Error: Interactive mode requires IP and port");
        System.err.println("Usage: java -jar Chess.jar --interactive <ip> <port>");
    }

    // ========== Inner Classes (Data Holders) ==========

    private enum GameMode {
        INTERACTIVE, TOURNAMENT, SINGLE_GAME, INVALID
    }

    private static class ConnectionInfo {
        final GameClient client;
        final GameSession session;

        ConnectionInfo(GameClient client, GameSession session) {
            this.client = client;
            this.session = session;
        }
    }

    private static class TournamentConfig {
        final String ip;
        final int port;
        final String difficulty;
        final int randomPlies;
        final int gameCount;
        final String logFile;

        TournamentConfig(String ip, int port, String difficulty, int randomPlies, int gameCount, String logFile) {
            this.ip = ip;
            this.port = port;
            this.difficulty = difficulty;
            this.randomPlies = randomPlies;
            this.gameCount = gameCount;
            this.logFile = logFile;
        }
    }

    private static class TournamentStats {
        int wins = 0;
        int losses = 0;

        void recordResult(boolean won) {
            if (won) wins++;
            else losses++;
        }

        int totalGames() {
            return wins + losses;
        }

        double winRate() {
            return 100.0 * wins / totalGames();
        }
    }
}