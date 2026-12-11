package com.nirvana.community.domain.board.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 어느 사찰의 탭인지는 경로의 templeUuid로 정한다. 지금은 NOTICE만 만들 수 있다. (COM-BRD-31)
public record CreateTempleBoardRequest(

	@NotBlank(message = "게시판 종류 코드를 입력해주세요.")
	String boardCode,

	@NotBlank(message = "탭 이름을 입력해주세요.")
	@Size(max = 50, message = "탭 이름은 50자 이내로 입력해주세요.")
	String name
) {
}
