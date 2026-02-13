package gameHelpers;

import board.ChessBoard;
import ai.AIWorker;
import ai.TranspositionTable;
import ai.GameLogger;
import client.GameSession;

/**
 * Handles game initialization and setup.
 *
 * Clean Code principles:
 * - Single Responsibility: Only initializes games
 * - Small methods: Each setup step is separate
 * - Dependency Injection: Receives dependencies via constructor
 */
public class GameInitializer {
    private final GameSession session;
    private final TranspositionTable transpositionTable;
    private final GameLogger logger;
    private final GameConfiguration configuration;

    public GameInitializer(GameSession session, TranspositionTable tt,
                           GameLogger logger, GameConfiguration config) {
        this.session = session;
        this.transpositionTable = tt;
        this.logger = logger;
        this.configuration = config;
    }

    /**
     * Initializes the AI worker for this game.
     */
    public AIWorker initializeAI(boolean weAreWhite) {
        AIWorker worker = createAIWorker(weAreWhite);
        setTotalTime(worker);
        startAIThread(worker);
        return worker;
    }

    /**
     * Initializes the chess board with appropriate setup.
     */
    public void initializeBoard(ChessBoard board) {
        String setup = determineSetup();
        board.initFromSetup(setup);
        logSetupSource();
    }

    /**
     * Logs game start information.
     */
    public void logGameStart(GameContext context) {
        printGameInfo(context);
        logToFile(context);
    }

    private AIWorker createAIWorker(boolean weAreWhite) {
        return new AIWorker(weAreWhite, transpositionTable);
    }

    private void setTotalTime(AIWorker worker) {
        long totalTimeMs = (long) session.getTotalTime() * 60 * 1000;
        worker.setTotalTime(totalTimeMs);
    }

    private void startAIThread(AIWorker worker) {
        Thread thread = new Thread(worker);
        thread.setDaemon(true);
        thread.start();
    }

    private String determineSetup() {
        return (configuration != null)
                ? configuration.getBoardSetup()
                : session.getSetup();
    }

    private void logSetupSource() {
        if (configuration != null) {
            System.err.println("Using custom board setup from launcher");
        }
    }

    private void printGameInfo(GameContext context) {
        String color = context.weAreWhite() ? "WHITE" : "BLACK";
        System.err.println("Game #" + context.getGameNumber() +
                " | " + context.getDifficulty() +
                " | Playing as: " + color);
    }

    private void logToFile(GameContext context) {
        if (logger != null) {
            logger.startGame(context.getGameNumber(),
                    context.getDifficulty(),
                    1, // randomPlies - could be passed as parameter
                    context.weAreWhite());
        }
    }
}