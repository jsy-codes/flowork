package com.flowork.flowork.domain.chat.entity;

import com.flowork.flowork.domain.user.entity.User;

import jakarta.persistence.*;
import lombok.*;


import java.time.LocalDateTime;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
// 같은 방에 같은 유저가 두 번 들어가지 않도록 DB에서도 막는다 (동시 참가 요청 대비)
@Table(uniqueConstraints = @UniqueConstraint(
        name = "uk_chat_room_member_room_user", columnNames = {"chat_room_id", "user_id"}))
public class ChatRoomMember {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    private ChatRoom chatRoom;

    @ManyToOne(fetch = FetchType.LAZY)
    private User user;

    @Enumerated(EnumType.STRING)
    private RoomRole role;

    private LocalDateTime joinedAt;

    @PrePersist
    public void init(){
        this.joinedAt = LocalDateTime.now();
    }
}
