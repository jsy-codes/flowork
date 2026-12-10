package com.flowork.flowork;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/**
 * Flyway 마이그레이션(db/migration)이 JPA 엔티티와 일치하는지 검증한다.
 * prod와 같은 방식(Flyway로 스키마 생성 → ddl-auto=validate)으로 컨텍스트를 띄우고,
 * 엔티티에 컬럼을 추가하고 마이그레이션을 빠뜨리면 이 테스트가 실패한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:flyway;MODE=MySQL;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class FlywayMigrationTest {

    @Test
    void migrationMatchesEntities() {
    }
}
