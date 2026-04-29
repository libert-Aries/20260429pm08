package com.chatroom.server;

import com.chatroom.common.ChatHistoryManager;
import com.chatroom.common.Message;
import com.chatroom.common.MessageCodec;
import com.chatroom.common.MessageType;
import com.chatroom.common.ProtocolConstant;
import com.chatroom.common.SensitiveWordFilter;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ChatServer {
    private static final int DEFAULT_PORT = 9999;
    private static final long HEARTBEAT_TIMEOUT = 30000;
    private static final long HEARTBEAT_CHECK_INTERVAL = 5000;
    
    private int port;
    private boolean running;
    private Selector selector;
    private ServerSocketChannel serverSocketChannel;
    
    private Map<SocketChannel, UserSession> sessions;
    private Map<SocketChannel, ByteBuffer> readBuffers;
    private Map<SocketChannel, List<ByteBuffer>> writeBuffers;
    private Map<String, UserSession> usernameToSession;
    
    private MessageHandler messageHandler;
    private SensitiveWordFilter sensitiveWordFilter;
    private ChatHistoryManager chatHistoryManager;
    
    private Thread heartbeatChecker;
    
    public ChatServer() {
        this(DEFAULT_PORT);
    }
    
    public ChatServer(int port) {
        this.port = port;
        this.sessions = new ConcurrentHashMap<>();
        this.readBuffers = new ConcurrentHashMap<>();
        this.writeBuffers = new ConcurrentHashMap<>();
        this.usernameToSession = new ConcurrentHashMap<>();
        this.running = false;
    }
    
    public void start() {
        try {
            init();
            System.out.println("聊天室服务端已启动，端口: " + port);
            System.out.println("等待客户端连接...");
            
            while (running) {
                int readyChannels = selector.select(1000);
                if (readyChannels == 0) {
                    continue;
                }
                
                Set<SelectionKey> selectedKeys = selector.selectedKeys();
                Iterator<SelectionKey> keyIterator = selectedKeys.iterator();
                
                while (keyIterator.hasNext()) {
                    SelectionKey key = keyIterator.next();
                    keyIterator.remove();
                    
                    try {
                        if (key.isAcceptable()) {
                            handleAccept(key);
                        } else if (key.isReadable()) {
                            handleRead(key);
                        } else if (key.isWritable()) {
                            handleWrite(key);
                        }
                    } catch (IOException e) {
                        handleClientDisconnect((SocketChannel) key.channel());
                        key.cancel();
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("服务端运行出错: " + e.getMessage());
            e.printStackTrace();
        } finally {
            shutdown();
        }
    }
    
    private void init() throws IOException {
        selector = Selector.open();
        serverSocketChannel = ServerSocketChannel.open();
        serverSocketChannel.configureBlocking(false);
        serverSocketChannel.socket().bind(new InetSocketAddress(port));
        serverSocketChannel.register(selector, SelectionKey.OP_ACCEPT);
        
        sensitiveWordFilter = new SensitiveWordFilter("config/sensitive-words.txt");
        chatHistoryManager = new ChatHistoryManager();
        messageHandler = new MessageHandler(this, sensitiveWordFilter);
        
        running = true;
        startHeartbeatChecker();
    }
    
    private void startHeartbeatChecker() {
        heartbeatChecker = new Thread(() -> {
            while (running) {
                try {
                    Thread.sleep(HEARTBEAT_CHECK_INTERVAL);
                    checkHeartbeat();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "HeartbeatChecker");
        heartbeatChecker.setDaemon(true);
        heartbeatChecker.start();
    }
    
    private void checkHeartbeat() {
        List<SocketChannel> timeoutChannels = new ArrayList<>();
        
        for (Map.Entry<SocketChannel, UserSession> entry : sessions.entrySet()) {
            UserSession session = entry.getValue();
            if (session.isAuthenticated() && session.isTimeout(HEARTBEAT_TIMEOUT)) {
                timeoutChannels.add(entry.getKey());
            }
        }
        
        for (SocketChannel channel : timeoutChannels) {
            System.out.println("检测到用户超时，断开连接");
            handleClientDisconnect(channel);
        }
    }
    
    private void handleAccept(SelectionKey key) throws IOException {
        ServerSocketChannel serverChannel = (ServerSocketChannel) key.channel();
        SocketChannel clientChannel = serverChannel.accept();
        clientChannel.configureBlocking(false);
        clientChannel.register(selector, SelectionKey.OP_READ);
        
        UserSession session = new UserSession(clientChannel);
        sessions.put(clientChannel, session);
        
        ByteBuffer readBuffer = ByteBuffer.allocate(ProtocolConstant.INITIAL_BUFFER_SIZE);
        readBuffers.put(clientChannel, readBuffer);
        
        writeBuffers.put(clientChannel, new ArrayList<>());
        
        System.out.println("新客户端连接: " + clientChannel.getRemoteAddress());
    }
    
    private void handleRead(SelectionKey key) throws IOException {
        SocketChannel channel = (SocketChannel) key.channel();
        ByteBuffer buffer = readBuffers.get(channel);
        
        if (buffer == null) {
            buffer = ByteBuffer.allocate(ProtocolConstant.INITIAL_BUFFER_SIZE);
            readBuffers.put(channel, buffer);
        }
        
        int bytesRead = channel.read(buffer);
        if (bytesRead == -1) {
            handleClientDisconnect(channel);
            key.cancel();
            return;
        }
        
        if (bytesRead > 0) {
            buffer.flip();
            
            try {
                List<Message> messages = MessageCodec.decode(buffer);
                for (Message message : messages) {
                    messageHandler.handleMessage(channel, message);
                }
            } catch (ClassNotFoundException e) {
                System.err.println("消息反序列化失败: " + e.getMessage());
            }
            
            if (buffer.hasRemaining()) {
                ByteBuffer compacted = ByteBuffer.allocate(buffer.capacity());
                buffer.compact();
                buffer.flip();
                compacted.put(buffer);
                readBuffers.put(channel, compacted);
            } else {
                buffer.clear();
            }
        }
        
        if (buffer.position() == buffer.capacity()) {
            if (buffer.capacity() >= ProtocolConstant.MAX_BUFFER_SIZE) {
                System.err.println("缓冲区已达最大限制，可能存在攻击，断开连接");
                handleClientDisconnect(channel);
                key.cancel();
                return;
            }
            
            int newCapacity = Math.min(buffer.capacity() * 2, ProtocolConstant.MAX_BUFFER_SIZE);
            ByteBuffer newBuffer = ByteBuffer.allocate(newCapacity);
            buffer.flip();
            newBuffer.put(buffer);
            readBuffers.put(channel, newBuffer);
        }
    }
    
    private void handleWrite(SelectionKey key) throws IOException {
        SocketChannel channel = (SocketChannel) key.channel();
        List<ByteBuffer> buffers = writeBuffers.get(channel);
        
        if (buffers == null || buffers.isEmpty()) {
            key.interestOps(SelectionKey.OP_READ);
            return;
        }
        
        Iterator<ByteBuffer> iter = buffers.iterator();
        while (iter.hasNext()) {
            ByteBuffer buffer = iter.next();
            while (buffer.hasRemaining()) {
                int written = channel.write(buffer);
                if (written == 0) {
                    return;
                }
            }
            iter.remove();
        }
        
        if (buffers.isEmpty()) {
            key.interestOps(SelectionKey.OP_READ);
        }
    }
    
    private void handleClientDisconnect(SocketChannel channel) {
        UserSession session = sessions.get(channel);
        if (session != null && session.isAuthenticated()) {
            String username = session.getUsername();
            System.out.println("用户断开连接: " + username);
            
            Message broadcastMsg = new Message(MessageType.SYSTEM, "SYSTEM",
                    "用户 [" + username + "] 已断线");
            broadcastToAll(broadcastMsg, null);
            
            usernameToSession.remove(username);
        }
        
        sessions.remove(channel);
        readBuffers.remove(channel);
        writeBuffers.remove(channel);
        
        try {
            channel.close();
        } catch (IOException e) {
            System.err.println("关闭通道失败: " + e.getMessage());
        }
    }
    
    public void sendToChannel(SocketChannel channel, Message message) {
        if (channel == null || message == null) {
            return;
        }
        
        try {
            ByteBuffer buffer = MessageCodec.encode(message);
            
            List<ByteBuffer> buffers = writeBuffers.get(channel);
            if (buffers == null) {
                buffers = new ArrayList<>();
                writeBuffers.put(channel, buffers);
            }
            
            buffers.add(buffer);
            
            SelectionKey key = channel.keyFor(selector);
            if (key != null && key.isValid()) {
                key.interestOps(SelectionKey.OP_READ | SelectionKey.OP_WRITE);
                selector.wakeup();
            }
        } catch (IOException e) {
            System.err.println("发送消息失败: " + e.getMessage());
            handleClientDisconnect(channel);
        }
    }
    
    public void broadcastToAll(Message message, SocketChannel excludeChannel) {
        if (message == null) {
            return;
        }
        
        for (Map.Entry<SocketChannel, UserSession> entry : sessions.entrySet()) {
            SocketChannel channel = entry.getKey();
            UserSession session = entry.getValue();
            
            if (session.isAuthenticated() && channel != excludeChannel) {
                sendToChannel(channel, message);
            }
        }
    }
    
    public void shutdown() {
        running = false;
        
        if (heartbeatChecker != null) {
            heartbeatChecker.interrupt();
        }
        
        for (SocketChannel channel : sessions.keySet()) {
            try {
                channel.close();
            } catch (IOException e) {
                System.err.println("关闭客户端通道失败: " + e.getMessage());
            }
        }
        
        sessions.clear();
        readBuffers.clear();
        writeBuffers.clear();
        usernameToSession.clear();
        
        if (chatHistoryManager != null) {
            chatHistoryManager.shutdown();
        }
        
        try {
            if (selector != null) {
                selector.close();
            }
            if (serverSocketChannel != null) {
                serverSocketChannel.close();
            }
        } catch (IOException e) {
            System.err.println("关闭服务端资源失败: " + e.getMessage());
        }
        
        System.out.println("服务端已关闭");
    }
    
    public UserSession getSessionByChannel(SocketChannel channel) {
        return sessions.get(channel);
    }
    
    public UserSession getSessionByUsername(String username) {
        return usernameToSession.get(username);
    }
    
    public void addSession(SocketChannel channel, UserSession session) {
        sessions.put(channel, session);
        if (session.getUsername() != null && session.isAuthenticated()) {
            usernameToSession.put(session.getUsername(), session);
        }
    }
    
    public void removeSession(SocketChannel channel) {
        UserSession session = sessions.remove(channel);
        if (session != null && session.getUsername() != null) {
            usernameToSession.remove(session.getUsername());
        }
    }
    
    public boolean isUserOnline(String username) {
        UserSession session = usernameToSession.get(username);
        return session != null && session.isAuthenticated();
    }
    
    public List<String> getOnlineUserNames() {
        List<String> names = new ArrayList<>();
        for (UserSession session : sessions.values()) {
            if (session.isAuthenticated() && session.getUsername() != null) {
                names.add(session.getUsername());
            }
        }
        return names;
    }
    
    public ChatHistoryManager getChatHistoryManager() {
        return chatHistoryManager;
    }
    
    public SensitiveWordFilter getSensitiveWordFilter() {
        return sensitiveWordFilter;
    }
    
    public int getOnlineUserCount() {
        int count = 0;
        for (UserSession session : sessions.values()) {
            if (session.isAuthenticated()) {
                count++;
            }
        }
        return count;
    }
}
