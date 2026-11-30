package com.flowork.flowork.domain.activity.repository;

import com.flowork.flowork.domain.activity.entity.ActivityLog;
import com.flowork.flowork.domain.activity.entity.ActivityType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface ActivityLogRepository extends JpaRepository<ActivityLog,Long> {
    List<ActivityLog> findByUserIdAndType(Long userId, ActivityType type);
    List<ActivityLog> findByUserId(Long userId);
    // 기간별 집계용
    List<ActivityLog> findByUserIdAndCreatedAtBetween(
            Long userId, LocalDateTime from, LocalDateTime to);

    long countByUserIdAndType(Long userId, ActivityType type); // contribution 추가

    // 방 단위 집계 (health용)
    long countByRoomIdAndType(Long roomId, ActivityType type);

    @Query("SELECT DISTINCT a.userId FROM ActivityLog a WHERE a.roomId = :roomId AND a.type = :type")
    List<Long> findDistinctUserIdsByRoomIdAndType(@Param("roomId") Long roomId, @Param("type") ActivityType type);

    @Query("SELECT a.userId, a.type, COUNT(a) FROM ActivityLog a "+
    "WHERE a.roomId = :roomId GROUP BY a.userId,a.type")
    List<Object[]> countGroupByUserAndType(@Param("roomId") Long roomId);
}
