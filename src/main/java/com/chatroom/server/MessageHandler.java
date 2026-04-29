package com.chatroom.server;

import com.chatroom.common.Message;
import com.chatroom.common.MessageType;
import com.chatroom.common.SensitiveWordFilter;

import java.nio.channels.SocketChannel;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MessageHandler {
    private static final Pattern MENTION_PATTERN = Pattern.compile("@(\\w+)");
    
    private ChatServer server;
    private SensitiveWordFilter sensitiveWordFilter;
    
    public MessageHandler(ChatServer server, SensitiveWordFilter sensitiveWordFilter) {
        this.server = server;
        this.sensitiveWordFilter = sensitiveWordFilter;
    }
    
    public void handleMessage(SocketChannel channel, Message message) {
        if (message == null) {
            return;
        }
        
        switch (message.getType()) {
            case LOGIN:
                handleLogin(channel, message);
                break;
            case LOGOUT:
                handleLogout(channel, message);
                break;
            case CHAT_ALL:
                handleChatAll(channel, message);
                break;
            case CHAT_PRIVATE:
                handleChatPrivate(channel, message);
                break;
            case MENTION:
                handleMention(channel, message);
                break;
            case HEARTBEAT:
                handleHeartbeat(channel, message);
                break;
            default:
                break;
        }
    }
    
    private void handleLogin(SocketChannel channel, Message message) {
        String username = message.getFromUsername();
        
        if (username == null || username.trim().isEmpty()) {
            Message response = new Message(MessageType.LOGIN_FAILED, "SYSTEM", "用户名不能为空");
            server.sendToChannel(channel, response);
            return;
        }
        
        username = username.trim();
        
        if (server.isUserOnline(username)) {
            Message response = new Message(MessageType.LOGIN_FAILED, "SYSTEM", "用户 \"" + username + "\" 已在线");
            server.sendToChannel(channel, response);
            return;
        }
        
        UserSession session = server.getSessionByChannel(channel);
        if (session == null) {
            session = new UserSession(channel);
            server.addSession(channel, session);
        }
        
        session.setUsername(username);
        session.setAuthenticated(true);
        session.updateActiveTime();
        
        System.out.println("用户登录: " + username);
        
        Message successMsg = new Message(MessageType.LOGIN_SUCCESS, "SYSTEM", "登录成功，欢迎 " + username);
        server.sendToChannel(channel, successMsg);
        
        Message broadcastMsg = new Message(MessageType.SYSTEM, "SYSTEM", 
                "用户 [" + username + "] 已进入聊天室");
        server.broadcastToAll(broadcastMsg, channel);
        
        String onlineUsers = "当前在线用户: " + String.join(", ", server.getOnlineUserNames());
        Message onlineMsg = new Message(MessageType.SYSTEM, "SYSTEM", onlineUsers);
        server.sendToChannel(channel, onlineMsg);
        
        saveHistory(message);
    }
    
    private void handleLogout(SocketChannel channel, Message message) {
        UserSession session = server.getSessionByChannel(channel);
        if (session != null && session.isAuthenticated()) {
            String username = session.getUsername();
            System.out.println("用户登出: " + username);
            
            Message broadcastMsg = new Message(MessageType.SYSTEM, "SYSTEM",
                    "用户 [" + username + "] 已离开聊天室");
            server.broadcastToAll(broadcastMsg, null);
            
            server.removeSession(channel);
            saveHistory(message);
        }
    }
    
    private void handleChatAll(SocketChannel channel, Message message) {
        UserSession session = server.getSessionByChannel(channel);
        if (session == null || !session.isAuthenticated()) {
            return;
        }
        
        session.updateActiveTime();
        
        String content = message.getContent();
        if (content == null) {
            content = "";
        }
        
        content = sensitiveWordFilter.filter(content);
        
        Set<String> mentionedUsers = extractMentionedUsers(content);
        if (!mentionedUsers.isEmpty()) {
            message.setMentionedUsers(mentionedUsers);
        }
        
        message.setContent(content);
        message.setFromUsername(session.getUsername());
        
        server.broadcastToAll(message, null);
        saveHistory(message);
    }
    
    private void handleChatPrivate(SocketChannel channel, Message message) {
        UserSession session = server.getSessionByChannel(channel);
        if (session == null || !session.isAuthenticated()) {
            return;
        }
        
        session.updateActiveTime();
        
        String targetUsername = message.getTargetUsername();
        if (targetUsername == null || targetUsername.isEmpty()) {
            Message errorMsg = new Message(MessageType.ERROR, "SYSTEM", "私聊目标用户为空");
            server.sendToChannel(channel, errorMsg);
            return;
        }
        
        String content = message.getContent();
        if (content == null) {
            content = "";
        }
        
        content = sensitiveWordFilter.filter(content);
        message.setContent(content);
        message.setFromUsername(session.getUsername());
        
        UserSession targetSession = server.getSessionByUsername(targetUsername);
        if (targetSession == null || !targetSession.isAuthenticated()) {
            Message errorMsg = new Message(MessageType.ERROR, "SYSTEM", 
                    "用户 [" + targetUsername + "] 不在线");
            server.sendToChannel(channel, errorMsg);
            return;
        }
        
        server.sendToChannel(targetSession.getSocketChannel(), message);
        server.sendToChannel(channel, message);
        
        saveHistory(message);
    }
    
    private void handleMention(SocketChannel channel, Message message) {
        UserSession session = server.getSessionByChannel(channel);
        if (session == null || !session.isAuthenticated()) {
            return;
        }
        
        session.updateActiveTime();
        
        String content = message.getContent();
        if (content == null) {
            content = "";
        }
        
        content = sensitiveWordFilter.filter(content);
        
        Set<String> mentionedUsers = message.getMentionedUsers();
        if (mentionedUsers == null || mentionedUsers.isEmpty()) {
            mentionedUsers = extractMentionedUsers(content);
        }
        
        if (mentionedUsers.isEmpty()) {
            Message errorMsg = new Message(MessageType.ERROR, "SYSTEM", "没有指定要@的用户");
            server.sendToChannel(channel, errorMsg);
            return;
        }
        
        message.setContent(content);
        message.setFromUsername(session.getUsername());
        message.setMentionedUsers(mentionedUsers);
        message.setType(MessageType.MENTION);
        
        server.broadcastToAll(message, null);
        saveHistory(message);
    }
    
    private void handleHeartbeat(SocketChannel channel, Message message) {
        UserSession session = server.getSessionByChannel(channel);
        if (session != null) {
            session.updateActiveTime();
        }
    }
    
    private Set<String> extractMentionedUsers(String content) {
        Set<String> users = new HashSet<>();
        if (content == null || content.isEmpty()) {
            return users;
        }
        
        Matcher matcher = MENTION_PATTERN.matcher(content);
        while (matcher.find()) {
            String username = matcher.group(1);
            if (server.isUserOnline(username)) {
                users.add(username);
            }
        }
        
        return users;
    }
    
    private void saveHistory(Message message) {
        if (server.getChatHistoryManager() != null) {
            server.getChatHistoryManager().saveMessage(message);
        }
    }
}
