package com.flowork.flowork.domain.chat.event;

/** 멘션 알림. 메시지·멘션이 커밋된 뒤에만 전송된다 (MentionNotificationListener). */
public record MentionNotificationEvent(Long mentionedUserId, String text) {
}
