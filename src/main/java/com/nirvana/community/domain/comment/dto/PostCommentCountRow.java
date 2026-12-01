package com.nirvana.community.domain.comment.dto;

// 글 하나의 삭제되지 않은 댓글 수. (COM-PST-21)
public record PostCommentCountRow(
	Long postId,
	long commentCount
) {
}
