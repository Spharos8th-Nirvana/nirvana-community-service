package com.nirvana.community.domain.author.consumer;

import java.util.Optional;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.nirvana.community.domain.author.dto.UserProfileUpdatedEvent;
import com.nirvana.community.domain.author.service.NicknameChangeResult;
import com.nirvana.community.domain.author.service.UserNicknameService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// Member의 닉네임 변경 이벤트를 받는다. 전환 기간이라 새 토픽(봉투)과 옛 토픽(평면)을 함께 구독한다. (COM-INT-01)
// 실패 처리(재시도, DLT)는 KafkaConsumerConfig가 맡는다. 로그에 payload를 남기지 않는다.
@Slf4j
@Component
@RequiredArgsConstructor
public class UserProfileUpdatedListener {

	private final UserProfileUpdatedParser userProfileUpdatedParser;
	private final UserNicknameService userNicknameService;

	@KafkaListener(
		groupId = "${community.author-nickname.group-id:community-author-nickname}",
		topics = {"${community.author-nickname.topic:nirvana.member.user-profile-updated}",
			"${community.author-nickname.legacy-topic:nirvana.member.profile-updated}"},
		autoStartup = "${community.author-nickname.listener-enabled:true}")
	public void onMessage(ConsumerRecord<String, String> record) {
		Optional<UserProfileUpdatedEvent> event = userProfileUpdatedParser.parse(record.key(), record.value());
		if (event.isEmpty()) {
			log.info("UserProfileUpdated가 아니라 건너뛴다. topic={}, partition={}, offset={}",
				record.topic(), record.partition(), record.offset());
			return;
		}
		NicknameChangeResult result = userNicknameService.applyNicknameChange(event.get());
		log.info("닉네임 변경 이벤트 처리. eventId={}, eventType={}, topic={}, partition={}, offset={}, result={}",
			event.get().eventId(), UserProfileUpdatedEvent.TYPE, record.topic(), record.partition(), record.offset(),
			result);
	}
}
