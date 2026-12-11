package com.flowork.flowork.domain.task.entity;

import com.flowork.flowork.domain.chat.entity.ChatRoom;
import com.flowork.flowork.domain.chat.entity.Message;
import com.flowork.flowork.domain.user.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class Task {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ChatRoom chatRoom;      // 소속 방 (필수)

    @ManyToOne(fetch = FetchType.LAZY)
    private User assignee;

    @ManyToOne(fetch = FetchType.LAZY)
    private Message message; //출처 메시지 (선택)

    @Enumerated(EnumType.STRING)
    private TaskStatus status;

    private LocalDateTime createdAt;
    private LocalDateTime completedAt;

    @PrePersist
    public void init() {
        this.createdAt = LocalDateTime.now();
        this.status = TaskStatus.PENDING;
    }
    /** 같은 상태로 다시 바꾸는 요청은 무시한다 (완료 → 완료로 completedAt·소요 시간이 바뀌지 않게) */
    public void updateStatus(TaskStatus status) {
        if (this.status == status) return;
        this.status = status;
        this.completedAt = (status == TaskStatus.COMPLETED) ? LocalDateTime.now() : null;
    }
    //소요 시간 계산(분 단위).
    public Long getDurationMinutes(){
        if(createdAt == null || completedAt == null) return null;
        return java.time.Duration.between(createdAt,completedAt).toMinutes();
    }

}
