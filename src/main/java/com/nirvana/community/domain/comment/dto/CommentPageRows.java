package com.nirvana.community.domain.comment.dto;

import java.util.List;
import java.util.stream.Stream;

import org.springframework.data.domain.Page;

import com.nirvana.community.domain.comment.entity.Comment;

// 댓글 목록 한 페이지의 원댓글과 그 답글(깊이 1, 2). (COM-CMT-03)
public record CommentPageRows(
	Page<Comment> roots,
	List<Comment> replies
) {

	// 원댓글과 답글을 모두 담은 목록. 좋아요 수·내 좋아요를 한 번에 읽을 때 쓴다.
	public List<Comment> allComments() {
		return Stream.concat(roots.getContent().stream(), replies.stream()).toList();
	}
}
