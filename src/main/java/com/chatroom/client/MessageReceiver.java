package com.chatroom.client;

import com.chatroom.common.Message;
import com.chatroom.common.MessageCodec;
import com.chatroom.common.MessageType;
import com.chatroom.common.ProtocolConstant;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Set;

public class MessageReceiver implements Runnable {
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("HH:mm:ss");
    
    private ChatClient client;
    private SocketChannel socketChannel;
    private boolean running;
    private Thread receiverThread;
    private ByteBuffer readBuffer;
    
    public MessageReceiver(ChatClient client, SocketChannel socketChannel) {
        this.client = client;
        this.socketChannel = socketChannel;
        this.running = false;
        this.readBuffer = ByteBuffer.allocate(ProtocolConstant.INITIAL_BUFFER_SIZE);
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
        while (running && socketChannel != null && socketChannel.isOpen()) {
            try {
                int bytesRead = socketChannel.read(readBuffer);
                
                if (bytesRead == -1) {
                    System.out.println("\n服务器连接已断开");
                    client.handleDisconnect();
                    break;
                }
                
                if (bytesRead > 0) {
                    readBuffer.flip();
                    
                    try {
                        List<Message> messages = MessageCodec.decode(readBuffer);
                        for (Message message : messages) {
                            processMessage(message);
                        }
                    } catch (ClassNotFoundException e) {
                        System.err.println("消息反序列化失败: " + e.getMessage());
                    }
                    
                    if (readBuffer.hasRemaining()) {
                        ByteBuffer compacted = ByteBuffer.allocate(readBuffer.capacity());
                        readBuffer.compact();
                        readBuffer.flip();
                        compacted.put(readBuffer);
                        readBuffer = compacted;
                    } else {
                        readBuffer.clear();
                    }
                }
                
                if (readBuffer.position() == readBuffer.capacity()) {
                    if (readBuffer.capacity() >= ProtocolConstant.MAX_BUFFER_SIZE) {
                        System.err.println("缓冲区已达最大限制，可能存在攻击，断开连接");
                        client.handleDisconnect();
                        break;
                    }
                    
                    int newCapacity = Math.min(readBuffer.capacity() * 2, ProtocolConstant.MAX_BUFFER_SIZE);
                    ByteBuffer newBuffer = ByteBuffer.allocate(newCapacity);
                    readBuffer.flip();
                    newBuffer.put(readBuffer);
                    readBuffer = newBuffer;
                }
                
                Thread.sleep(50);
            } catch (IOException e) {
                if (running) {
                    System.out.println("\n读取消息出错: " + e.getMessage());
                    client.handleDisconnect();
                }
                break;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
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
    
    public void resetBuffer() {
        this.readBuffer = ByteBuffer.allocate(ProtocolConstant.INITIAL_BUFFER_SIZE);
    }
}
