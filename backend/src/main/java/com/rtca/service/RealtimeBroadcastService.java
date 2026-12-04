package com.rtca.service;

import com.rtca.dto.ChatMessageResponse;
import com.rtca.dto.NotificationEvent;
import com.rtca.model.ConversationParticipant;
import com.rtca.repository.ConversationParticipantRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RealtimeBroadcastService {

    private final SimpMessagingTemplate messagingTemplate;
    private final ConversationParticipantRepository participantRepository;

    @Autowired
    public RealtimeBroadcastService(SimpMessagingTemplate messagingTemplate,
                                    ConversationParticipantRepository participantRepository) {
        this.messagingTemplate = messagingTemplate;
        this.participantRepository = participantRepository;
    }

    /**
     * Broadcasts a newly saved message to the conversation STOMP topic and dispatches
     * real-time notification alerts to all other participants.
     */
    public void broadcastNewMessage(ChatMessageResponse response, Long senderId, String senderUsername) {
        String destination = "/topic/conversation." + response.getConversationId();
        messagingTemplate.convertAndSend(destination, response);

        List<ConversationParticipant> participants =
                participantRepository.findByConversationId(response.getConversationId());
        for (ConversationParticipant p : participants) {
            Long participantId = p.getUser().getId();
            if (!participantId.equals(senderId)) {
                NotificationEvent notification = new NotificationEvent(
                        "NEW_MESSAGE",
                        senderId,
                        senderUsername,
                        response.getConversationId(),
                        "New message from " + senderUsername
                );
                messagingTemplate.convertAndSend("/topic/user." + participantId + ".notifications", notification);
            }
        }
    }
}
