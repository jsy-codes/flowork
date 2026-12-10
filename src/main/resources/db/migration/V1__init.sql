-- 초기 스키마 (MySQL 8). JPA 엔티티와 일치해야 한다: prod는 ddl-auto=validate로 검증만 한다.

CREATE TABLE `user` (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    username   VARCHAR(255) NOT NULL,
    email      VARCHAR(255) NOT NULL,
    password   VARCHAR(255) NOT NULL,
    role       ENUM ('ADMIN', 'USER'),
    created_at DATETIME(6),
    PRIMARY KEY (id)
) ENGINE = InnoDB;

CREATE TABLE chat_room (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    name       VARCHAR(255),
    type       ENUM ('GROUP', 'PRIVATE'),
    created_at DATETIME(6),
    PRIMARY KEY (id)
) ENGINE = InnoDB;

CREATE TABLE chat_room_member (
    id           BIGINT NOT NULL AUTO_INCREMENT,
    chat_room_id BIGINT,
    user_id      BIGINT,
    role         ENUM ('HOST', 'MEMBER'),
    joined_at    DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_member_room FOREIGN KEY (chat_room_id) REFERENCES chat_room (id),
    CONSTRAINT fk_member_user FOREIGN KEY (user_id) REFERENCES `user` (id)
) ENGINE = InnoDB;

CREATE TABLE message (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    chat_room_id BIGINT,
    sender_id    BIGINT,
    content      VARCHAR(1000) NOT NULL,
    created_at   DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_message_room FOREIGN KEY (chat_room_id) REFERENCES chat_room (id),
    CONSTRAINT fk_message_sender FOREIGN KEY (sender_id) REFERENCES `user` (id)
) ENGINE = InnoDB;

CREATE TABLE mention (
    id           BIGINT NOT NULL AUTO_INCREMENT,
    message_id   BIGINT,
    mentioner_id BIGINT,
    mentioned_id BIGINT,
    created_at   DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_mention_message FOREIGN KEY (message_id) REFERENCES message (id),
    CONSTRAINT fk_mention_mentioner FOREIGN KEY (mentioner_id) REFERENCES `user` (id),
    CONSTRAINT fk_mention_mentioned FOREIGN KEY (mentioned_id) REFERENCES `user` (id)
) ENGINE = InnoDB;

CREATE TABLE task (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    title        VARCHAR(255) NOT NULL,
    chat_room_id BIGINT       NOT NULL,
    assignee_id  BIGINT,
    message_id   BIGINT,
    status       ENUM ('COMPLETED', 'IN_PROGRESS', 'PENDING'),
    created_at   DATETIME(6),
    completed_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_task_room FOREIGN KEY (chat_room_id) REFERENCES chat_room (id),
    CONSTRAINT fk_task_assignee FOREIGN KEY (assignee_id) REFERENCES `user` (id),
    CONSTRAINT fk_task_message FOREIGN KEY (message_id) REFERENCES message (id)
) ENGINE = InnoDB;

CREATE TABLE activity_log (
    id           BIGINT NOT NULL AUTO_INCREMENT,
    user_id      BIGINT,
    room_id      BIGINT,
    type         ENUM ('MENTION_RECEIVED', 'MESSAGE_CREATED', 'TASK_COMPLETED', 'TASK_CREATED'),
    reference_id BIGINT,
    created_at   DATETIME(6),
    PRIMARY KEY (id),
    -- 방 단위 집계(GROUP BY user_id, type / COUNT by type)용
    INDEX idx_activity_room_user_type (room_id, user_id, type)
) ENGINE = InnoDB;
