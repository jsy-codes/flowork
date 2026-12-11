package com.flowork.flowork.api;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.flowork.flowork.domain.activity.entity.ActivityType;
import com.flowork.flowork.domain.activity.repository.ActivityLogRepository;
import com.flowork.flowork.domain.chat.dto.ChatMessageResponse;
import com.flowork.flowork.domain.chat.entity.Message;
import com.flowork.flowork.domain.chat.entity.RoomType;
import com.flowork.flowork.domain.chat.repository.ChatRoomMemberRepository;
import com.flowork.flowork.domain.chat.repository.ChatRoomRepository;
import com.flowork.flowork.domain.chat.repository.MentionRepository;
import com.flowork.flowork.domain.chat.repository.MessageRepository;
import com.flowork.flowork.domain.chat.service.ChatRoomService;
import com.flowork.flowork.domain.chat.service.MessageService;
import com.flowork.flowork.domain.task.dto.CreateTaskRequest;
import com.flowork.flowork.domain.task.dto.TaskResponse;
import com.flowork.flowork.domain.task.repository.TaskRepository;
import com.flowork.flowork.domain.task.service.TaskService;
import com.flowork.flowork.domain.user.entity.User;
import com.flowork.flowork.domain.user.repository.UserRepository;
import com.flowork.flowork.support.InMemoryRefreshTokenStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.Slice;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * HTTP 계층 통합 테스트: 인증 흐름(회원가입/로그인/refresh), 401·403 응답, 방 단위 접근 제어,
 * 메시지 cursor 페이지네이션, 멘션 규칙, CSV Export.
 * AFTER_COMMIT + @Async 구조라 클래스에 @Transactional을 걸지 않는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(ApiIntegrationTest.LocalCacheConfig.class)
class ApiIntegrationTest {

    @TestConfiguration
    static class LocalCacheConfig {
        @Bean
        @Primary
        CacheManager testCacheManager() {
            return new ConcurrentMapCacheManager("contrib:summary", "contrib:health");
        }

        @Bean
        @Primary
        InMemoryRefreshTokenStore testRefreshTokenStore() {
            return new InMemoryRefreshTokenStore();
        }
    }

    private static final String PW = "password1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired UserRepository userRepository;
    @Autowired ChatRoomRepository chatRoomRepository;
    @Autowired ChatRoomMemberRepository chatRoomMemberRepository;
    @Autowired MessageRepository messageRepository;
    @Autowired MentionRepository mentionRepository;
    @Autowired TaskRepository taskRepository;
    @Autowired ActivityLogRepository activityLogRepository;
    @Autowired ChatRoomService chatRoomService;
    @Autowired MessageService messageService;
    @Autowired TaskService taskService;
    @Autowired CacheManager cacheManager;
    @Autowired InMemoryRefreshTokenStore refreshTokenStore;

    @BeforeEach
    void clean() {
        mentionRepository.deleteAll();
        activityLogRepository.deleteAll();
        taskRepository.deleteAll();
        messageRepository.deleteAll();
        chatRoomMemberRepository.deleteAll();
        chatRoomRepository.deleteAll();
        userRepository.deleteAll();
        cacheManager.getCacheNames().forEach(n -> cacheManager.getCache(n).clear());
        refreshTokenStore.clear();
    }

    // ---------- helpers ----------

    private String json(Object... kv) throws Exception {
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return om.writeValueAsString(m);
    }

