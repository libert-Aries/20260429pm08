package com.chatroom.common;

import java.io.Serializable;
import java.util.HashSet;
import java.util.Set;

public class Message implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private MessageType type;
    private String fromUsername;
    private String content;
    private Set<String> mentionedUsers;
    private String targetUsername;
    private long timestamp;
    
    public Message() {
        this.timestamp = System.currentTimeMillis();
        this.mentionedUsers = new HashSet<>();
    }
    
    public Message(MessageType type, String fromUsername, String content) {
        this();
        this.type = type;
        this.fromUsername = fromUsername;
        this.content = content;
    }
    
    public MessageType getType() {
        return type;
    }
    
    public void setType(MessageType type) {
        this.type = type;
    }
    
    public String getFromUsername() {
        return fromUsername;
    }
    
    public void setFromUsername(String fromUsername) {
        this.fromUsername = fromUsername;
    }
    
    public String getContent() {
        return content;
    }
    
    public void setContent(String content) {
        this.content = content;
    }
    
    public Set<String> getMentionedUsers() {
        return mentionedUsers;
    }
    
    public void setMentionedUsers(Set<String> mentionedUsers) {
        this.mentionedUsers = mentionedUsers;
    }
    
    public void addMentionedUser(String username) {
        if (this.mentionedUsers == null) {
            this.mentionedUsers = new HashSet<>();
        }
        this.mentionedUsers.add(username);
    }
    
    public String getTargetUsername() {
        return targetUsername;
    }
    
    public void setTargetUsername(String targetUsername) {
        this.targetUsername = targetUsername;
    }
    
    public long getTimestamp() {
        return timestamp;
    }
    
    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
    
    @Override
    public String toString() {
        return "Message{" +
                "type=" + type +
                ", fromUsername='" + fromUsername + '\'' +
                ", content='" + content + '\'' +
                ", mentionedUsers=" + mentionedUsers +
                ", targetUsername='" + targetUsername + '\'' +
                ", timestamp=" + timestamp +
                '}';
    }
}
