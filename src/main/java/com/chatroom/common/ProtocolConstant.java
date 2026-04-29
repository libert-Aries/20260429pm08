package com.chatroom.common;

public class ProtocolConstant {
    
    public static final int MAGIC_NUMBER = 0xCAFEBABE;
    
    public static final int HEADER_SIZE = 8;
    
    public static final int MAGIC_OFFSET = 0;
    public static final int LENGTH_OFFSET = 4;
    
    public static final int MAGIC_SIZE = 4;
    public static final int LENGTH_SIZE = 4;
    
    public static final int MAX_MESSAGE_SIZE = 1024 * 1024;
    
    public static final int INITIAL_BUFFER_SIZE = 4096;
    
    public static final int MAX_BUFFER_SIZE = 10 * 1024 * 1024;
}
