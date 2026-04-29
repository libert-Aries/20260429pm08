package com.chatroom.common;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

public class MessageCodec {
    
    public static ByteBuffer encode(Message message) throws IOException {
        byte[] body = serializeMessage(message);
        
        int totalSize = ProtocolConstant.HEADER_SIZE + body.length;
        ByteBuffer buffer = ByteBuffer.allocate(totalSize);
        
        buffer.putInt(ProtocolConstant.MAGIC_NUMBER);
        
        buffer.putInt(body.length);
        
        buffer.put(body);
        
        buffer.flip();
        return buffer;
    }
    
    public static List<Message> decode(ByteBuffer buffer) throws IOException, ClassNotFoundException {
        List<Message> messages = new ArrayList<>();
        
        while (buffer.remaining() >= ProtocolConstant.HEADER_SIZE) {
            buffer.mark();
            
            int magic = buffer.getInt();
            if (magic != ProtocolConstant.MAGIC_NUMBER) {
                buffer.reset();
                skipInvalidData(buffer);
                continue;
            }
            
            int length = buffer.getInt();
            
            if (length <= 0 || length > ProtocolConstant.MAX_MESSAGE_SIZE) {
                buffer.reset();
                skipInvalidData(buffer);
                continue;
            }
            
            if (buffer.remaining() < length) {
                buffer.reset();
                break;
            }
            
            byte[] body = new byte[length];
            buffer.get(body);
            
            Message message = deserializeMessage(body);
            if (message != null) {
                messages.add(message);
            }
        }
        
        return messages;
    }
    
    private static void skipInvalidData(ByteBuffer buffer) {
        if (buffer.hasRemaining()) {
            buffer.get();
        }
    }
    
    private static byte[] serializeMessage(Message message) throws IOException {
        if (message == null) {
            return new byte[0];
        }
        
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ObjectOutputStream oos = new ObjectOutputStream(baos)) {
            oos.writeObject(message);
            oos.flush();
        }
        return baos.toByteArray();
    }
    
    private static Message deserializeMessage(byte[] data) throws IOException, ClassNotFoundException {
        if (data == null || data.length == 0) {
            return null;
        }
        
        ByteArrayInputStream bais = new ByteArrayInputStream(data);
        try (ObjectInputStream ois = new ObjectInputStream(bais)) {
            return (Message) ois.readObject();
        }
    }
    
    public static boolean checkMagic(ByteBuffer buffer) {
        if (buffer.remaining() < ProtocolConstant.MAGIC_SIZE) {
            return false;
        }
        buffer.mark();
        int magic = buffer.getInt();
        buffer.reset();
        return magic == ProtocolConstant.MAGIC_NUMBER;
    }
}
