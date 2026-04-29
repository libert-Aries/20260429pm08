package com.chatroom.common;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

public class ChatHistoryManager {
    private static final String DEFAULT_LOG_DIR = "logs";
    private static final int MAX_HISTORY_SIZE = 10000;
    private static final int BATCH_WRITE_SIZE = 10;
    
    private String logDirectory;
    private Queue<Message> messageQueue;
    private SimpleDateFormat dateFormat;
    private SimpleDateFormat fileDateFormat;
    private boolean running;
    private Thread writeThread;
    
    public ChatHistoryManager() {
        this(DEFAULT_LOG_DIR);
    }
    
    public ChatHistoryManager(String logDirectory) {
        this.logDirectory = logDirectory;
        this.messageQueue = new ConcurrentLinkedQueue<>();
        this.dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        this.fileDateFormat = new SimpleDateFormat("yyyyMMdd");
        this.running = false;
        
        initDirectory();
        startWriteThread();
    }
    
    private void initDirectory() {
        Path dirPath = Paths.get(logDirectory);
        try {
            if (!Files.exists(dirPath)) {
                Files.createDirectories(dirPath);
                System.out.println("创建日志目录: " + logDirectory);
            }
        } catch (IOException e) {
            System.err.println("创建日志目录失败: " + e.getMessage());
        }
    }
    
    private void startWriteThread() {
        this.running = true;
        this.writeThread = new Thread(() -> {
            while (running) {
                try {
                    processMessageQueue();
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "ChatHistoryWriter");
        this.writeThread.setDaemon(true);
        this.writeThread.start();
    }
    
    private void processMessageQueue() {
        if (messageQueue.isEmpty()) {
            return;
        }
        
        List<Message> batchMessages = new ArrayList<>();
        Message msg;
        while ((msg = messageQueue.poll()) != null && batchMessages.size() < BATCH_WRITE_SIZE) {
            batchMessages.add(msg);
        }
        
        if (!batchMessages.isEmpty()) {
            writeToFile(batchMessages);
        }
    }
    
    private void writeToFile(List<Message> messages) {
        if (messages.isEmpty()) {
            return;
        }
        
        String fileName = "chat_" + fileDateFormat.format(new Date()) + ".log";
        Path filePath = Paths.get(logDirectory, fileName);
        
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(Files.newOutputStream(filePath.toFile().toPath(), 
                        java.nio.file.StandardOpenOption.CREATE, 
                        java.nio.file.StandardOpenOption.APPEND), 
                        "UTF-8"))) {
            
            for (Message msg : messages) {
                String logLine = formatMessage(msg);
                writer.write(logLine);
                writer.newLine();
            }
            writer.flush();
        } catch (IOException e) {
            System.err.println("写入聊天记录失败: " + e.getMessage());
            for (Message msg : messages) {
                messageQueue.offer(msg);
            }
        }
    }
    
    private String formatMessage(Message msg) {
        String timestamp = dateFormat.format(new Date(msg.getTimestamp()));
        String typeStr = msg.getType().name();
        String from = msg.getFromUsername() != null ? msg.getFromUsername() : "SYSTEM";
        String content = msg.getContent() != null ? msg.getContent() : "";
        
        StringBuilder sb = new StringBuilder();
        sb.append("[").append(timestamp).append("] ");
        sb.append("[").append(typeStr).append("] ");
        sb.append(from);
        
        if (msg.getMentionedUsers() != null && !msg.getMentionedUsers().isEmpty()) {
            sb.append(" @").append(String.join(", @", msg.getMentionedUsers()));
        }
        
        sb.append(": ").append(content);
        
        return sb.toString();
    }
    
    public void saveMessage(Message message) {
        if (message == null) {
            return;
        }
        
        switch (message.getType()) {
            case LOGIN:
            case LOGOUT:
            case SYSTEM:
            case CHAT_ALL:
            case CHAT_PRIVATE:
            case MENTION:
                messageQueue.offer(message);
                break;
            default:
                break;
        }
    }
    
    public List<String> getTodayHistory() {
        String fileName = "chat_" + fileDateFormat.format(new Date()) + ".log";
        return readHistoryFile(fileName);
    }
    
    public List<String> getHistoryByDate(String dateStr) {
        String fileName = "chat_" + dateStr + ".log";
        return readHistoryFile(fileName);
    }
    
    private List<String> readHistoryFile(String fileName) {
        List<String> history = new ArrayList<>();
        Path filePath = Paths.get(logDirectory, fileName);
        
        if (!Files.exists(filePath)) {
            return history;
        }
        
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(Files.newInputStream(filePath), "UTF-8"))) {
            
            String line;
            while ((line = reader.readLine()) != null && history.size() < MAX_HISTORY_SIZE) {
                history.add(line);
            }
        } catch (IOException e) {
            System.err.println("读取聊天记录失败: " + e.getMessage());
        }
        
        return history;
    }
    
    public List<String> listHistoryFiles() {
        List<String> files = new ArrayList<>();
        File dir = new File(logDirectory);
        
        if (dir.exists() && dir.isDirectory()) {
            File[] logFiles = dir.listFiles((d, name) -> 
                name.startsWith("chat_") && name.endsWith(".log"));
            if (logFiles != null) {
                Arrays.sort(logFiles, (a, b) -> b.getName().compareTo(a.getName()));
                for (File file : logFiles) {
                    files.add(file.getName());
                }
            }
        }
        
        return files;
    }
    
    public void shutdown() {
        this.running = false;
        if (writeThread != null) {
            writeThread.interrupt();
            try {
                writeThread.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        
        while (!messageQueue.isEmpty()) {
            processMessageQueue();
        }
    }
}
