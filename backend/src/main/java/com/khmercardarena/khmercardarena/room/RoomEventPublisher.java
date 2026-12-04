package com.khmercardarena.khmercardarena.room;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.khmercardarena.khmercardarena.game.GameDtos.RoomEvent;

/**
 * Publishes room events (players changed, game started/stopped) on
 * /topic/room/{roomId}/events. When called inside a transaction the event is
 * sent after commit so clients that react by re-fetching see fresh data.
 */
@Component
public class RoomEventPublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public RoomEventPublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void publish(Long roomId, String type, String status) {
        Runnable send = () -> messagingTemplate.convertAndSend(
                "/topic/room/" + roomId + "/events", new RoomEvent(type, status));

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }
}