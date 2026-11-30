package com.nirvana.community.domain.post.stats.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 5분마다 MySQL postsCount에 모인 조회수를 MongoDB postStats로 옮긴다. 화면은 MongoDB를 읽는다. (COM-LIK-10)
// 주기는 community.view-count-sync.interval로 바꾼다.
@Slf4j
@Component
@RequiredArgsConstructor
public class PostViewCountSyncScheduler {

	private static final String SYNC_INTERVAL = "${community.view-count-sync.interval:PT5M}";

	private final PostViewCountSyncService postViewCountSyncService;

	@Scheduled(initialDelayString = SYNC_INTERVAL, fixedDelayString = SYNC_INTERVAL)
	public void syncViewCounts() {
		try {
			postViewCountSyncService.syncViewCounts();
		} catch (RuntimeException e) {
			// 남은 값은 MySQL에 그대로 있어 다음 실행에서 반영된다.
			log.warn("조회수 반영 배치 실패, 다음 실행에 다시 시도한다.", e);
		}
	}
}
