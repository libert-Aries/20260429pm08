package com.chatroom;

import com.chatroom.client.ChatClient;

public class MainClient {
    private static final String DEFAULT_HOST = "localhost";
    private static final int DEFAULT_PORT = 9999;
    
    public static void main(String[] args) {
        String host = DEFAULT_HOST;
        int port = DEFAULT_PORT;
        
        if (args.length > 0) {
            host = args[0];
        }
        
        if (args.length > 1) {
            try {
                port = Integer.parseInt(args[1]);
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
        System.out.println("    Java NIO 聊天室客户端");
        System.out.println("========================================");
        System.out.println("服务器: " + host + ":" + port);
        System.out.println("========================================");
        
        ChatClient client = new ChatClient(host, port);
        
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n正在关闭客户端...");
            client.shutdown();
        }));
        
        client.start();
    }
}
