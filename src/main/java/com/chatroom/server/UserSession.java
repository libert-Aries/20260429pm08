package com.chatroom.server;

import com.chatroom.common.User;

import java.nio.channels.SocketChannel;

public class UserSession {
    private String username;
    private User user;
    private SocketChannel socketChannel;
    private long lastActiveTime;
    private boolean isAuthenticated;
    
    public UserSession() {
        this.lastActiveTime = System.currentTimeMillis();
        this.isAuthenticated = false;
    }
    
    public UserSession(SocketChannel socketChannel) {
        this.socketChannel = socketChannel;
        this.lastActiveTime = System.currentTimeMillis();
        this.isAuthenticated = false;
    }
    
    public String getUsername() {
        return username;
    }
    
    public void setUsername(String username) {
        this.username = username;
        if (this.user == null) {
            this.user = new User(username);
        } else {
            this.user.setUsername(username);
        }
    }
    
    public User getUser() {
        return user;
    }
    
    public void setUser(User user) {
        this.user = user;
        if (user != null) {
            this.username = user.getUsername();
        }
    }
    
    public SocketChannel getSocketChannel() {
        return socketChannel;
    }
    
    public void setSocketChannel(SocketChannel socketChannel) {
        this.socketChannel = socketChannel;
    }
    
    public long getLastActiveTime() {
        return lastActiveTime;
    }
    
    public void setLastActiveTime(long lastActiveTime) {
        this.lastActiveTime = lastActiveTime;
        if (this.user != null) {
            this.user.setLastHeartbeatTime(lastActiveTime);
        }
    }
    
    public void updateActiveTime() {
        this.lastActiveTime = System.currentTimeMillis();
        if (this.user != null) {
            this.user.setLastHeartbeatTime(System.currentTimeMillis());
        }
    }
    
    public boolean isAuthenticated() {
        return isAuthenticated;
    }
    
    public void setAuthenticated(boolean authenticated) {
        isAuthenticated = authenticated;
        if (this.user != null) {
            this.user.setOnline(authenticated);
        }
    }
    
    public boolean isTimeout(long timeoutMillis) {
        return (System.currentTimeMillis() - this.lastActiveTime) > timeoutMillis;
    }
    
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        UserSession that = (UserSession) o;
        return username != null ? username.equals(that.username) : that.username == null;
    }
    
    @Override
    public int hashCode() {
        return username != null ? username.hashCode() : 0;
    }
    
    @Override
    public String toString() {
        return "UserSession{" +
                "username='" + username + '\'' +
                ", isAuthenticated=" + isAuthenticated +
                ", lastActiveTime=" + lastActiveTime +
                '}';
    }
}
