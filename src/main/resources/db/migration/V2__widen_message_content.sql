-- Flyway 도입 전(ddl-auto=update)에 만들어진 DB는 baseline(V1)으로 등록된 뒤 이 스크립트부터 실행된다.
-- 그 DB의 message.content는 VARCHAR(255)라서 엔티티(1000자)에 맞게 넓힌다. 새 DB에서는 변화 없음.
ALTER TABLE message MODIFY content VARCHAR(1000) NOT NULL;
