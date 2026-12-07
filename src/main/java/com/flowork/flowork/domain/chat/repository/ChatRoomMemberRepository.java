package com.flowork.flowork.domain.chat.repository;

import com.flowork.flowork.domain.chat.entity.ChatRoom;
import com.flowork.flowork.domain.chat.entity.ChatRoomMember;
import com.flowork.flowork.domain.user.entity.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatRoomMemberRepository extends JpaRepository<ChatRoomMember, Long> {
    //char member List.
    @EntityGraph(attributePaths = "user")
    List<ChatRoomMember> findByChatRoom(ChatRoom chatRoom);
    // 방 id / 유저 id로 참여 여부 확인 (권한 체크용)
    boolean existsByChatRoomIdAndUserId(Long roomId, Long userId);
    // participating check
    boolean existsByChatRoomAndUser(ChatRoom chatRoom, User user);
    //내가 참여한 채팅방 list.
    @EntityGraph(attributePaths = "chatRoom")
    List<ChatRoomMember> findByUser(User user);
}
