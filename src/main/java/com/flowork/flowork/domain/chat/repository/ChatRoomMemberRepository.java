package com.flowork.flowork.domain.chat.repository;

import com.flowork.flowork.domain.chat.entity.ChatRoom;
import com.flowork.flowork.domain.chat.entity.ChatRoomMember;
import com.flowork.flowork.domain.user.entity.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ChatRoomMemberRepository extends JpaRepository<ChatRoomMember, Long> {
    //char member List.
    @EntityGraph(attributePaths = "user")
    List<ChatRoomMember> findByChatRoom(ChatRoom chatRoom);
    // 방 id / 유저 id로 참여 여부 확인 (권한 체크용)
    boolean existsByChatRoomIdAndUserId(Long roomId, Long userId);
    Optional<ChatRoomMember> findByChatRoomIdAndUserId(Long roomId, Long userId);
    // 방 멤버 id 목록 (방 단위 집계에서 멤버만 남기기 위해 사용)
    @Query("SELECT m.user.id FROM ChatRoomMember m WHERE m.chatRoom.id = :roomId")
    List<Long> findUserIdsByChatRoomId(@Param("roomId") Long roomId);
    // participating check
    boolean existsByChatRoomAndUser(ChatRoom chatRoom, User user);
    //내가 참여한 채팅방 list.
    @EntityGraph(attributePaths = "chatRoom")
    List<ChatRoomMember> findByUser(User user);
}
