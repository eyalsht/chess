package client;

import java.io.*;
import java.net.Socket;

/**
 * Handles TCP/IP connection with the game server.
 * This class manages the socket connection and message passing.
 */
public class GameClient {
    private Socket socket;
    private BufferedReader in;   // reading messages from server
    private PrintWriter out;     // sending messages to server
    private final String host;
    private final int port;
    private boolean connected;

    public GameClient(String host, int port) {
        this.host = host;
        this.port = port;
        this.connected = false;
    }

    /**
     * Opens a socket connection to the server.
     */
    public void connect() throws IOException {
        try {
            System.err.println("Connecting to " + host + ":" + port);
            socket = new Socket(host, port);
            // wrap the socket streams for easier reading/writing
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);  // true = autoflush
            connected = true;
            System.err.println("Connected to " + host + ":" + port + " Successfully!");
        } catch (IOException e) {
            System.err.println("Could not connect to the server." + e.getMessage());
            throw e;
        }
    }

    /**
     * Sends a message to the server.
     */
    public void sendMessage(String message) {
        if (!connected) {
            System.err.println("Client is not connected.");
            return;
        }
        out.println(message);
    }

    /**
     * Reads a message from the server (blocks until message arrives).
     */
    public String readMessage() throws IOException {
        if (!connected) {
            System.err.println("Client is not connected.");
            throw new IOException("Client is not connected.");
        }
        String message = in.readLine();  // blocks here until we get a line
        if (message == null) {
            // null means the server closed the connection
            System.err.println("Client is not connected.");
            throw new IOException("Client is not connected.");
        }
        return message;
    }

    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed();
    }

    /**
     * Closes all streams and the socket.
     */
    public void close() throws IOException {
        try {
            if (in != null) in.close();
            if (out != null) out.close();
            if (socket != null) socket.close();
            connected = false;
            System.err.println("Closed connection to the server.");
        } catch (IOException e) {
            System.err.println("Could not close the connection to the server." + e.getMessage() + ".");
        }
    }

    /**
     * Main loop that keeps reading messages and passing them to the handler.
     * Use this for the game loop after initialization.
     */
    public void messageLoop(MessageHandler messageHandler) throws IOException {
        String message;
        while ((message = readMessage()) != null) {
            messageHandler.handleMessage(message);
        }
    }

    /**
     * Callback interface for handling incoming messages.
     */
    public interface MessageHandler {
        void handleMessage(String message);
    }
}
