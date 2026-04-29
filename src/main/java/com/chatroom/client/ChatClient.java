package com.chatroom.client;

import com.chatroom.common.Message;
import com.chatroom.common.MessageCodec;
import com.chatroom.common.MessageType;
import com.chatroom.common.ProtocolConstant;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Scanner;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChatClient {
    private static final String DEFAULT_HOST = "localhost";
    private static final int DEFAULT_PORT = 9999;
    private static final long HEARTBEAT_INTERVAL = 10000;
    private static final Pattern MENTION_PATTERN = Pattern.compile("@(\\w+)");
    private static final Pattern PRIVATE_PATTERN = Pattern.compile("^/msg\\s+(\\w+)\\s+(.*)$");
    
    private String host;
    private int port;
    private String username;
    private boolean loggedIn;
    private boolean running;
    
    private SocketChannel socketChannel;
    private MessageReceiver messageReceiver;
    private AutoReconnectHandler reconnectHandler;
    private Thread heartbeatThread;
    
    private Object writeLock = new Object();
    
    public ChatClient() {
        this(DEFAULT_HOST, DEFAULT_PORT);
    }
    
    public ChatClient(String host, int port) {
        this.host = host;
        this.port = port;
        this.loggedIn = false;
        this.running = false;
        this.reconnectHandler = new AutoReconnectHandler(this);
    }
    
    public void start() {
        System.out.println("=== Java NIO 聊天室客户端 ===");
        System.out.println("服务器地址: " + host + ":" + port);
        System.out.println("----------------------------");
        
        if (!connect()) {
            System.out.println("无法连接到服务器，请稍后重试");
            return;
        }
        
        Scanner scanner = new Scanner(System.in);
        System.out.print("请输入用户名: ");
        username = scanner.nextLine().trim();
        
        if (username.isEmpty()) {
            System.out.println("用户名不能为空");
            shutdown();
            return;
        }
        
        login(username);
        
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        if (!loggedIn) {
            System.out.println("登录失败，程序退出");
            shutdown();
            return;
        }
        
        running = true;
        startHeartbeat();
        printHelp();
        
        while (running) {
            try {
                if (scanner.hasNextLine()) {
                    String input = scanner.nextLine().trim();
                    if (!input.isEmpty()) {
                        processInput(input);
                    }
                }
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        
        scanner.close();
        shutdown();
    }
    
    private boolean connect() {
        try {
            socketChannel = SocketChannel.open();
            socketChannel.configureBlocking(false);
            socketChannel.connect(new InetSocketAddress(host, port));
            
            while (!socketChannel.finishConnect()) {
                Thread.sleep(100);
            }
            
            messageReceiver = new MessageReceiver(this, socketChannel);
            messageReceiver.start();
            
            return true;
        } catch (IOException | InterruptedException e) {
            System.out.println("连接服务器失败: " + e.getMessage());
            return false;
        }
    }
    
    public boolean tryReconnect() {
        try {
            if (socketChannel != null && socketChannel.isOpen()) {
                socketChannel.close();
            }
            
            boolean connected = connect();
            if (connected && username != null && !username.isEmpty()) {
                login(username);
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return loggedIn;
            }
            return connected;
        } catch (IOException e) {
            return false;
        }
    }
    
    private void login(String username) {
        this.username = username;
        Message message = new Message(MessageType.LOGIN, username, null);
        sendMessage(message);
    }
    
    private void logout() {
        Message message = new Message(MessageType.LOGOUT, username, null);
        sendMessage(message);
        loggedIn = false;
    }
    
    private void sendMessage(Message message) {
        if (socketChannel == null || !socketChannel.isOpen()) {
            System.out.println("连接已断开，无法发送消息");
            return;
        }
        
        synchronized (writeLock) {
            try {
                ByteBuffer buffer = MessageCodec.encode(message);
                
                while (buffer.hasRemaining()) {
                    int written = socketChannel.write(buffer);
                    if (written == 0) {
                        try {
                            Thread.sleep(10);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                }
            } catch (IOException e) {
                System.out.println("发送消息失败: " + e.getMessage());
                handleDisconnect();
            }
        }
    }
    
    private void processInput(String input) {
        if (input.startsWith("/")) {
            processCommand(input);
        } else {
            processChatMessage(input);
        }
    }
    
    private void processCommand(String command) {
        String[] parts = command.split("\\s+", 2);
        String cmd = parts[0].toLowerCase();
        
        switch (cmd) {
            case "/help":
            case "/h":
                printHelp();
                break;
            case "/quit":
            case "/q":
            case "/exit":
                System.out.println("正在退出聊天室...");
                logout();
                running = false;
                break;
            case "/users":
            case "/u":
                Message msg = new Message(MessageType.SYSTEM, "SYSTEM", "查询在线用户");
                sendMessage(msg);
                break;
            case "/msg":
            case "/m":
                processPrivateMessage(command);
                break;
            case "@":
                processMention(command);
                break;
            default:
                System.out.println("未知命令: " + cmd + "，输入 /help 查看帮助");
                break;
        }
    }
    
    private void processChatMessage(String content) {
        if (content == null || content.isEmpty()) {
            return;
        }
        
        Message message;
        
        if (content.contains("@")) {
            Set<String> mentionedUsers = extractMentionedUsers(content);
            if (!mentionedUsers.isEmpty()) {
                message = new Message(MessageType.MENTION, username, content);
                message.setMentionedUsers(mentionedUsers);
            } else {
                message = new Message(MessageType.CHAT_ALL, username, content);
            }
        } else {
            message = new Message(MessageType.CHAT_ALL, username, content);
        }
        
        sendMessage(message);
    }
    
    private void processPrivateMessage(String command) {
        Matcher matcher = PRIVATE_PATTERN.matcher(command);
        if (matcher.matches()) {
            String targetUser = matcher.group(1);
            String content = matcher.group(2);
            
            if (targetUser.equals(username)) {
                System.out.println("不能给自己发送私聊消息");
                return;
            }
            
            Message message = new Message(MessageType.CHAT_PRIVATE, username, content);
            message.setTargetUsername(targetUser);
            sendMessage(message);
        } else {
            System.out.println("私聊格式错误，正确格式: /msg 用户名 消息内容");
        }
    }
    
    private void processMention(String command) {
        String input = command.substring(1).trim();
        if (input.isEmpty()) {
            System.out.println("@格式: @用户名 消息内容 或 直接在消息中包含 @用户名");
            return;
        }
        
        Set<String> mentionedUsers = extractMentionedUsers("@" + input);
        if (mentionedUsers.isEmpty()) {
            System.out.println("请指定要@的用户，格式: @用户名 消息内容");
            return;
        }
        
        Message message = new Message(MessageType.MENTION, username, input);
        message.setMentionedUsers(mentionedUsers);
        sendMessage(message);
    }
    
    private Set<String> extractMentionedUsers(String content) {
        Set<String> users = new HashSet<>();
        if (content == null || content.isEmpty()) {
            return users;
        }
        
        Matcher matcher = MENTION_PATTERN.matcher(content);
        while (matcher.find()) {
            users.add(matcher.group(1));
        }
        
        return users;
    }
    
    private void startHeartbeat() {
        heartbeatThread = new Thread(() -> {
            while (running) {
                try {
                    Thread.sleep(HEARTBEAT_INTERVAL);
                    if (loggedIn && socketChannel != null && socketChannel.isOpen()) {
                        Message heartbeat = new Message(MessageType.HEARTBEAT, username, null);
                        sendMessage(heartbeat);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "HeartbeatSender");
        heartbeatThread.setDaemon(true);
        heartbeatThread.start();
    }
    
    public void handleDisconnect() {
        if (running) {
            loggedIn = false;
            if (messageReceiver != null) {
                messageReceiver.stop();
            }
            
            System.out.println("\n检测到连接断开，正在尝试自动重连...");
            reconnectHandler.startReconnect();
        }
    }
    
    public void shutdown() {
        running = false;
        loggedIn = false;
        
        if (reconnectHandler != null) {
            reconnectHandler.stopReconnect();
        }
        
        if (heartbeatThread != null) {
            heartbeatThread.interrupt();
        }
        
        if (messageReceiver != null) {
            messageReceiver.stop();
        }
        
        try {
            if (socketChannel != null && socketChannel.isOpen()) {
                socketChannel.close();
            }
        } catch (IOException e) {
            System.err.println("关闭连接失败: " + e.getMessage());
        }
        
        System.out.println("客户端已关闭");
    }
    
    private void printHelp() {
        System.out.println("\n=== 命令帮助 ===");
        System.out.println("发送消息: 直接输入消息内容");
        System.out.println("私聊: /msg 用户名 消息内容");
        System.out.println("@用户: 在消息中包含 @用户名 或 @用户名 消息内容");
        System.out.println("查看在线用户: /users 或 /u");
        System.out.println("显示帮助: /help 或 /h");
        System.out.println("退出: /quit 或 /q 或 /exit");
        System.out.println("----------------\n");
    }
    
    public String getUsername() {
        return username;
    }
    
    public void setLoggedIn(boolean loggedIn) {
        this.loggedIn = loggedIn;
    }
    
    public boolean isLoggedIn() {
        return loggedIn;
    }
    
    public boolean isRunning() {
        return running;
    }
}
