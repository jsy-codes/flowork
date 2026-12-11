package com.flowork.flowork.domain.chat.entity;

import jakarta.persistence.*;
import lombok.*;


import java.security.SecureRandom;
import java.time.LocalDateTime;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class ChatRoom {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Enumerated(EnumType.STRING)
    private RoomType type;

    private LocalDateTime createdAt;

    /** 방 참가용 초대 코드. 방 id만 알아서는 참가할 수 없고, 멤버에게 받은 코드가 있어야 한다. */
    @Column(unique = true, length = INVITE_CODE_LENGTH)
    private String inviteCode;

    public static final int INVITE_CODE_LENGTH = 10;
    // 헷갈리는 문자(0/O, 1/I/L)를 뺀 대문자·숫자
    private static final String INVITE_CODE_CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    public static String newInviteCode() {
        StringBuilder sb = new StringBuilder(INVITE_CODE_LENGTH);
        for (int i = 0; i < INVITE_CODE_LENGTH; i++) {
            sb.append(INVITE_CODE_CHARS.charAt(RANDOM.nextInt(INVITE_CODE_CHARS.length())));
        }
        return sb.toString();
    }

    @PrePersist
    public void init()
    {
        createdAt = LocalDateTime.now();
        if (inviteCode == null) inviteCode = newInviteCode();
    }

    /** 코드가 유출됐을 때 호스트가 새 코드로 바꾼다. 이전 코드로는 더 이상 참가할 수 없다. */
    public void regenerateInviteCode() {
        this.inviteCode = newInviteCode();
    }

    public void updateName(String name){
        this.name = name;
    }
}
