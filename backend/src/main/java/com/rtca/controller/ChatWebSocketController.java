package com.rtca.controller;

import com.rtca.dto.ChatMessageRequest;
import com.rtca.dto.ChatMessageResponse;
import com.rtca.dto.TypingEvent;
import com.rtca.security.UserPrincipal;
import com.rtca.service.MessageService;
import com.rtca.service.RealtimeBroadcastService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
public class ChatWebSocketController {

    private static final Logger logger = LoggerFactory.getLogger(ChatWebSocketController.class);

    private final MessageService messageService;
    private final SimpMessagingTemplate messagingTemplate;
    private final RealtimeBroadcastService broadcastService;

    @Autowired
    public ChatWebSocketController(MessageService messageService,
                                   SimpMessagingTemplate messagingTemplate,
                                   RealtimeBroadcastService broadcastService) {
        this.messageService = messageService;
        this.messagingTemplate = messagingTemplate;
        this.broadcastService = broadcastService;
    }

    @MessageMapping("/chat.sendMessage")
    public void sendMessage(@Valid @Payload ChatMessageRequest request, Principal principal) {
        if (principal == null) {
            logger.error("STOMP message rejected: Principal is unauthenticated.");
            return;
        }

        UserPrincipal currentUser = null;
        if (principal instanceof UsernamePasswordAuthenticationToken token) {
            currentUser = (UserPrincipal) token.getPrincipal();
        }

        if (currentUser == null) {
            logger.error("STOMP message rejected: Could not extract UserPrincipal.");
            return;
        }

        try {
            ChatMessageResponse response = messageService.processAndSaveMessage(currentUser.getId(), request);
            broadcastService.broadcastNewMessage(response, currentUser.getId(), currentUser.getUsername());
            logger.info("Real-time message delivered for conversation: {}", response.getConversationId());
        } catch (Exception e) {
            logger.error("Failed to process and deliver real-time STOMP message: {}", e.getMessage());
        }
    }

    @MessageMapping("/chat.typing")
    public void handleTyping(@Payload TypingEvent event, Principal principal) {
        if (principal == null || event.getConversationId() == null) return;

        UserPrincipal currentUser = null;
        if (principal instanceof UsernamePasswordAuthenticationToken token) {
            currentUser = (UserPrincipal) token.getPrincipal();
        }

        if (currentUser == null) return;

        event.setUserId(currentUser.getId());
        event.setUsername(currentUser.getUsername());

        String destination = "/topic/conversation." + event.getConversationId() + ".typing";
        messagingTemplate.convertAndSend(destination, event);
    }
}
