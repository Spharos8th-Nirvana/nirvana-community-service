package com.nirvana.community.domain.review.dto;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import jakarta.validation.constraints.AssertTrue;

// 후기 목록의 조건(쿼리 파라미터). 둘 중 하나는 필수이고, 둘 다 주면 둘 다 맞는 후기만 준다. (COM-REV-06)
public record ReviewSearchRequest(
	@Nullable UUID templeUuid,
	@Nullable UUID programUuid
) {

	@AssertTrue(message = "templeUuid 또는 programUuid 중 하나는 보내주세요.")
	public boolean isTempleOrProgramSpecified() {
		return templeUuid != null || programUuid != null;
	}
}
