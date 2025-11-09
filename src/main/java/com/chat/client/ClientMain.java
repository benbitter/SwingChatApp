package com.chat.client;


public class ClientMain {
public static void main(String[] args) {
javax.swing.SwingUtilities.invokeLater(() -> new ClientUI("localhost", 5555));
}
}