package com.nirvana.community.domain.like.dto;

// 글 하나의 켜진 좋아요 수. (COM-LIK-05)
public record PostLikeCountRow(
	Long postId,
	long likeCount
) {
}
