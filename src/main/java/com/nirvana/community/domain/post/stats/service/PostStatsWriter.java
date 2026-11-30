package com.nirvana.community.domain.post.stats.service;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import com.nirvana.community.domain.post.stats.document.PostStats;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 게시글 집계 수를 MongoDB에 쓴다. 읽고 +1 해서 저장하지 않고 $inc로 바꿔 동시 요청에도 수가 유실되지 않게 한다.
// 원장은 MySQL이라 부르는 쪽은 MySQL 트랜잭션이 커밋된 뒤에 부른다. 이미 커밋된 좋아요·댓글은 되돌리지 않는다.
// 오류가 나면 경고 로그를 남긴다. 좋아요 수는 빈 값을 주어 0과 구분하고, 부르는 쪽이 MySQL에서 다시 세게 한다.
// (COM-LIK-01, COM-LIK-02, COM-LIK-05, COM-CMT-01, COM-CMT-05)
@Slf4j
@Service
@RequiredArgsConstructor
public class PostStatsWriter {

	private static final String ID = "_id";
	private static final String VIEW_COUNT = "viewCount";
	private static final String LIKE_COUNT = "likeCount";
	private static final String COMMENT_COUNT = "commentCount";
	private static final String UPDATED_AT = "updatedAt";
	private static final List<String> COUNT_FIELDS = List.of(VIEW_COUNT, LIKE_COUNT, COMMENT_COUNT);

	private final MongoTemplate mongoTemplate;

	// 좋아요 수를 1 올리고 올린 뒤의 값을 준다.
	public OptionalLong increaseLikeCount(UUID postUuid) {
		return toLikeCount(changeCount(postUuid, LIKE_COUNT, 1));
	}

	// 좋아요 수를 1 내리고 내린 뒤의 값을 준다.
	public OptionalLong decreaseLikeCount(UUID postUuid) {
		return toLikeCount(changeCount(postUuid, LIKE_COUNT, -1));
	}

	// 조회수 반영 배치가 쓴다. 실패하면 false라 부르는 쪽이 MySQL 값을 줄이지 않는다. (COM-LIK-10)
	public boolean increaseViewCount(UUID postUuid, long amount) {
		return changeCount(postUuid, VIEW_COUNT, amount).isPresent();
	}

	// 댓글 수를 1 올린다. 댓글·답글 작성이 커밋된 뒤 부른다. 실패해도 경고 로그만 남긴다. (COM-CMT-01, COM-CMT-02)
	public void increaseCommentCount(UUID postUuid) {
		changeCount(postUuid, COMMENT_COUNT, 1);
	}

	// 댓글 수를 1 내린다. 댓글 삭제로 상태가 실제로 바뀐 때만 커밋된 뒤 부른다. 실패해도 경고 로그만 남긴다. (COM-CMT-05)
	public void decreaseCommentCount(UUID postUuid) {
		changeCount(postUuid, COMMENT_COUNT, -1);
	}

	// 보정 배치가 쓴다. 덮어쓰지 않고 더해서, 보정 사이에 도착한 +1, -1을 지우지 않는다. (COM-LIK-05)
	public boolean addLikeCount(UUID postUuid, long difference) {
		return changeCount(postUuid, LIKE_COUNT, difference).isPresent();
	}

	// 보정 배치가 쓴다. 더하는 이유는 addLikeCount와 같다. (COM-PST-21)
	public boolean addCommentCount(UUID postUuid, long difference) {
		return changeCount(postUuid, COMMENT_COUNT, difference).isPresent();
	}

	// field 수에 delta를 더하고 바뀐 뒤의 문서를 준다. 문서가 없으면 나머지 수는 0으로 해서 만든다(upsert).
	// 올리기와 내리기 모두 조건 없이 더한다. "0보다 클 때만 내린다" 같은 조건을 두면 +1보다 -1이 먼저 도착했을 때
	// -1이 버려져 수가 1 남는다. 조건 없이 더하면 도착 순서가 바뀌어도 합이 같다. 그 사이 저장값이 잠깐 음수일 수 있다.
	private Optional<PostStats> changeCount(UUID postUuid, String field, long delta) {
		Query query = Query.query(Criteria.where(ID).is(postUuid.toString()));
		Update update = new Update().inc(field, delta).currentDate(UPDATED_AT);
		COUNT_FIELDS.stream()
			.filter(other -> !other.equals(field))
			.forEach(other -> update.setOnInsert(other, 0L));
		FindAndModifyOptions options = FindAndModifyOptions.options().returnNew(true).upsert(true);
		try {
			return Optional.ofNullable(mongoTemplate.findAndModify(query, update, options, PostStats.class));
		} catch (RuntimeException e) {
			// MongoDB 오류가 아닌 예외까지 막는다. 좋아요·댓글은 이미 MySQL에 저장됐으므로 응답이 500이 되지 않게 한다.
			log.warn("게시글 집계 수 반영 실패. postUuid={}, field={}, delta={}", postUuid, field, delta, e);
			return Optional.empty();
		}
	}

	// 저장값이 잠깐 음수일 수 있어 돌려줄 때는 0으로 올린다.
	private OptionalLong toLikeCount(Optional<PostStats> changed) {
		return changed.map(stats -> OptionalLong.of(Math.max(0L, stats.likeCount()))).orElseGet(OptionalLong::empty);
	}
}
