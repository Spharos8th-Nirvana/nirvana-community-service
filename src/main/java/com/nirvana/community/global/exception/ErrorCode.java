package com.nirvana.community.global.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

	VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "입력값을 확인해주세요."),
	INVALID_REQUEST(HttpStatus.BAD_REQUEST, "잘못된 요청입니다."),
	UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
	INVALID_INTERNAL_TOKEN(HttpStatus.UNAUTHORIZED, "게이트웨이를 거치지 않은 요청입니다."),
	FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),
	NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 주소를 찾을 수 없습니다."),
	METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "허용하지 않는 메서드입니다."),
	BOARD_NOT_FOUND(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다."),
	DUPLICATE_BOARD_CODE(HttpStatus.CONFLICT, "이미 있는 게시판 코드입니다."),
	CATEGORY_NOT_FOUND(HttpStatus.NOT_FOUND, "카테고리를 찾을 수 없습니다."),
	DUPLICATE_CATEGORY_NAME(HttpStatus.CONFLICT, "이 게시판에 이미 있는 카테고리 이름입니다."),
	TEMPLE_BOARD_NOT_FOUND(HttpStatus.NOT_FOUND, "사찰 게시판 탭을 찾을 수 없습니다."),
	TEMPLE_BOARD_ALREADY_EXISTS(HttpStatus.CONFLICT, "이 사찰에 이미 있는 게시판 탭입니다."),
	TEMPLE_BOARD_TYPE_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "사찰 게시판 탭으로 만들 수 없는 게시판 종류입니다."),
	TEMPLE_BOARD_HAS_POSTS(HttpStatus.CONFLICT, "글이 있는 사찰 게시판 탭은 삭제할 수 없습니다."),
	TEMPLE_BOARD_INACTIVE(HttpStatus.CONFLICT, "꺼진 사찰 게시판 탭에는 글을 쓸 수 없습니다."),
	REVIEW_BOARD_WRITE_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "리뷰 게시판에는 일반 글을 쓸 수 없습니다."),
	CATEGORY_REQUIRED(HttpStatus.BAD_REQUEST, "카테고리를 선택해주세요."),
	CATEGORY_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "카테고리를 쓰지 않는 게시판입니다."),
	INVALID_CATEGORY(HttpStatus.BAD_REQUEST, "이 게시판에서 고를 수 있는 카테고리가 아닙니다."),
	POST_NOT_FOUND(HttpStatus.NOT_FOUND, "게시글을 찾을 수 없습니다."),
	REVIEW_NOT_FOUND(HttpStatus.NOT_FOUND, "후기를 찾을 수 없습니다."),
	REVIEW_NOT_ELIGIBLE(HttpStatus.FORBIDDEN, "후기를 쓸 수 있는 예약이 아닙니다."),
	REVIEW_ALREADY_WRITTEN(HttpStatus.CONFLICT, "이 예약으로는 이미 후기를 썼습니다."),
	POST_NOT_LIKEABLE(HttpStatus.CONFLICT, "공개된 글에만 좋아요를 누르거나 취소할 수 있습니다."),
	LIKE_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "좋아요를 쓰지 않는 게시판입니다."),
	POST_ALREADY_DELETED(HttpStatus.CONFLICT, "삭제된 게시글은 바꿀 수 없습니다."),
	POST_NOT_DRAFT(HttpStatus.CONFLICT, "임시저장 글만 공개할 수 있습니다."),
	POST_CONTENT_EMPTY(HttpStatus.BAD_REQUEST, "본문에 내용을 입력해주세요. 허용하지 않는 태그와 이미지는 저장되지 않습니다."),
	IMAGE_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "이미지를 넣을 수 없는 게시판입니다."),
	POST_IMAGE_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST, "본문 이미지는 50개까지 넣을 수 있습니다."),
	INVALID_THUMBNAIL(HttpStatus.BAD_REQUEST, "대표 이미지는 본문에 넣은 이미지 중에서 골라주세요."),
	MEDIA_NOT_ATTACHABLE(HttpStatus.BAD_REQUEST, "글에 붙일 수 없는 이미지가 있습니다."),
	POST_IMAGES_CHANGED(HttpStatus.CONFLICT, "다른 수정과 겹쳐 저장하지 않았습니다. 글을 다시 불러와 수정해주세요."),
	POST_NOT_COMMENTABLE(HttpStatus.CONFLICT, "공개된 글에만 댓글을 쓸 수 있습니다."),
	COMMENT_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "댓글을 쓸 수 없는 게시판입니다."),
	INVALID_PARENT_COMMENT(HttpStatus.BAD_REQUEST, "답글을 달 수 있는 댓글이 아닙니다."),
	COMMENT_DEPTH_EXCEEDED(HttpStatus.BAD_REQUEST, "이 댓글에는 더 이상 답글을 달 수 없습니다."),
	COMMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "댓글을 찾을 수 없습니다."),
	COMMENT_ALREADY_DELETED(HttpStatus.CONFLICT, "삭제된 댓글은 바꿀 수 없습니다."),
	COMMENT_NOT_LIKEABLE(HttpStatus.CONFLICT, "삭제·숨김된 댓글에는 좋아요를 누르거나 취소할 수 없습니다."),
	MEDIA_SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "이미지를 확인하지 못해 저장하지 않았습니다. 잠시 후 다시 시도해주세요."),
	PIN_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "상단 고정을 쓰지 않는 게시판입니다."),
	POST_NOT_PINNABLE(HttpStatus.CONFLICT, "공개된 글만 상단에 고정할 수 있습니다."),
	PIN_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "이 게시판에 고정할 수 있는 글 수를 넘었습니다."),
	MEMBER_SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "운영자 권한을 확인하지 못해 처리하지 않았습니다. 잠시 후 다시 시도해주세요."),
	INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다.");

	private final HttpStatus status;
	private final String message;

	// 응답의 error.code는 상수 이름을 그대로 써서 UPPER_SNAKE_CASE를 보장한다.
	public String getCode() {
		return name();
	}
}
