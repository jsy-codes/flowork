package com.flowork.flowork.chat;

import com.flowork.flowork.domain.activity.repository.ActivityLogRepository;
import com.flowork.flowork.domain.chat.entity.RoomType;
import com.flowork.flowork.domain.chat.repository.ChatRoomMemberRepository;
import com.flowork.flowork.domain.chat.repository.ChatRoomRepository;
import com.flowork.flowork.domain.chat.repository.MentionRepository;
import com.flowork.flowork.domain.chat.repository.MessageRepository;
import com.flowork.flowork.domain.chat.service.ChatRoomService;
import com.flowork.flowork.domain.chat.service.MessageService;
import com.flowork.flowork.domain.user.entity.Role;
import com.flowork.flowork.domain.user.entity.User;
import com.flowork.flowork.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 메시지와 멘션은 한 트랜잭션으로 저장되고, 멘션 알림은 커밋된 뒤에만 나간다.
 */
@SpringBootTest
@ActiveProfiles("test")
class MentionNotificationTest {

    @MockitoBean SimpMessagingTemplate messagingTemplate;

    @Autowired MessageService messageService;
    @Autowired ChatRoomService chatRoomService;
    @Autowired UserRepository userRepository;
    @Autowired ChatRoomRepository chatRoomRepository;
    @Autowired ChatRoomMemberRepository chatRoomMemberRepository;
    @Autowired MessageRepository messageRepository;
    @Autowired MentionRepository mentionRepository;
    @Autowired ActivityLogRepository activityLogRepository;
    @Autowired TransactionTemplate transactionTemplate;

    private User host;
    private User bob;
    private Long roomId;

    @BeforeEach
    void setUp() {
        mentionRepository.deleteAll();
        activityLogRepository.deleteAll();
        messageRepository.deleteAll();
        chatRoomMemberRepository.deleteAll();
        chatRoomRepository.deleteAll();
        userRepository.deleteAll();
        host = userRepository.save(User.builder().username("host").email("host@test.com").password("x").role(Role.USER).build());
        bob = userRepository.save(User.builder().username("bob").email("bob@test.com").password("x").role(Role.USER).build());
        roomId = chatRoomService.createRoom("room", RoomType.GROUP, host.getId()).getId();
        chatRoomService.joinRoom(roomId, bob.getId());
    }

    @Test
    @DisplayName("커밋되면 메시지·멘션이 함께 저장되고 멘션 알림이 전송된다")
    void notifiesAfterCommit() {
        messageService.saveMessage(roomId, host.getId(), "@bob 확인 부탁");

        assertThat(messageRepository.count()).isEqualTo(1);
        assertThat(mentionRepository.count()).isEqualTo(1);
        verify(messagingTemplate).convertAndSend(eq("/topic/user." + bob.getId()), anyString());
    }

    @Test
    @DisplayName("롤백되면 메시지도 멘션도 남지 않고, 멘션 알림도 나가지 않는다")
    void noNotificationOnRollback() {
        transactionTemplate.executeWithoutResult(status -> {
            messageService.saveMessage(roomId, host.getId(), "@bob 확인 부탁");
            status.setRollbackOnly();
        });

        assertThat(messageRepository.count()).isZero();
        assertThat(mentionRepository.count()).isZero();
        verify(messagingTemplate, never()).convertAndSend(anyString(), any(Object.class));
    }
}
