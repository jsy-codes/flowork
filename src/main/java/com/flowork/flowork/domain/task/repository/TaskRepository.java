package com.flowork.flowork.domain.task.repository;

import com.flowork.flowork.domain.chat.entity.ChatRoom;
import com.flowork.flowork.domain.task.entity.Task;
import com.flowork.flowork.domain.task.entity.TaskStatus;
import com.flowork.flowork.domain.user.entity.User;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface TaskRepository extends JpaRepository<Task, Long> {

    @Query("SELECT t FROM Task t JOIN FETCH t.assignee WHERE t.chatRoom = :chatRoom")
    List<Task> findByChatRoom(@Param("chatRoom") ChatRoom chatRoom);

    @Query("SELECT t FROM Task t JOIN FETCH t.assignee " +
            "WHERE t.chatRoom = :chatRoom AND t.status = 'COMPLETED'")
    List<Task> findCompletedByChatRoom(@Param("chatRoom") ChatRoom chatRoom);

    @EntityGraph(attributePaths = "assignee")
    List<Task> findByAssignee(User assignee);

    List<Task> findByAssigneeAndStatus(User assignee, TaskStatus status);

    // TaskRepository
    long countByChatRoomAndAssigneeAndStatus(ChatRoom room, User assignee, TaskStatus status);
}
