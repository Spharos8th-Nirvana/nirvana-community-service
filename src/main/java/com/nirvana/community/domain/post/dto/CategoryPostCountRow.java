package com.nirvana.community.domain.post.dto;

// 카테고리 하나의 공개 글 수. 관리용 카테고리 목록에서 쓴다. (COM-BRD-33)
public record CategoryPostCountRow(Long categoryId, long postCount) {
}
