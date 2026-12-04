package com.rtca.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;

public class TypingEvent {

    private Long conversationId;
    private Long userId;
    private String username;
    @JsonProperty("typing")
    @JsonAlias("isTyping")
    private boolean isTyping;

    public TypingEvent() {
    }

    public TypingEvent(Long conversationId, Long userId, String username, boolean isTyping) {
        this.conversationId = conversationId;
        this.userId = userId;
        this.username = username;
        this.isTyping = isTyping;
    }

    public Long getConversationId() {
        return conversationId;
    }

    public void setConversationId(Long conversationId) {
        this.conversationId = conversationId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public boolean isTyping() {
        return isTyping;
    }

    public void setTyping(boolean typing) {
        isTyping = typing;
    }
}
