package com.flowork.flowork.domain.chat.service;

import com.flowork.flowork.domain.chat.dto.ChatRoomResponse;
import com.flowork.flowork.domain.chat.dto.MemberResponse;
import com.flowork.flowork.domain.chat.entity.ChatRoom;
import com.flowork.flowork.domain.chat.entity.ChatRoomMember;
import com.flowork.flowork.domain.chat.entity.RoomRole;
import com.flowork.flowork.domain.chat.entity.RoomType;
import com.flowork.flowork.domain.chat.repository.ChatRoomMemberRepository;
import com.flowork.flowork.domain.chat.repository.ChatRoomRepository;
import com.flowork.flowork.domain.user.entity.User;
import com.flowork.flowork.domain.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly=true)
@RequiredArgsConstructor
public class ChatRoomService {
    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final UserService userService;
    // 채팅방 생성 - 만든 사람은 host로 자동참가
    @Transactional
    public ChatRoomResponse createRoom(String name, RoomType roomType,Long userId) {
        User user = userService.findById(userId);
        ChatRoom chatRoom = ChatRoom.builder()
                .name(name)
                .type(roomType)
                .build();
        chatRoomRepository.save(chatRoom);
        ChatRoomMember host = ChatRoomMember.builder()
                .chatRoom(chatRoom)
                .user(user)
                .role(RoomRole.HOST)
                .build();
        chatRoomMemberRepository.save(host);
        return ChatRoomResponse.from(chatRoom);
    }
    /** 초대 코드로 채팅방 참가. API로 열린 참가 경로는 이것뿐이다. */
    @Transactional
    public ChatRoomResponse joinByInviteCode(String inviteCode, Long userId) {
        ChatRoom room = chatRoomRepository.findByInviteCode(inviteCode.trim().toUpperCase())
                .orElseThrow(() -> new IllegalArgumentException("유효하지 않은 초대 코드입니다."));
        addMember(room, userService.findById(userId));
        return ChatRoomResponse.from(room);
    }

    /** 초대 코드 재발급 — 방장만 가능. 이전 코드는 즉시 무효가 된다. */
    @Transactional
    public ChatRoomResponse regenerateInviteCode(Long roomId, Long userId) {
        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new IllegalArgumentException("Room Not Found"));
        ChatRoomMember member = chatRoomMemberRepository.findByChatRoomIdAndUserId(roomId, userId)
                .orElseThrow(() -> new AccessDeniedException("채팅방 멤버만 접근할 수 있습니다."));
        if (member.getRole() != RoomRole.HOST) {
            throw new AccessDeniedException("방장만 초대 코드를 재발급할 수 있습니다.");
        }
        room.regenerateInviteCode();
        return ChatRoomResponse.from(room);
    }

    /** 내부용 참가 (데모 데이터·테스트). 외부 요청은 joinByInviteCode를 거친다. */
    @Transactional
    public void joinRoom(Long roomId, Long userId) {
        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(()-> new IllegalArgumentException("Room Not Found"));
        addMember(room, userService.findById(userId));
    }

    private void addMember(ChatRoom room, User user) {
        if(chatRoomMemberRepository.existsByChatRoomAndUser(room,user)){
            throw new IllegalArgumentException("이미 참가한 채팅방입니다.");
        }
        ChatRoomMember member = ChatRoomMember.builder()
                .chatRoom(room)
                .user(user)
                .role(RoomRole.MEMBER)
                .build();
        chatRoomMemberRepository.save(member);
    }
    /** 방 멤버가 아니면 접근을 거부한다. 방 단위 조회·전송 API 공통 검사 */
    public void assertMember(Long roomId, Long userId) {
        if (userId == null || !chatRoomMemberRepository.existsByChatRoomIdAndUserId(roomId, userId)) {
            throw new AccessDeniedException("채팅방 멤버만 접근할 수 있습니다.");
        }
    }
    /*내가 참가한 채팅방 List*/
    public List<ChatRoomResponse> getMyRooms(Long userId) {
        User user = userService.findById(userId);
        return chatRoomMemberRepository.findByUser(user).stream()
                .map(m->ChatRoomResponse.from(m.getChatRoom()))
                .toList();
    }
    //채팅방 member List
    public List<MemberResponse> getMembers(Long roomId) {
        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(()-> new IllegalArgumentException("Room Not Found"));
        return chatRoomMemberRepository.findByChatRoom(room).stream()
                .map(MemberResponse::from)
                .toList();
    }
}
