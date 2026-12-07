package com.nirvana.community.domain.author.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.author.dto.UserProfileUpdatedEvent;
import com.nirvana.community.domain.author.entity.UserNickname;
import com.nirvana.community.domain.author.repository.UserNicknameRepository;
import com.nirvana.community.global.kafka.ProcessedEventRecorder;

import lombok.RequiredArgsConstructor;

// 회원 닉네임 사본(userNicknames)을 갱신한다. 글·댓글의 authorName은 AuthorNameSyncScheduler가 맞춘다. (COM-INT-01)
@Service
@RequiredArgsConstructor
public class UserNicknameService {

	private final UserNicknameRepository userNicknameRepository;
	private final ProcessedEventRecorder processedEventRecorder;

	// 닉네임 변경을 반영한다. 처리 기록과 같은 트랜잭션이라 실패하면 둘 다 되돌아가 다시 받을 수 있다.
	@Transactional
	public NicknameChangeResult applyNicknameChange(UserProfileUpdatedEvent event) {
		if (!processedEventRecorder.recordFirstProcessing(event.eventId(), UserProfileUpdatedEvent.TYPE)) {
			return NicknameChangeResult.DUPLICATE;
		}
		return userNicknameRepository.findById(event.userUuid())
			.map(saved -> changeIfNewer(saved, event))
			.orElseGet(() -> create(event));
	}

	private NicknameChangeResult changeIfNewer(UserNickname saved, UserProfileUpdatedEvent event) {
		boolean changed = saved.changeNickname(event.nickname(), event.sourceVersion());
		return changed ? NicknameChangeResult.APPLIED : NicknameChangeResult.STALE;
	}

	private NicknameChangeResult create(UserProfileUpdatedEvent event) {
		userNicknameRepository.save(UserNickname.create(event.userUuid(), event.nickname(), event.sourceVersion()));
		return NicknameChangeResult.APPLIED;
	}
}
