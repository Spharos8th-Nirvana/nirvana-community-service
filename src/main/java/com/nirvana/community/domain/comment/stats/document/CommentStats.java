package com.nirvana.community.domain.comment.stats.document;

import java.time.Instant;

import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.FieldType;
import org.springframework.data.mongodb.core.mapping.MongoId;

// 화면에 보여 주는 댓글 좋아요 수. 원장은 MySQL commentLikes이고 이 문서는 읽기용이다. (COM-LIK-03, COM-CMT-03)
// _id는 comments.uuid 36자 문자열이다(BSON 바이너리로 저장되지 않게).
@Document(collection = "commentStats")
public record CommentStats(
	@MongoId(FieldType.STRING) String commentUuid,
	long likeCount,
	Instant updatedAt
) {
}
