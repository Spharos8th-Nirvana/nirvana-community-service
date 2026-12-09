package com.nirvana.community.domain.comment.stats.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import com.nirvana.community.domain.comment.stats.document.CommentStats;
import com.nirvana.community.domain.comment.stats.repository.CommentStatsRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 댓글 좋아요 수를 MongoDB에서 읽는다. 읽다가 오류가 나면 경고 로그를 남기고 빈 값을 줘 목록이 500이 되지 않게 한다. (COM-CMT-03)
@Slf4j
@Service
@RequiredArgsConstructor
public class CommentStatsReader {

	private final CommentStatsRepository commentStatsRepository;

	// 다건 조회: 댓글 여러 개의 좋아요 수를 한 번의 쿼리($in)로 읽는다. 댓글 목록에서 쓴다. 문서가 없는 댓글은 결과에 없다.
	public Map<UUID, Long> findLikeCounts(Collection<UUID> commentUuids) {
		if (commentUuids.isEmpty()) {
			return Map.of();
		}
		List<String> ids = commentUuids.stream().map(UUID::toString).distinct().toList();
		try {
			return commentStatsRepository.findAllById(ids).stream()
				.collect(Collectors.toMap(stats -> UUID.fromString(stats.commentUuid()),
					stats -> Math.max(0L, stats.likeCount())));
		} catch (DataAccessException e) {
			log.warn("댓글 좋아요 수 다건 조회 실패, 0으로 대신 준다. 댓글 수={}", ids.size(), e);
			return Map.of();
		}
	}
}
