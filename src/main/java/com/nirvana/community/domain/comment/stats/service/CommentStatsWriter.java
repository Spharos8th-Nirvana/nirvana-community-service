package com.nirvana.community.domain.comment.stats.service;

import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import com.nirvana.community.domain.comment.stats.document.CommentStats;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 댓글 좋아요 수를 MongoDB에 $inc로 바꾼다. 실패하면 경고 로그만 남기고 빈 값을 줘 부르는 쪽이 원장에서 세게 한다. (COM-LIK-03, COM-LIK-05)
@Slf4j
@Service
@RequiredArgsConstructor
public class CommentStatsWriter {

	private static final String ID = "_id";
	private static final String LIKE_COUNT = "likeCount";
	private static final String UPDATED_AT = "updatedAt";

	private final MongoTemplate mongoTemplate;

	// 좋아요 수를 1 올리고 올린 뒤의 값을 준다.
	public OptionalLong increaseLikeCount(UUID commentUuid) {
		return toLikeCount(changeLikeCount(commentUuid, 1));
	}

	// 좋아요 수를 1 내리고 내린 뒤의 값을 준다.
	public OptionalLong decreaseLikeCount(UUID commentUuid) {
		return toLikeCount(changeLikeCount(commentUuid, -1));
	}

	// 보정 배치가 쓴다. 덮어쓰지 않고 더해서, 보정 사이에 도착한 +1, -1을 지우지 않는다. (COM-LIK-05)
	public boolean addLikeCount(UUID commentUuid, long difference) {
		return changeLikeCount(commentUuid, difference).isPresent();
	}

	// 조건 없이 더해 +1, -1의 도착 순서가 바뀌어도 합이 같게 한다. 문서가 없으면 만든다(upsert).
	private Optional<CommentStats> changeLikeCount(UUID commentUuid, long delta) {
		Query query = Query.query(Criteria.where(ID).is(commentUuid.toString()));
		Update update = new Update().inc(LIKE_COUNT, delta).currentDate(UPDATED_AT);
		FindAndModifyOptions options = FindAndModifyOptions.options().returnNew(true).upsert(true);
		try {
			return Optional.ofNullable(mongoTemplate.findAndModify(query, update, options, CommentStats.class));
		} catch (RuntimeException e) {
			// 좋아요는 이미 MySQL에 커밋됐으므로 응답이 500이 되지 않게 막는다.
			log.warn("댓글 좋아요 수 반영 실패. commentUuid={}, delta={}", commentUuid, delta, e);
			return Optional.empty();
		}
	}

	// 저장값이 잠깐 음수일 수 있어 돌려줄 때는 0으로 올린다.
	private OptionalLong toLikeCount(Optional<CommentStats> changed) {
		return changed.map(stats -> OptionalLong.of(Math.max(0L, stats.likeCount()))).orElseGet(OptionalLong::empty);
	}
}
