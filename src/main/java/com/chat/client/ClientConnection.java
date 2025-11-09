package com.chat.client;

import java.io.*;
import java.net.Socket;
import java.util.function.Consumer;

public class ClientConnection {
    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private final Consumer<String> onMessage;

    public ClientConnection(String host, int port, Consumer<String> onMessage) throws IOException {
        this.onMessage = onMessage;
        socket = new Socket(host, port);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        out = new PrintWriter(socket.getOutputStream(), true);
        Thread reader = new Thread(this::readLoop);
        reader.setDaemon(true);
        reader.start();
    }

    private void readLoop() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                onMessage.accept(line);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void sendRaw(String s) {
        out.println(s);
    }

    public void close() throws IOException {
        socket.close();
    }
}