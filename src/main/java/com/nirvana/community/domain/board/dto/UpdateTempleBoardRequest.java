package com.nirvana.community.domain.board.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 탭 이름만 바꾼다. (COM-BRD-31)
public record UpdateTempleBoardRequest(

	@NotBlank(message = "탭 이름을 입력해주세요.")
	@Size(max = 50, message = "탭 이름은 50자 이내로 입력해주세요.")
	String name
) {
}
