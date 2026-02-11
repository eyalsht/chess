import java.io.IOException;
import board.ChessBoard;
import ai.MoveGenerator;
import ai.AIWorker;
import ai.TranspositionTable;
import ai.GameLogger;

public class Main {

    private static GameLogger gameLogger = null;
    private static int currentGameNumber = 0;
    private static String currentDifficulty = "MEDIUM";
    private static int currentRandomPlies = 1;

    // Shared transposition table across games for tournament mode
    private static TranspositionTable sharedTT = new TranspositionTable();
    private static AIWorker aiWorker = null;
    private static Thread aiThread = null;

    // Tournament mode flag
    private static boolean tournamentMode = false;

    private static String playGame(GameClient client, GameSession gameSession, ChessBoard board) throws IOException {
        String msg = gameSession.readNextMessage();

        boolean myTurn = msg.equals("Begin");
        boolean weAreWhite = myTurn;

        System.err.println("Game #" + currentGameNumber + " | " + currentDifficulty + " | Playing as: " + (weAreWhite ? "WHITE" : "BLACK"));

        if (gameLogger != null) {
            gameLogger.startGame(currentGameNumber, currentDifficulty, currentRandomPlies, weAreWhite);
        }

        // Shutdown previous AIWorker if any
        if (aiWorker != null) {
            aiWorker.shutdown();
        }

        // Create new AIWorker with shared TT, using the server's total game time
        aiWorker = new AIWorker(weAreWhite, sharedTT);
        aiWorker.setTotalTime((long) gameSession.getTotalTime() * 60 * 1000);
        aiThread = new Thread(aiWorker);
        aiThread.setDaemon(true);
        aiThread.start();

        board.initStartPosition();

        if (!myTurn) {
            if (msg.equals("exit") || msg.startsWith("GameOver")) {
                String result = msg.contains("BLACK") ? "WIN" : "LOSS";
                if (gameLogger != null) gameLogger.endGame(result, "opponent_resigned");
                aiWorker.shutdown();
                return result;
            }
            board.applyMove(msg);
            // Start pondering after opponent's first move
            aiWorker.updatePosition(board.getBitBoard(), msg);
            myTurn = true;
        } else {
            // White's first move - start searching initial position
            aiWorker.updatePosition(board.getBitBoard(), null);
        }

        String gameResult = "UNKNOWN";
        int moveCount = 0;

        while (true) {
            if (gameSession.isGameOver()) {
                client.sendMessage("exit");
                gameResult = "LOSS";
                break;
            }

            if (myTurn) {
                long moveStart = System.currentTimeMillis();
                moveCount++;

                // Wait for AIWorker's search result (TimeManager controls actual search duration)
                long remaining = gameSession.getRemainTimeMs();
                String myMove = aiWorker.getBestMove(Math.max(remaining, 10000));

                if (myMove == null) {
                    // Emergency - get any legal move
                    java.util.List<MoveGenerator.Move> moves = MoveGenerator.generateMoves(board.getBitBoard());
                    if (!moves.isEmpty()) {
                        myMove = moves.get(0).toAlgebraic();
                    } else {
                        client.sendMessage("exit");
                        gameResult = "LOSS";
                        break;
                    }
                }

                if (gameLogger != null) {
                    gameLogger.recordMove(myMove, aiWorker.getBestScore(), aiWorker.getCurrentDepth(), aiWorker.getNodesSearched());
                }

                client.sendMessage(myMove);
                board.applyMove(myMove);

                long elapsed = System.currentTimeMillis() - moveStart;
                gameSession.recordMoveTime(moveStart);
                aiWorker.recordMoveTime(elapsed);

                // Check win
                int winStatus = board.getBitBoard().checkWinStatus();
                if (winStatus != 0) {
                    gameResult = (weAreWhite && winStatus > 0) || (!weAreWhite && winStatus < 0) ? "WIN" : "LOSS";
                    client.sendMessage("exit");
                    // Consume server's pending response to keep socket clean for next game
                    try { gameSession.readNextMessage(); } catch (Exception e) { /* game ending */ }
                    break;
                }

                myTurn = false;

            } else {
                msg = gameSession.readNextMessage();

                if (msg.equals("exit")) {
                    gameResult = "WIN";
                    break;
                }

                if (msg.startsWith("GameOver")) {
                    gameResult = msg.contains(weAreWhite ? "WHITE" : "BLACK") ? "WIN" : "LOSS";
                    break;
                }

                board.applyMove(msg);

                int winStatus = board.getBitBoard().checkWinStatus();
                if (winStatus != 0) {
                    gameResult = (weAreWhite && winStatus > 0) || (!weAreWhite && winStatus < 0) ? "WIN" : "LOSS";
                    client.sendMessage("exit");
                    break;
                }

                // Start pondering the new position immediately
                aiWorker.updatePosition(board.getBitBoard(), msg);

                myTurn = true;
            }
        }

        // Shutdown AIWorker for this game
        aiWorker.shutdown();

        if (gameLogger != null) {
            gameLogger.endGame(gameResult, moveCount + " moves");
        }

        System.err.println("Ponder stats: " + aiWorker.getPonderHits() + " hits, "
            + aiWorker.getPonderMisses() + " misses, " + aiWorker.getPonderSkips() + " skips");
        System.err.println("Game #" + currentGameNumber + " Result: " + gameResult + " (" + moveCount + " moves)");

        return gameResult;
    }

