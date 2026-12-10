package com.flowork.flowork;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Flyway 도입 전에 ddl-auto=update로 만든 기존 DB도 prod 설정(baseline-on-migrate, baseline-version=1)으로
 * 기동할 수 있는지 검증한다: V1은 건너뛰고 V2가 message.content를 1000자로 넓힌다.
 */
class FlywayLegacyAdoptionTest {

    private static final String URL = "jdbc:h2:mem:legacy;MODE=MySQL;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";

    @Test
    void existingSchemaIsBaselinedAndUpgraded() throws Exception {
        try (Connection c = DriverManager.getConnection(URL, "sa", "");
             Statement st = c.createStatement()) {
            // Flyway 도입 전 스키마의 일부 (content가 기본 길이 255)
            st.execute("CREATE TABLE message (id BIGINT AUTO_INCREMENT PRIMARY KEY, content VARCHAR(255) NOT NULL)");
        }

        Flyway flyway = Flyway.configure()
                .dataSource(URL, "sa", "")
                .baselineOnMigrate(true)
                .baselineVersion("1")
                .load();
        flyway.migrate();

        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("2");
        try (Connection c = DriverManager.getConnection(URL, "sa", "");
             ResultSet rs = c.getMetaData().getColumns(null, null, "MESSAGE", "CONTENT")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt("COLUMN_SIZE")).isEqualTo(1000);
        }
    }
}
