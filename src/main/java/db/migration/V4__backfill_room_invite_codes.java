package db.migration;

import com.flowork.flowork.domain.chat.entity.ChatRoom;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * 초대 코드가 없는 기존 방에 코드를 채운다.
 * 코드 생성 규칙을 엔티티(ChatRoom.newInviteCode)와 같게 쓰려고 SQL 대신 Java 마이그레이션으로 작성했다.
 */
public class V4__backfill_room_invite_codes extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        List<Long> ids = new ArrayList<>();
        try (Statement st = context.getConnection().createStatement();
             ResultSet rs = st.executeQuery("SELECT id FROM chat_room WHERE invite_code IS NULL")) {
            while (rs.next()) ids.add(rs.getLong(1));
        }
        try (PreparedStatement ps = context.getConnection()
                .prepareStatement("UPDATE chat_room SET invite_code = ? WHERE id = ?")) {
            for (Long id : ids) {
                ps.setString(1, ChatRoom.newInviteCode());
                ps.setLong(2, id);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
