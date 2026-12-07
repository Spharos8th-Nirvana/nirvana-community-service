package com.nirvana.community.domain.author.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.nirvana.community.domain.author.entity.UserNickname;
import com.nirvana.community.domain.author.repository.UserNicknameRepository;
import com.nirvana.community.domain.comment.service.CommentWriter;
import com.nirvana.community.domain.post.service.PostWriter;

import lombok.extern.slf4j.Slf4j;

// 최근 바뀐 닉네임으로 회원이 쓴 글·댓글의 authorName을 맞춘다. 화면은 authorName을 읽는다. (COM-INT-01)
// 대소문자·악센트만 바뀐 닉네임도 반영하려고 같은 값인지 비교하지 않고 다시 쓴다(ai_ci 정렬은 둘을 같게 본다).
// 같은 회원을 여러 번 돌아도 결과는 같다. 앱이 lookback보다 오래 꺼져 있었으면 그 사이 변경은 빠진다.
// 한계: 마지막 닉네임 변경 후 lookback이 지나 새로 쓴 글·댓글은 작성 시 이름(TemporaryAuthorNameProvider)으로 남는다(작성 시 Member 조회는 범위 밖).
@Slf4j
@Component
public class AuthorNameSyncScheduler {

	private static final String SYNC_DELAY = "${community.author-name-sync.fixed-delay:PT1M}";

	private final UserNicknameRepository userNicknameRepository;
	private final PostWriter postWriter;
	private final CommentWriter commentWriter;
	private final Duration lookback;

	public AuthorNameSyncScheduler(UserNicknameRepository userNicknameRepository, PostWriter postWriter,
		CommentWriter commentWriter, @Value("${community.author-name-sync.lookback:PT1H}") Duration lookback) {
		this.userNicknameRepository = userNicknameRepository;
		this.postWriter = postWriter;
		this.commentWriter = commentWriter;
		this.lookback = lookback;
	}

	// 기본 1분마다 돈다. 실패하면 이번 실행만 멈추고 다음 실행에 다시 맞춘다.
	@Scheduled(initialDelayString = SYNC_DELAY, fixedDelayString = SYNC_DELAY)
	public void syncAuthorNames() {
		try {
			syncChangedSince(LocalDateTime.now().minus(lookback));
		} catch (RuntimeException e) {
			log.warn("작성자 이름 동기화 배치 실패, 다음 실행에 다시 시도한다. cause={}", e.getClass().getSimpleName());
		}
	}

	void syncChangedSince(LocalDateTime since) {
		List<UserNickname> changed = userNicknameRepository.findByUpdatedAtGreaterThanEqual(since);
		int posts = 0;
		int comments = 0;
		for (UserNickname userNickname : changed) {
			posts += postWriter.syncUserAuthorName(userNickname.getUserUuid(), userNickname.getNickname());
			comments += commentWriter.syncUserAuthorName(userNickname.getUserUuid(), userNickname.getNickname());
		}
		// 같은 회원을 lookback 동안 매번 다시 쓰므로 INFO로 남기지 않는다.
		log.debug("작성자 이름 동기화. users={}, posts={}, comments={}", changed.size(), posts, comments);
	}
}