    private static void runTournament(String ip, int port, String difficulty, int randomPlies, int gameCount, String logFile) {
        tournamentMode = true;
        currentDifficulty = difficulty;
        currentRandomPlies = randomPlies;

        try {
            gameLogger = new GameLogger(logFile);
        } catch (IOException e) {
            System.err.println("Could not create log file: " + e.getMessage());
        }

        int wins = 0, losses = 0;

        GameClient client = new GameClient(ip, port);
        try {
            client.connect();
        } catch (IOException e) {
            System.err.println("Could not connect: " + e.getMessage());
            return;
        }

        GameSession gameSession = new GameSession(client);
        try {
            gameSession.initialize();
        } catch (IOException e) {
            System.err.println("Handshake failed: " + e.getMessage());
            try { client.close(); } catch (IOException ex) {}
            return;
        }

        ChessBoard board = new ChessBoard();

        for (int game = 1; game <= gameCount; game++) {
            currentGameNumber = game;

            try {
                String result = playGame(client, gameSession, board);
                if (result.equals("WIN")) wins++;
                else losses++;

                double winRate = 100.0 * wins / (wins + losses);
                System.err.println("Progress: " + wins + "/" + (wins + losses) + " (" + String.format("%.1f", winRate) + "%)");

            } catch (IOException e) {
                System.err.println("Game " + game + " error: " + e.getMessage());
                losses++;
            }
        }

        try { client.close(); } catch (IOException e) {}

        if (gameLogger != null) {
            gameLogger.close();
        }

        System.err.println("\n========================================");
        System.err.println("TOURNAMENT COMPLETE");
        System.err.println("Final: " + wins + " wins, " + losses + " losses");
        System.err.println("Win rate: " + String.format("%.1f", 100.0 * wins / gameCount) + "%");
        System.err.println("========================================");
    }

    public static void main(String[] args) {
        if (args.length < 2) {
            System.err.println("Usage:");
            System.err.println("  Single game: java -jar Chess.jar <ip> <port>");
            System.err.println("  Tournament:  java -jar Chess.jar <ip> <port> <difficulty> <randomPlies> <gameCount> <logFile>");
            System.exit(1);
        }

        String ip = args[0];
        int port;
        try {
            port = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            System.err.println("Error: Port must be a number");
            System.exit(1);
            return;
        }

        if (args.length >= 6) {
            String difficulty = args[2];
            int randomPlies = Integer.parseInt(args[3]);
            int gameCount = Integer.parseInt(args[4]);
            String logFile = args[5];
            runTournament(ip, port, difficulty, randomPlies, gameCount, logFile);
            return;
        }

        // Single game mode
        GameClient client = new GameClient(ip, port);
        try {
            client.connect();
        } catch (IOException e1) {
            System.err.println("Error connecting: " + e1.getMessage());
            System.exit(1);
        }

        GameSession gameSession = new GameSession(client);
        try {
            gameSession.initialize();
        } catch (IOException e) {
            System.err.println("Error initializing: " + e.getMessage());
            try { client.close(); } catch (IOException e1) {}
            System.exit(1);
        }

        ChessBoard board = new ChessBoard();
        board.initStartPosition();

        try {
            currentGameNumber = 1;
            playGame(client, gameSession, board);
        } catch (IOException e) {
            System.err.println("Error: " + e.getMessage());
        } finally {
            try { client.close(); } catch (IOException e) {}
        }

        System.err.println("Game Over - GG");
    }
}
