package com.nirvana.community.domain.post.dto;

// 게시판 글 목록의 정렬 기준. 주지 않으면 LATEST다. (COM-PST-20, 이슈 #54)
public enum PostSort {

	// 공개 시각 최신순, 같으면 나중에 쓴 글 먼저.
	LATEST,

	// 켜져 있는 좋아요가 많은 글 먼저, 같으면 최신순. 취소한 좋아요는 세지 않는다.
	LIKES
}
