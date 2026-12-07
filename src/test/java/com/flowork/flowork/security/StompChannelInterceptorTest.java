package com.flowork.flowork.security;

import com.flowork.flowork.domain.chat.repository.ChatRoomMemberRepository;
import com.flowork.flowork.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** STOMP CONNECT 인증과 SUBSCRIBE 권한 검사를 컨텍스트 없이 검증한다. */
class StompChannelInterceptorTest {

    private static final Long ME = 7L;

    private JwtTokenProvider jwt;
    private ChatRoomMemberRepository memberRepository;
    private StompChannelInterceptor interceptor;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        jwt = mock(JwtTokenProvider.class);
        memberRepository = mock(ChatRoomMemberRepository.class);
        interceptor = new StompChannelInterceptor(
                jwt, mock(CustomUserDetailsService.class), mock(RedisTemplate.class), memberRepository);
    }

    private Message<byte[]> subscribe(String destination, boolean authenticated) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination(destination);
        if (authenticated) {
            CustomUserDetails details = mock(CustomUserDetails.class);
            when(details.getUserId()).thenReturn(ME);
            accessor.setUser(new UsernamePasswordAuthenticationToken(details, null, List.of()));
        }
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    @Test
    @DisplayName("방 멤버는 방 토픽을 구독할 수 있다")
    void memberCanSubscribeRoomTopic() {
        when(memberRepository.existsByChatRoomIdAndUserId(1L, ME)).thenReturn(true);

        assertThatCode(() -> interceptor.preSend(subscribe("/topic/room.1", true), null))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("방 멤버가 아니면 방 토픽 구독이 거부된다")
    void nonMemberCannotSubscribeRoomTopic() {
        when(memberRepository.existsByChatRoomIdAndUserId(1L, ME)).thenReturn(false);

        assertThatThrownBy(() -> interceptor.preSend(subscribe("/topic/room.1", true), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("본인 알림 채널만 구독할 수 있다")
    void userTopicIsOwnerOnly() {
        assertThatCode(() -> interceptor.preSend(subscribe("/topic/user." + ME, true), null))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> interceptor.preSend(subscribe("/topic/user.8", true), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("인증 없는 구독, 알 수 없는 경로, 숫자가 아닌 id는 거부된다")
    void rejectsUnauthenticatedOrUnknownDestination() {
        assertThatThrownBy(() -> interceptor.preSend(subscribe("/topic/room.1", false), null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> interceptor.preSend(subscribe("/topic/other", true), null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> interceptor.preSend(subscribe("/topic/room.abc", true), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("CONNECT에 Access Token이 아니면 연결이 거부된다")
    void connectRequiresValidAccessToken() {
        when(jwt.validateAccessToken(any())).thenReturn(false);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.addNativeHeader("Authorization", "Bearer refresh-token");
        accessor.setLeaveMutable(true);
        Message<byte[]> connect = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(connect, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
