package client;

import java.io.IOException;

/**
 * Manages the game session state and handles the initialization protocol with the server.
 *
 * Protocol for server2p.exe:
 * 1. Client sends "OK" first
 * 2. Server sends "Setup ..." -> client replies "OK"
 * 3. Server sends "Time N" -> client replies "OK"
 * 4. Server sends "Begin" to WHITE only -> game loop starts
 */
public class GameSession {
    private GameClient client;
    private String setup;        // the board configuration from server
    private int totalTime;       // total time allowed for the game (in minutes)
    private long startTime;      // when the game started
    private long timeUsed;       // how much time we've used so far

    public GameSession(GameClient client) {
        this.client = client;
        this.timeUsed = 0;
    }

    /**
     * Performs the handshake with server2p.exe:
     * 1. Client sends "OK" first
     * 2. Receive "Setup ..." -> send "OK"
     * 3. Receive "Time N" -> send "OK"
     */
    public void initialize() throws IOException {
        // Step 1: Client announces readiness first
        client.sendMessage("OK");
        System.err.println("Sent initial OK");

        // Step 2: Get the board setup
        String message = readGameMessage();
        if (!message.startsWith("Setup")) {
            throw new IOException("Expected Setup, got: " + message);
        }
        this.setup = message;
        System.err.println("Setup: " + setup);
        client.sendMessage("OK");

        // Step 3: Get time control settings
        message = readGameMessage();
        System.err.println("Time message: " + message);

        // Parse "Time N" where N is minutes
        if (message.startsWith("Time ")) {
            this.totalTime = Integer.parseInt(message.substring(5).trim());
        } else {
            // Fallback: try to parse as space-separated
            String[] parts = message.split("\\s+");
            this.totalTime = Integer.parseInt(parts[parts.length - 1]);
        }
        System.err.println("Total time: " + totalTime + " minutes");

        client.sendMessage("OK");

        // Start the clock!
        this.startTime = System.currentTimeMillis();

        System.err.println("Initialization complete!");
    }

    /**
     * Read a game message, handling server control messages transparently.
     * Handles "TournamentAccepted N" and "Reset" messages.
     */
    private String readGameMessage() throws IOException {
        while (true) {
            String msg = client.readMessage();

            if (msg.startsWith("TournamentAccepted")) {
                System.err.println("[server control: " + msg + "]");
                continue;
            }

            if (msg.equals("Reset")) {
                client.sendMessage("Ready");
                System.err.println("[reset/ready - waiting for next round]");
                continue;
            }

            return msg;
        }
    }

    /**
     * Read the next game message (for use in game loop).
     * Handles control messages transparently.
     */
    public String readNextMessage() throws IOException {
        return readGameMessage();
    }

    public String getSetup() {
        return setup;
    }

    public int getTotalTime() {
        return totalTime;
    }

    public long getStartTime() {
        return startTime;
    }

    public long getTimeUsed() {
        return timeUsed;
    }

    public long getMoveStartTime() {
        return System.currentTimeMillis();
    }

    public void recordMoveTime(long moveStartTime) {
        long moveEndTime = System.currentTimeMillis();
        long moveTime = moveEndTime - moveStartTime;
        this.timeUsed += moveTime;

        System.err.println("Move took: " + moveTime + "ms");
        System.err.println("Total time used: " + (this.timeUsed / 1000) + "s");
    }

    public long getMoveTimeUsed() {
        return timeUsed;
    }

    public long getRemainTimeMs() {
        long totalTimeMs = (long) this.totalTime * 60 * 1000;
        return totalTimeMs - this.timeUsed;
    }

    public boolean isGameOver() {
        return getRemainTimeMs() <= 0;
    }

    public boolean isTimeLow() {
        long remainTimeMs = getRemainTimeMs();
        long totalTimeMs = (long) this.totalTime * 60 * 1000;
        return remainTimeMs < (totalTimeMs * 0.2);
    }
}
