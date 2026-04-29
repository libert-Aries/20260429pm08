package com.chatroom;

import com.chatroom.server.ChatServer;

public class MainServer {
    private static final int DEFAULT_PORT = 9999;
    
    public static void main(String[] args) {
        int port = DEFAULT_PORT;
        
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
                if (port < 1 || port > 65535) {
                    System.out.println("端口号必须在 1-65535 之间，使用默认端口 " + DEFAULT_PORT);
                    port = DEFAULT_PORT;
                }
            } catch (NumberFormatException e) {
                System.out.println("无效的端口号，使用默认端口 " + DEFAULT_PORT);
                port = DEFAULT_PORT;
            }
        }
        
        System.out.println("========================================");
        System.out.println("    Java NIO 聊天室服务端");
        System.out.println("========================================");
        System.out.println("端口: " + port);
        System.out.println("按 Ctrl+C 停止服务");
        System.out.println("========================================");
        
        ChatServer server = new ChatServer(port);
        
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n正在关闭服务端...");
            server.shutdown();
        }));
        
        server.start();
    }
}