    private ResultActions signup(String name, String email) throws Exception {
        return mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content(json("username", name, "email", email, "password", PW)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json("email", email, "password", password)));
    }

    /** 가입 + 로그인. 반환: [accessToken, refreshToken] */
    private String[] register(String name) throws Exception {
        signup(name, name + "@test.com").andExpect(status().isCreated());
        JsonNode body = om.readTree(login(name + "@test.com", PW).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        return new String[]{body.get("accessToken").asText(), body.get("refreshToken").asText()};
    }

    private User userOf(String name) {
        return userRepository.findByUsername(name).orElseThrow();
    }

    private static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder b, String token) {
        return b.header("Authorization", "Bearer " + token);
    }

    private Long newRoom(User host, User... members) {
        Long roomId = chatRoomService.createRoom("room", RoomType.GROUP, host.getId()).getId();
        for (User m : members) chatRoomService.joinRoom(roomId, m.getId());
        return roomId;
    }

    private void waitUntil(BooleanSupplier condition, String message) {
        long deadline = System.currentTimeMillis() + 5_000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) return;
            try { Thread.sleep(50); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        throw new AssertionError("시간 초과: " + message);
    }

    // ---------- 인증 ----------

    @Test
    @DisplayName("회원가입은 201, 같은 이메일/username 중복과 잘못된 이메일 형식은 400")
    void signupRules() throws Exception {
        signup("alice", "alice@test.com").andExpect(status().isCreated());
        signup("alice2", "alice@test.com").andExpect(status().isBadRequest());   // 이메일 중복
        signup("alice", "other@test.com").andExpect(status().isBadRequest());    // username 중복
        signup("bob", "not-an-email").andExpect(status().isBadRequest());        // 형식 오류
    }

    @Test
    @DisplayName("username은 영문·숫자·밑줄 2~20자, 비밀번호는 8~64자가 아니면 400")
    void signupFieldValidation() throws Exception {
        String[] badNames = {"a", "=HYPERLINK(1)", "has space", "a".repeat(21)};
        for (String name : badNames) {
            mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                            .content(json("username", name, "email", "x@test.com", "password", PW)))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(json("username", "alice", "email", "alice@test.com", "password", "short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("비밀번호는 8~64자여야 합니다."));
        assertThat(userRepository.count()).isZero();
    }

    @Test
    @DisplayName("로그인 실패는 틀린 비밀번호든 없는 이메일이든 똑같이 401")
    void loginFailureIsAlways401() throws Exception {
        signup("alice", "alice@test.com").andExpect(status().isCreated());

        login("alice@test.com", "wrong-password").andExpect(status().isUnauthorized());
        login("nobody@test.com", PW).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("토큰이 없거나 잘못되면 보호된 API는 403이 아니라 401을 돌려준다 (프론트의 refresh 재시도 조건)")
    void protectedApiReturns401WithoutValidToken() throws Exception {
        mvc.perform(get("/api/rooms")).andExpect(status().isUnauthorized());
        mvc.perform(bearer(get("/api/rooms"), "garbage")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Access Token으로는 API가 열리고, Refresh Token을 API 인증에 쓰면 401")
    void refreshTokenCannotAuthenticateApi() throws Exception {
        String[] t = register("alice");

        mvc.perform(bearer(get("/api/rooms"), t[0])).andExpect(status().isOk());
        mvc.perform(bearer(get("/api/rooms"), t[1])).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("refresh는 Refresh Token으로만 되고, 새로 받은 Access Token은 API에서 동작한다")
    void refreshFlow() throws Exception {
        String[] t = register("alice");

        // Access Token으로 재발급 시도 → 401
        mvc.perform(bearer(post("/api/auth/refresh"), t[0])).andExpect(status().isUnauthorized());
        // 깨진 토큰 → 401
        mvc.perform(bearer(post("/api/auth/refresh"), "garbage")).andExpect(status().isUnauthorized());

        // Refresh Token → 새 토큰 쌍
        JsonNode body = om.readTree(mvc.perform(bearer(post("/api/auth/refresh"), t[1]))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        mvc.perform(bearer(get("/api/rooms"), body.get("accessToken").asText())).andExpect(status().isOk());
    }

    private JsonNode refresh(String refreshToken, int expectedStatus) throws Exception {
        String res = mvc.perform(bearer(post("/api/auth/refresh"), refreshToken))
                .andExpect(status().is(expectedStatus)).andReturn().getResponse().getContentAsString();
        return res.isEmpty() ? null : om.readTree(res);
    }

    @Test
    @DisplayName("Refresh Token은 한 번만 쓸 수 있고(회전), 이미 쓴 토큰이 다시 오면 그 유저의 Refresh Token을 모두 폐기한다")
    void refreshTokenRotationAndReuseDetection() throws Exception {
        String[] t = register("alice");

        String rotated = refresh(t[1], 200).get("refreshToken").asText();
        assertThat(rotated).isNotEqualTo(t[1]);

        // 이미 쓴 토큰 재사용 → 401, 그리고 탈취 가능성이 있으므로 최신 토큰까지 폐기
        refresh(t[1], 401);
        refresh(rotated, 401);

        // 다시 로그인하면 정상
        JsonNode relogin = om.readTree(login("alice@test.com", PW).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        refresh(relogin.get("refreshToken").asText(), 200);
    }

    @Test
    @DisplayName("로그아웃하면 그 Refresh Token으로 재발급할 수 없고, 다른 기기의 토큰은 그대로 쓸 수 있다")
    void logoutRevokesRefreshToken() throws Exception {
        String[] device1 = register("alice");
        JsonNode device2 = om.readTree(login("alice@test.com", PW).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        mvc.perform(bearer(post("/api/auth/logout"), device1[1])).andExpect(status().isNoContent());
        refresh(device2.get("refreshToken").asText(), 200);
        refresh(device1[1], 401);

        // 토큰 없이 호출하거나 이미 폐기된 토큰이어도 로그아웃은 204
        mvc.perform(post("/api/auth/logout")).andExpect(status().isNoContent());
        mvc.perform(bearer(post("/api/auth/logout"), device1[1])).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("CORS는 app.cors.allowed-origins에 있는 출처만 허용한다 (WebSocket도 같은 목록 사용)")
    void corsAllowsConfiguredOriginsOnly() throws Exception {
        mvc.perform(options("/api/rooms")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mvc.perform(options("/api/rooms")
                        .header("Origin", "http://evil.example.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    // ---------- 방 단위 접근 제어 ----------

    @Test
    @DisplayName("방 멤버가 아니면 방 데이터 조회가 모두 403, 멤버는 200")
    void roomScopedReadsRequireMembership() throws Exception {
        String[] hostToken = register("host");
        String[] outsiderToken = register("outsider");
        Long roomId = newRoom(userOf("host"));

        List<String> urls = List.of(
                "/api/rooms/" + roomId + "/members",
                "/api/rooms/" + roomId + "/messages",
                "/api/rooms/" + roomId + "/tasks",
                "/api/rooms/" + roomId + "/contributions",
                "/api/rooms/" + roomId + "/health",
                "/api/rooms/" + roomId + "/contributions/export",
                "/api/rooms/" + roomId + "/activity?userIds=" + userOf("host").getId());

        for (String url : urls) {
            mvc.perform(bearer(get(url), outsiderToken[0]))
                    .andExpect(status().isForbidden());
            mvc.perform(bearer(get(url), hostToken[0]))
                    .andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("방 활동 집계는 이 방의 로그만, 이 방의 멤버만 보여 준다 (다른 방 활동·외부 유저 노출 없음)")
    void roomActivityIsScopedToRoomAndMembers() throws Exception {
        String[] hostToken = register("host");
        signupDirect("bob");
        signupDirect("outsider");
        User host = userOf("host");
        User bob = userOf("bob");
        User outsider = userOf("outsider");
        Long roomA = newRoom(host, bob);
        Long roomB = newRoom(outsider, bob);

        messageService.saveMessage(roomA, bob.getId(), "a1");
        messageService.saveMessage(roomB, bob.getId(), "b1");
        messageService.saveMessage(roomB, bob.getId(), "b2");
        messageService.saveMessage(roomB, outsider.getId(), "b3");
        waitUntil(() -> activityLogRepository.count() == 4, "MESSAGE_CREATED 로그 4건 기록");

        // 외부 유저 id를 섞어서 요청해도 방 멤버만 남고, bob의 집계는 roomA 기준 1건이다
        JsonNode body = om.readTree(mvc.perform(bearer(get("/api/rooms/" + roomA + "/activity?userIds="
                        + bob.getId() + "," + outsider.getId()), hostToken[0]))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(body.has(String.valueOf(outsider.getId()))).isFalse();
        assertThat(body.get(String.valueOf(bob.getId())).get("MESSAGE_CREATED").asLong()).isEqualTo(1);

        // userIds를 생략하면 방 멤버 전체
        JsonNode all = om.readTree(mvc.perform(bearer(get("/api/rooms/" + roomA + "/activity"), hostToken[0]))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(all.propertyNames()).containsExactlyInAnyOrder(
                String.valueOf(host.getId()), String.valueOf(bob.getId()));
    }

    private ResultActions joinWithCode(String token, String code) throws Exception {
        return mvc.perform(bearer(post("/api/rooms/join"), token)
                .contentType(MediaType.APPLICATION_JSON).content(json("inviteCode", code)));
    }

    private String inviteCodeOf(Long roomId) {
        return chatRoomRepository.findById(roomId).orElseThrow().getInviteCode();
    }

    @Test
    @DisplayName("방 참가는 초대 코드로만: 틀린 코드는 400, 맞는 코드면 참가, 이미 참가했으면 400")
    void joinRequiresInviteCode() throws Exception {
        String[] hostToken = register("host");
        String[] bobToken = register("bob");
        Long roomId = newRoom(userOf("host"));

        // 방 id만으로 참가하던 예전 경로는 없다
        mvc.perform(bearer(post("/api/rooms/" + roomId + "/join"), bobToken[0]))
                .andExpect(status().is4xxClientError());
        joinWithCode(bobToken[0], "WRONGCODE1").andExpect(status().isBadRequest());
        assertThat(chatRoomMemberRepository.existsByChatRoomIdAndUserId(roomId, userOf("bob").getId())).isFalse();

        // 소문자로 입력해도 참가된다
        joinWithCode(bobToken[0], inviteCodeOf(roomId).toLowerCase())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(roomId));
        assertThat(chatRoomMemberRepository.existsByChatRoomIdAndUserId(roomId, userOf("bob").getId())).isTrue();

        joinWithCode(bobToken[0], inviteCodeOf(roomId)).andExpect(status().isBadRequest());
        joinWithCode(hostToken[0], inviteCodeOf(roomId)).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("초대 코드 재발급은 방장만 가능하고, 재발급하면 이전 코드는 무효가 된다")
    void regenerateInviteCode() throws Exception {
        String[] hostToken = register("host");
        String[] bobToken = register("bob");
        String[] carolToken = register("carol");
        Long roomId = newRoom(userOf("host"), userOf("bob"));
        String oldCode = inviteCodeOf(roomId);

        mvc.perform(bearer(post("/api/rooms/" + roomId + "/invite-code"), bobToken[0]))
                .andExpect(status().isForbidden());
        mvc.perform(bearer(post("/api/rooms/" + roomId + "/invite-code"), carolToken[0]))
                .andExpect(status().isForbidden());

        String newCode = om.readTree(mvc.perform(bearer(post("/api/rooms/" + roomId + "/invite-code"), hostToken[0]))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("inviteCode").asText();
        assertThat(newCode).isNotEqualTo(oldCode).hasSize(10);

        joinWithCode(carolToken[0], oldCode).andExpect(status().isBadRequest());
        joinWithCode(carolToken[0], newCode).andExpect(status().isOk());
    }

    @Test
    @DisplayName("내 방 목록에는 초대 코드가 포함되고, 외부인은 방 데이터로 코드를 얻을 수 없다")
    void inviteCodeVisibleToMembersOnly() throws Exception {
        String[] hostToken = register("host");
        String[] outsiderToken = register("outsider");
        Long roomId = newRoom(userOf("host"));

        mvc.perform(bearer(get("/api/rooms"), hostToken[0]))
                .andExpect(jsonPath("$[0].inviteCode").value(inviteCodeOf(roomId)));
        mvc.perform(bearer(get("/api/rooms"), outsiderToken[0]))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("방 멤버가 아닌 사람은 Task 상태를 바꿀 수 없다")
    void outsiderCannotChangeTaskStatus() throws Exception {
        String[] outsiderToken = register("outsider");
        register("host");
        User host = userOf("host");
        Long roomId = newRoom(host);

        CreateTaskRequest req = new CreateTaskRequest();
        ReflectionTestUtils.setField(req, "title", "task");
        ReflectionTestUtils.setField(req, "roomId", roomId);
        ReflectionTestUtils.setField(req, "assigneeId", host.getId());
        TaskResponse task = taskService.createTask(req, host.getId());

        mvc.perform(bearer(patch("/api/tasks/" + task.getId() + "/status"), outsiderToken[0])
                        .contentType(MediaType.APPLICATION_JSON).content(json("status", "COMPLETED")))
                .andExpect(status().is4xxClientError());

        assertThat(taskRepository.findById(task.getId()).orElseThrow().getStatus().name())
                .isEqualTo("PENDING");
    }

    // ---------- 메시지 / 멘션 ----------

    @Test
    @DisplayName("cursor 기반 페이지네이션: 최신순으로 겹침·누락 없이 이어지고 마지막 페이지에서 hasNext가 false")
    void messageCursorPagination() {
        signupDirect("host");
        User host = userOf("host");
        Long roomId = newRoom(host);
        for (int i = 1; i <= 5; i++) messageService.saveMessage(roomId, host.getId(), "m" + i);

        Slice<ChatMessageResponse> p1 = messageService.getMessages(roomId, null, 2);
        assertThat(p1.getContent()).extracting(ChatMessageResponse::getContent).containsExactly("m5", "m4");
        assertThat(p1.hasNext()).isTrue();

        Long cursor1 = p1.getContent().get(1).getId();
        Slice<ChatMessageResponse> p2 = messageService.getMessages(roomId, cursor1, 2);
        assertThat(p2.getContent()).extracting(ChatMessageResponse::getContent).containsExactly("m3", "m2");
        assertThat(p2.hasNext()).isTrue();

        Long cursor2 = p2.getContent().get(1).getId();
        Slice<ChatMessageResponse> p3 = messageService.getMessages(roomId, cursor2, 2);
        assertThat(p3.getContent()).extracting(ChatMessageResponse::getContent).containsExactly("m1");
        assertThat(p3.hasNext()).isFalse();
    }

    @Test
    @DisplayName("빈 메시지와 1000자를 넘는 메시지는 저장하지 않는다 (DB 오류 대신 검증 예외)")
    void messageContentValidation() {
        signupDirect("host");
        User host = userOf("host");
        Long roomId = newRoom(host);

        for (String bad : new String[]{null, "", "   ", "x".repeat(Message.MAX_CONTENT_LENGTH + 1)}) {
            org.assertj.core.api.Assertions.assertThatThrownBy(
                            () -> messageService.saveMessage(roomId, host.getId(), bad))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        messageService.saveMessage(roomId, host.getId(), "x".repeat(Message.MAX_CONTENT_LENGTH));
        assertThat(messageRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("채팅 내역 size는 1~100으로 제한된다")
    void messagePageSizeIsClamped() throws Exception {
        String[] hostToken = register("host");
        User host = userOf("host");
        Long roomId = newRoom(host);
        for (int i = 0; i < 3; i++) messageService.saveMessage(roomId, host.getId(), "m" + i);

        assertThat(messageService.getMessages(roomId, null, 0).getContent()).hasSize(1);
        assertThat(messageService.getMessages(roomId, null, -5).getContent()).hasSize(1);
        mvc.perform(bearer(get("/api/rooms/" + roomId + "/messages?size=100000"), hostToken[0]))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    @DisplayName("멘션: 같은 사람 중복 멘션은 1회, 자기 자신·없는 사용자·방 멤버가 아닌 사용자는 제외")
    void mentionRules() {
        signupDirect("host");
        signupDirect("bob");
        signupDirect("outsider");
        User host = userOf("host");
        User bob = userOf("bob");
        Long roomId = newRoom(host, bob);

        // 메시지 저장과 함께 멘션도 처리된다
        messageService.saveMessage(roomId, host.getId(), "@bob @bob 확인 부탁 @host @ghost @outsider");

        assertThat(mentionRepository.findAll()).hasSize(1);
        assertThat(mentionRepository.findAll().get(0).getMentioned().getId()).isEqualTo(bob.getId());

        waitUntil(() -> activityLogRepository.countByRoomIdAndType(roomId, ActivityType.MENTION_RECEIVED) == 1,
                "MENTION_RECEIVED 로그 기록");
        assertThat(activityLogRepository.countByRoomIdAndType(roomId, ActivityType.MENTION_RECEIVED)).isEqualTo(1);
    }

    // ---------- CSV Export ----------

    @Test
    @DisplayName("CSV Export: 헤더·파일명·Content-Type이 맞고 멤버별 집계 행이 들어간다")
    void csvExport() throws Exception {
        String[] hostToken = register("host");
        User host = userOf("host");
        Long roomId = newRoom(host);
        messageService.saveMessage(roomId, host.getId(), "hello");
        waitUntil(() -> activityLogRepository.countByRoomIdAndType(roomId, ActivityType.MESSAGE_CREATED) == 1,
                "MESSAGE_CREATED 로그 기록");

        String csv = mvc.perform(bearer(get("/api/rooms/" + roomId + "/contributions/export"), hostToken[0]))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"room-" + roomId + "-contributions.csv\""))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);

        String[] lines = csv.split("\n");
        assertThat(lines[0]).isEqualTo(
                "userId,username,messageCount,mentionCount,taskCreatedCount,taskCompletedCount,avgCompletionMinutes");
        assertThat(csv).contains(host.getId() + ",host,1,");
    }

    /** 컨트롤러를 거치지 않고 사용자만 만든다. */
    private void signupDirect(String name) {
        try {
            signup(name, name + "@test.com").andExpect(status().isCreated());
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
