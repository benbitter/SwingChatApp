package com.chat.server;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.*;
import java.util.concurrent.*;

public class Server {
    private final int port;
    private final Database db;

    // roomName -> set of ClientHandlers
    private final Map<String, Set<ClientHandler>> rooms = new ConcurrentHashMap<>();

    private final Set<ClientHandler> clients = ConcurrentHashMap.newKeySet();

    public Server(int port, String mongoUri) {
        this.port = port;
        db = new Database(mongoUri);
    }

    public void start() throws IOException {
        ServerSocket serverSocket = new ServerSocket(port);
        System.out.println("Server started on port " + port);
        ExecutorService pool = Executors.newCachedThreadPool();

        while (true) {
            Socket client = serverSocket.accept();
            ClientHandler handler = new ClientHandler(client, this);
            clients.add(handler);
            pool.submit(handler);
        }
    }

    public Database getDatabase() {
        return db;
    }

    public void joinRoom(String room, ClientHandler client) {
        rooms.computeIfAbsent(room, k -> ConcurrentHashMap.newKeySet()).add(client);
    }

    public void leaveRoom(String room, ClientHandler client) {
        Set<ClientHandler> set = rooms.get(room);
        if (set != null) {
            set.remove(client);
            if (set.isEmpty())
                rooms.remove(room);
        }
    }

    public void broadcastToRoom(String room, String message, ClientHandler sender) {
        Set<ClientHandler> set = rooms.get(room);
        if (set == null)
            return;
        for (ClientHandler ch : set) {
            if (ch != sender)
                ch.send(message);
        }
    }

    public static void main(String[] args) throws IOException {
        int port = 5555;
        // TODO: replace with your MongoDB Atlas connection string
        String mongoUri = "mongodb+srv://princeraj1504:Prince1504@cluster0.xxwsdh6.mongodb.net/chatdb?retryWrites=true&w=majority&tls=true";
        Server server = new Server(port, mongoUri);
        server.start();
    }
}

class ClientHandler implements Runnable {
    private final Socket socket;
    private final Server server;
    private BufferedReader in;
    private PrintWriter out;
    private String username;
    private final Set<String> joinedRooms = new HashSet<>();

    public ClientHandler(Socket socket, Server server) {
        this.socket = socket;
        this.server = server;
    }

    @Override
    public void run() {
        try {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);
            String line;
            while ((line = in.readLine()) != null) {
                // Protocol: COMMAND|payload-json
                // Simple pipe separated protocol
                String[] parts = line.split("\\|", 2);
                String cmd = parts[0];
                String payload = parts.length > 1 ? parts[1] : "";
                switch (cmd) {
                    case "REGISTER": {
                        // payload: username:password
                        String[] p = payload.split(":", 2);
                        boolean ok = server.getDatabase().registerUser(p[0], p[1]);
                        out.println(ok ? "REGISTER_OK" : "REGISTER_FAIL");
                        break;
                    }

                    case "LOGIN": {
                        String[] p = payload.split(":", 2);
                        boolean ok = server.getDatabase().authenticate(p[0], p[1]);
                        if (ok)
                            this.username = p[0];
                        out.println(ok ? "LOGIN_OK" : "LOGIN_FAIL");
                        break;
                    }
                    case "CREATE_ROOM": {
                        String room = payload;
                        server.joinRoom(room, this);
                        joinedRooms.add(room);
                        out.println("ROOM_CREATED|" + room);
                        break;
                    }
                    case "JOIN_ROOM": {
                        String room = payload;
                        server.joinRoom(room, this);
                        joinedRooms.add(room);
                        out.println("JOINED_ROOM|" + room);
                        break;
                    }
                    case "LEAVE_ROOM": {
                        String room = payload;
                        server.leaveRoom(room, this);
                        joinedRooms.remove(room);
                        out.println("LEFT_ROOM|" + room);
                        break;
                    }
                    case "MSG": {
                        // payload: room:message
                        String[] p = payload.split(":", 2);
                        String room = p[0];
                        String msg = p[1];
                        String full = "MSG|" + room + ":" + username + ":" + msg;
                        server.broadcastToRoom(room, full, this);
                        break;
                    }
                    default:
                        out.println("UNKNOWN_CMD");
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            try {
                for (String room : joinedRooms)
                    server.leaveRoom(room, this);
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    public void send(String message) {
        out.println(message);
    }
}
