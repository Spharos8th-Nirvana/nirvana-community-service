package com.nirvana.community.domain.post.stats.service;

import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

import com.nirvana.community.domain.post.stats.dto.PostViewCountRow;
import com.nirvana.community.domain.post.stats.repository.PostCountRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// MySQL postsCount에 모인 조회수를 MongoDB postStats.viewCount로 옮긴다. (COM-LIK-10)
// MongoDB에 먼저 더하고 MySQL에서 뺀다. 중간에 죽으면 조회가 사라지는 대신 한 번 더 더해진다.
@Slf4j
@Service
@RequiredArgsConstructor
public class PostViewCountSyncService {

	// 한 번에 처리하는 행 수.
	private static final int CHUNK_SIZE = 200;

	private final PostCountRepository postCountRepository;
	private final PostStatsWriter postStatsWriter;
	private final PostViewCountWriter postViewCountWriter;

	// 실패한 행은 값이 남아 다음 실행에 다시 반영된다.
	public void syncViewCounts() {
		long lastId = 0L;
		int totalCount = 0;
		int reflectedCount = 0;
		List<PostViewCountRow> chunk = findChunk(lastId);
		while (!chunk.isEmpty()) {
			int reflectedInChunk = syncChunk(chunk);
			reflectedCount += reflectedInChunk;
			totalCount += chunk.size();
			if (reflectedInChunk == 0) {
				// 한 묶음이 모두 실패하면 MongoDB가 꺼진 것으로 보고 멈춘다.
				log.warn("조회수 반영 중단, 한 묶음이 모두 실패했다. 다음 실행에 다시 시도한다.");
				break;
			}
			lastId = chunk.getLast().id();
			chunk = findChunk(lastId);
		}
		if (totalCount > 0) {
			log.info("조회수 반영 완료. 대상 글 수={}, 반영={}, 실패={}", totalCount, reflectedCount,
				totalCount - reflectedCount);
		}
	}

	// 다건 조회: lastId 다음부터 조회수가 모인 행을 한 묶음 읽는다.
	private List<PostViewCountRow> findChunk(long lastId) {
		return postCountRepository.findPendingViewCounts(lastId, Limit.of(CHUNK_SIZE));
	}

	// 반영에 성공한 행만 MySQL에서 뺀다.
	private int syncChunk(List<PostViewCountRow> chunk) {
		List<PostViewCountRow> reflectedRows = chunk.stream()
			.filter(row -> postStatsWriter.increaseViewCount(row.postUuid(), row.viewCount()))
			.toList();
		if (!reflectedRows.isEmpty()) {
			postViewCountWriter.decreaseViewCounts(reflectedRows);
		}
		return reflectedRows.size();
	}
}
