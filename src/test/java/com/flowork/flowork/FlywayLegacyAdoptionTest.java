package com.flowork.flowork;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Flyway 도입 전에 ddl-auto=update로 만든 기존 DB도 prod 설정(baseline-on-migrate, baseline-version=1)으로
 * 기동할 수 있는지 검증한다: V1은 건너뛰고, V2가 message.content를 1000자로 넓히고,
 * V3·V4가 기존 방에 초대 코드를 채운다.
 */
class FlywayLegacyAdoptionTest {

    private static final String URL = "jdbc:h2:mem:legacy;MODE=MySQL;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";

    @Test
    void existingSchemaIsBaselinedAndUpgraded() throws Exception {
        // Flyway 도입 전 스키마: V1과 같되 content가 기본 길이(255)
        String v1;
        try (var in = getClass().getResourceAsStream("/db/migration/V1__init.sql")) {
            v1 = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String legacy = v1.replace("VARCHAR(1000)", "VARCHAR(255)").replaceAll("(?m)^\\s*--.*$", "");
        try (Connection c = DriverManager.getConnection(URL, "sa", "");
             Statement st = c.createStatement()) {
            for (String sql : legacy.split(";")) {
                if (!sql.isBlank()) st.execute(sql);
            }
            st.execute("INSERT INTO chat_room (name, type) VALUES ('old room', 'GROUP')");
        }

        Flyway flyway = Flyway.configure()
                .dataSource(URL, "sa", "")
                .baselineOnMigrate(true)
                .baselineVersion("1")
                .load();
        flyway.migrate();

        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("4");
        try (Connection c = DriverManager.getConnection(URL, "sa", "")) {
            try (ResultSet rs = c.getMetaData().getColumns(null, null, "MESSAGE", "CONTENT")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt("COLUMN_SIZE")).isEqualTo(1000);
            }
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT invite_code FROM chat_room")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).hasSize(10);
            }
        }
    }
}
