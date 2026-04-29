package com.chatroom.client;

import com.chatroom.common.Message;
import com.chatroom.common.MessageType;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Set;

public class MessageReceiver implements Runnable {
    private static final int BUFFER_SIZE = 4096;
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("HH:mm:ss");
    
    private ChatClient client;
    private SocketChannel socketChannel;
    private boolean running;
    private Thread receiverThread;
    
    public MessageReceiver(ChatClient client, SocketChannel socketChannel) {
        this.client = client;
        this.socketChannel = socketChannel;
        this.running = false;
    }
    
    public void start() {
        this.running = true;
        this.receiverThread = new Thread(this, "MessageReceiver");
        this.receiverThread.start();
    }
    
    public void stop() {
        this.running = false;
        if (this.receiverThread != null && this.receiverThread != Thread.currentThread()) {
            this.receiverThread.interrupt();
        }
    }
    
    @Override
    public void run() {
        ByteBuffer buffer = ByteBuffer.allocate(BUFFER_SIZE);
        
        while (running && socketChannel != null && socketChannel.isOpen()) {
            try {
                buffer.clear();
                int bytesRead = socketChannel.read(buffer);
                
                if (bytesRead == -1) {
                    System.out.println("\n服务器连接已断开");
                    client.handleDisconnect();
                    break;
                }
                
                if (bytesRead > 0) {
                    buffer.flip();
                    byte[] data = new byte[buffer.remaining()];
                    buffer.get(data);
                    
                    Message message = deserializeMessage(data);
                    if (message != null) {
                        processMessage(message);
                    }
                }
                
                Thread.sleep(50);
            } catch (IOException e) {
                if (running) {
                    System.out.println("\n读取消息出错: " + e.getMessage());
                    client.handleDisconnect();
                }
                break;
            } catch (ClassNotFoundException e) {
                System.err.println("消息反序列化失败: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }
    
    private Message deserializeMessage(byte[] data) throws IOException, ClassNotFoundException {
        ByteArrayInputStream bais = new ByteArrayInputStream(data);
        ObjectInputStream ois = new ObjectInputStream(bais);
        return (Message) ois.readObject();
    }
    
    private void processMessage(Message message) {
        if (message == null) {
            return;
        }
        
        switch (message.getType()) {
            case LOGIN_SUCCESS:
                handleLoginSuccess(message);
                break;
            case LOGIN_FAILED:
                handleLoginFailed(message);
                break;
            case LOGOUT:
                handleLogout(message);
                break;
            case SYSTEM:
                handleSystemMessage(message);
                break;
            case CHAT_ALL:
                handleChatAll(message);
                break;
            case CHAT_PRIVATE:
                handleChatPrivate(message);
                break;
            case MENTION:
                handleMention(message);
                break;
            case HEARTBEAT:
                break;
            case ERROR:
                handleError(message);
                break;
            default:
                break;
        }
    }
    
    private void handleLoginSuccess(Message message) {
        System.out.println("\n" + formatSystemMessage(message.getContent()));
        client.setLoggedIn(true);
    }
    
    private void handleLoginFailed(Message message) {
        System.out.println("\n[登录失败] " + message.getContent());
        client.setLoggedIn(false);
    }
    
    private void handleLogout(Message message) {
        System.out.println("\n" + formatSystemMessage(message.getContent()));
    }
    
    private void handleSystemMessage(Message message) {
        System.out.println("\n" + formatSystemMessage(message.getContent()));
    }
    
    private void handleChatAll(Message message) {
        String displayMsg = formatChatMessage(message);
        System.out.println("\n" + displayMsg);
    }
    
    private void handleChatPrivate(Message message) {
        String from = message.getFromUsername();
        String target = message.getTargetUsername();
        String content = message.getContent();
        
        if (client.getUsername().equals(from)) {
            System.out.println("\n" + formatTime() + " [私聊] 我 -> " + target + ": " + content);
        } else {
            System.out.println("\n" + formatTime() + " [私聊] " + from + " -> 我: " + content);
        }
    }
    
    private void handleMention(Message message) {
        String from = message.getFromUsername();
        String content = message.getContent();
        Set<String> mentioned = message.getMentionedUsers();
        
        StringBuilder sb = new StringBuilder();
        sb.append(formatTime()).append(" ");
        
        if (mentioned != null && mentioned.contains(client.getUsername())) {
            sb.append("[@我] ");
        } else {
            sb.append("[群聊] ");
        }
        
        sb.append(from).append(": ").append(content);
        System.out.println("\n" + sb.toString());
    }
    
    private void handleError(Message message) {
        System.out.println("\n[错误] " + message.getContent());
    }
    
    private String formatTime() {
        return "[" + DATE_FORMAT.format(new Date()) + "]";
    }
    
    private String formatSystemMessage(String content) {
        return formatTime() + " [系统] " + content;
    }
    
    private String formatChatMessage(Message message) {
        String from = message.getFromUsername();
        String content = message.getContent();
        String time = formatTime();
        
        if (client.getUsername().equals(from)) {
            return time + " [群聊] 我: " + content;
        } else {
            return time + " [群聊] " + from + ": " + content;
        }
    }
    
    public boolean isRunning() {
        return running;
    }
}
