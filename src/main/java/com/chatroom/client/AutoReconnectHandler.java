package com.chatroom.client;

public class AutoReconnectHandler {
    private static final int MAX_RETRY_COUNT = 10;
    private static final long INITIAL_RETRY_INTERVAL = 2000;
    private static final long MAX_RETRY_INTERVAL = 30000;
    
    private ChatClient client;
    private int retryCount;
    private long currentRetryInterval;
    private boolean reconnecting;
    private Thread reconnectThread;
    
    public AutoReconnectHandler(ChatClient client) {
        this.client = client;
        this.retryCount = 0;
        this.currentRetryInterval = INITIAL_RETRY_INTERVAL;
        this.reconnecting = false;
    }
    
    public void startReconnect() {
        if (reconnecting) {
            return;
        }
        
        this.reconnecting = true;
        this.retryCount = 0;
        this.currentRetryInterval = INITIAL_RETRY_INTERVAL;
        
        this.reconnectThread = new Thread(() -> {
            while (reconnecting && retryCount < MAX_RETRY_COUNT) {
                try {
                    retryCount++;
                    System.out.println("\n[自动重连] 第 " + retryCount + " 次尝试连接服务器...");
                    
                    boolean connected = client.tryReconnect();
                    if (connected) {
                        System.out.println("[自动重连] 重新连接成功！");
                        stopReconnect();
                        return;
                    }
                    
                    System.out.println("[自动重连] 连接失败，等待 " + (currentRetryInterval / 1000) + " 秒后重试...");
                    
                    Thread.sleep(currentRetryInterval);
                    currentRetryInterval = Math.min(currentRetryInterval * 2, MAX_RETRY_INTERVAL);
                    
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            
            if (retryCount >= MAX_RETRY_COUNT) {
                System.out.println("\n[自动重连] 已达到最大重试次数 (" + MAX_RETRY_COUNT + " 次)，停止重连");
                System.out.println("请检查网络连接后重新启动客户端");
                stopReconnect();
                client.shutdown();
            }
        }, "AutoReconnect");
        
        this.reconnectThread.setDaemon(true);
        this.reconnectThread.start();
    }
    
    public void stopReconnect() {
        this.reconnecting = false;
        if (this.reconnectThread != null && this.reconnectThread != Thread.currentThread()) {
            this.reconnectThread.interrupt();
        }
        reset();
    }
    
    public void reset() {
        this.retryCount = 0;
        this.currentRetryInterval = INITIAL_RETRY_INTERVAL;
    }
    
    public boolean isReconnecting() {
        return reconnecting;
    }
    
    public int getRetryCount() {
        return retryCount;
    }
    
    public long getCurrentRetryInterval() {
        return currentRetryInterval;
    }
}
