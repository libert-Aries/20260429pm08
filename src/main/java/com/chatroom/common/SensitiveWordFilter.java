package com.chatroom.common;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.*;

public class SensitiveWordFilter {
    private static final String REPLACEMENT = "***";
    private Set<String> sensitiveWords;
    private TrieNode root;
    
    private static class TrieNode {
        Map<Character, TrieNode> children = new HashMap<>();
        boolean isEnd = false;
    }
    
    public SensitiveWordFilter() {
        this.sensitiveWords = new HashSet<>();
        this.root = new TrieNode();
    }
    
    public SensitiveWordFilter(String configFilePath) {
        this();
        loadFromFile(configFilePath);
    }
    
    public void loadFromFile(String filePath) {
        try (BufferedReader reader = new BufferedReader(new FileReader(filePath))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) {
                    addSensitiveWord(line);
                }
            }
            System.out.println("成功加载 " + sensitiveWords.size() + " 个敏感词");
        } catch (IOException e) {
            System.err.println("加载敏感词文件失败: " + e.getMessage());
            addDefaultSensitiveWords();
        }
    }
    
    private void addDefaultSensitiveWords() {
        String[] defaults = {
            "脏话", "敏感词", "违规", "违法",
            "赌博", "色情", "暴力", "恐怖",
            "毒品", "枪支", "诈骗", "洗钱"
        };
        for (String word : defaults) {
            addSensitiveWord(word);
        }
        System.out.println("使用默认敏感词列表，共 " + sensitiveWords.size() + " 个");
    }
    
    public void addSensitiveWord(String word) {
        if (word == null || word.trim().isEmpty()) {
            return;
        }
        word = word.trim();
        if (sensitiveWords.add(word)) {
            addToTrie(word);
        }
    }
    
    private void addToTrie(String word) {
        TrieNode current = root;
        for (char c : word.toCharArray()) {
            current.children.putIfAbsent(c, new TrieNode());
            current = current.children.get(c);
        }
        current.isEnd = true;
    }
    
    public String filter(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        
        StringBuilder result = new StringBuilder();
        int pos = 0;
        int length = text.length();
        
        while (pos < length) {
            TrieNode current = root;
            int matchLength = 0;
            int maxMatchLength = 0;
            
            for (int i = pos; i < length; i++) {
                char c = text.charAt(i);
                if (current.children.containsKey(c)) {
                    current = current.children.get(c);
                    matchLength++;
                    if (current.isEnd) {
                        maxMatchLength = matchLength;
                    }
                } else {
                    break;
                }
            }
            
            if (maxMatchLength > 0) {
                result.append(REPLACEMENT);
                pos += maxMatchLength;
            } else {
                result.append(text.charAt(pos));
                pos++;
            }
        }
        
        return result.toString();
    }
    
    public boolean containsSensitiveWord(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        
        int length = text.length();
        for (int i = 0; i < length; i++) {
            TrieNode current = root;
            int matchLength = 0;
            
            for (int j = i; j < length; j++) {
                char c = text.charAt(j);
                if (current.children.containsKey(c)) {
                    current = current.children.get(c);
                    matchLength++;
                    if (current.isEnd) {
                        return true;
                    }
                } else {
                    break;
                }
            }
        }
        
        return false;
    }
    
    public Set<String> getSensitiveWords() {
        return Collections.unmodifiableSet(sensitiveWords);
    }
    
    public int getSensitiveWordCount() {
        return sensitiveWords.size();
    }
}
