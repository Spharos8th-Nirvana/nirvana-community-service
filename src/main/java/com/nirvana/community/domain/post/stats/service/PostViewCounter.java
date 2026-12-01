package com.nirvana.community.domain.post.stats.service;

import java.time.Duration;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.nirvana.community.global.auth.Requester;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 글 조회수를 센다. 같은 사람이 같은 글을 15분 안에 다시 열면 세지 않는다. (COM-LIK-10, COM-LIK-11)
// Redis 접근은 이 클래스에만 둔다. "이 사람이 이 글을 봤다" 키를 만료시간과 함께 없을 때만 넣고(SET NX EX),
// 넣는 데 성공했을 때만 MySQL postsCount에 1을 더한다.
// 여기서 더한 값은 화면에 바로 보이지 않는다. 화면은 MongoDB를 읽고, 배치(PostViewCountSyncScheduler)가 5분마다
// MySQL에 모인 값을 MongoDB로 옮긴다. Redis에는 조회수를 두지 않고 "봤다"는 표시만 둔다.
// 조회수는 부가 기능이라 Redis나 MySQL이 실패해도 글 상세는 정상 응답해야 한다. 그래서 오류는 경고 로그만 남긴다.
// Redis가 꺼져 있으면 중복을 가릴 수 없으므로 조회수를 올리지 않는다.
@Slf4j
@Service
@RequiredArgsConstructor
public class PostViewCounter {

	// 같은 사람의 재조회를 세지 않는 시간. (COM-LIK-11)
	private static final Duration VIEW_DEDUP_TTL = Duration.ofMinutes(15);

	private static final String VIEW_KEY_PREFIX = "community:post-view:";
	private static final String GUEST = "GUEST";
	private static final String VIEWED = "1";

	private final StringRedisTemplate redisTemplate;
	private final PostViewCountWriter postViewCountWriter;

	// 처음 보는 사람이면 조회수를 1 올린다. 회원은 계정 종류·UUID, 비회원은 IP로 사람을 구분한다.
	// 트랜잭션 밖에서 부른다. 상세 조회의 읽기 트랜잭션과 섞이지 않게 PostService가 조회를 끝낸 뒤 부른다.
	public void countView(Long postId, UUID postUuid, @Nullable Requester requester, String clientIp) {
		String viewKey = viewKeyOf(postUuid, requester, clientIp);
		try {
			if (markViewed(viewKey)) {
				postViewCountWriter.increaseViewCount(postId);
			}
		} catch (RuntimeException e) {
			// Redis 연결 실패·시간 초과, DB 오류(트랜잭션 시작 실패 포함)를 모두 여기서 막아 상세 응답이 500이 되지 않게 한다.
			// Redis가 꺼져 있으면 상세 조회마다 실패하므로, 로그가 넘치지 않게 오류 전체(스택 트레이스) 대신 한 줄만 남긴다.
			log.warn("게시글 조회수 반영 실패, 이번 조회는 세지 않는다. postUuid={}, cause={}", postUuid, e.toString());
		}
	}

	// 키가 없을 때만 만료시간과 함께 넣는다. 넣었으면 만료시간 안의 첫 조회다.
	private boolean markViewed(String viewKey) {
		return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(viewKey, VIEWED, VIEW_DEDUP_TTL));
	}

	// 예: community:post-view:{postUuid}:USER:{accountUuid}, community:post-view:{postUuid}:GUEST:{ip}
	// 계정 종류가 다르면 UUID가 같아도 다른 사람으로 본다(Post.isWrittenBy와 같은 기준).
	private String viewKeyOf(UUID postUuid, @Nullable Requester requester, String clientIp) {
		String viewer = requester == null
			? GUEST + ":" + clientIp
			: requester.accountType() + ":" + requester.accountUuid();
		return VIEW_KEY_PREFIX + postUuid + ":" + viewer;
	}
}
