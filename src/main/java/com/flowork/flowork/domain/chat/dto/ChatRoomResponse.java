package com.flowork.flowork.domain.chat.dto;

import com.flowork.flowork.domain.chat.entity.ChatRoom;
import com.flowork.flowork.domain.chat.entity.RoomType;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
public class ChatRoomResponse {
    private Long id;
    private String name;
    private RoomType type;
    private LocalDateTime createdAt;
    private String inviteCode;   // 방 멤버에게만 내려가는 응답(내 방 목록·생성·참가)이라 포함한다

    public static ChatRoomResponse from(ChatRoom chatRoom) {
        return new ChatRoomResponse(chatRoom.getId(),
                chatRoom.getName(),
                chatRoom.getType(),
                chatRoom.getCreatedAt(),
                chatRoom.getInviteCode());
    }
}
