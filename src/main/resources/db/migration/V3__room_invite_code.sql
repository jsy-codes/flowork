-- 방 참가를 초대 코드로 제한한다. 기존 방의 코드는 V4(Java 마이그레이션)가 채운다.
ALTER TABLE chat_room ADD COLUMN invite_code VARCHAR(10);
ALTER TABLE chat_room ADD CONSTRAINT uk_chat_room_invite_code UNIQUE (invite_code);

-- 같은 방에 같은 유저가 중복 참가하지 않도록 DB 차원에서도 막는다
ALTER TABLE chat_room_member ADD CONSTRAINT uk_chat_room_member_room_user UNIQUE (chat_room_id, user_id);
