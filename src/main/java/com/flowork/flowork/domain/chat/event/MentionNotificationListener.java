package com.flowork.flowork.domain.chat.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 멘션 알림을 커밋 이후에 보낸다.
 * 커밋 전에 보내면 롤백된 메시지에 대한 알림이 나가거나, 알림을 받고 조회했는데 메시지가 아직 없을 수 있다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MentionNotificationListener {

    private final SimpMessagingTemplate messagingTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMention(MentionNotificationEvent event) {
        messagingTemplate.convertAndSend("/topic/user." + event.mentionedUserId(), event.text());
        log.debug("멘션 알림 발송 - to userId: {}", event.mentionedUserId());
    }
}
