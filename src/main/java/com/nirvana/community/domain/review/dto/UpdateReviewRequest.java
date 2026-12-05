package com.nirvana.community.domain.review.dto;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.nirvana.community.domain.post.dto.UpdatePostRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 후기 수정 요청. 제목·본문·대표 이미지만 받고 예약·사찰·프로그램은 바꾸지 않는다. (COM-REV-04)
public record UpdateReviewRequest(

	@NotBlank(message = "제목을 입력해주세요.")
	@Size(max = 200, message = "제목은 200자 이내로 입력해주세요.")
	String title,

	@NotBlank(message = "본문을 입력해주세요.")
	String content,

	// 본문 이미지 중 하나만 고르고, 보내지 않으면 대표 이미지를 비운다. (COM-PST-32)
	@Nullable UUID thumbnailMediaUuid
) {

	// REVIEW 게시판은 카테고리를 쓰지 않아 categoryUuid는 null이다.
	public UpdatePostRequest toUpdatePostRequest() {
		return new UpdatePostRequest(title, content, null, thumbnailMediaUuid);
	}
}
