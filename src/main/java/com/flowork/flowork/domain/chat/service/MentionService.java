package com.flowork.flowork.domain.chat.service;

import com.flowork.flowork.domain.activity.entity.ActivityType;
import com.flowork.flowork.domain.activity.event.ActivityLogEvent;
import com.flowork.flowork.domain.chat.repository.ChatRoomMemberRepository;
import com.flowork.flowork.domain.chat.repository.MentionRepository;
import com.flowork.flowork.domain.chat.entity.Mention;
import com.flowork.flowork.domain.chat.entity.Message;
import com.flowork.flowork.domain.chat.event.MentionNotificationEvent;
import com.flowork.flowork.domain.user.entity.User;
import com.flowork.flowork.domain.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class MentionService {
    private final MentionRepository mentionRepository;
    private final UserRepository userRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final ApplicationEventPublisher eventPublisher;

    private static final Pattern MENTION_PATTERN = Pattern.compile("@(\\w+)");

    /**
     * 메시지 저장과 같은 트랜잭션에서 호출 - @username 파싱 => mention 저장 => 알림·activityLog 이벤트 발행.
     * 알림 전송과 로그 기록은 커밋 이후에 실행되므로, 메시지 저장이 롤백되면 둘 다 나가지 않는다.
     */
    @Transactional
    public void processMentions(Message message, User mentioner){
        List<String> usernames = parseMentionUsernames(message.getContent());
        if(usernames.isEmpty()) return;
        Long roomId = message.getChatRoom().getId();
        Set<Long> memberIds = new HashSet<>(chatRoomMemberRepository.findUserIdsByChatRoomId(roomId));
        List<Mention> mentions = new ArrayList<>();
        // 멘션된 유저를 한 번에 조회한다 (유저 수만큼 쿼리하지 않음)
        for(User mentioned : userRepository.findByUsernameIn(usernames)){
            //자기 자신 멘션 무시
            if(mentioned.getId().equals(mentioner.getId())) continue;
            //방 멤버가 아닌 사용자는 알림·기여 집계 대상에서 제외
            if(!memberIds.contains(mentioned.getId())) continue;
            mentions.add(Mention.builder()
                    .message(message)
                    .mentioner(mentioner)
                    .mentioned(mentioned)
                    .build());
            //개인 알림 채널(/topic/user.{mentionedId}) 전송은 커밋 후
            eventPublisher.publishEvent(new MentionNotificationEvent(
                    mentioned.getId(), buildNotification(mentioner.getUsername(), message)));
            //Activity Log 비동기 기록 (커밋 후)
            eventPublisher.publishEvent(
                    new ActivityLogEvent(mentioned.getId(), roomId, ActivityType.MENTION_RECEIVED, message.getId()));
        }
        if(!mentions.isEmpty()){
            mentionRepository.saveAll(mentions);
        }
    }

    private List<String> parseMentionUsernames(String content) {
        //같은 사람을 한 메시지에서 여러 번 멘션해도 1회만 센다 (멘션 도배로 기여가 부풀려지는 것 방지)
        Set<String> usernames = new LinkedHashSet<>();
        Matcher matcher = MENTION_PATTERN.matcher(content);
        while(matcher.find()){
            usernames.add(matcher.group(1));
        }
        return new ArrayList<>(usernames);
    }
    private String buildNotification(String mentionerUsername, Message message){
        return String.format("%s님이 채팅방에서 당신을 멘션했습니다 : %s",
                mentionerUsername,message.getContent());
    }


}
