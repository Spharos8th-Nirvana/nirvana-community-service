package com.nirvana.community.global.response;

// 항목별 오류 사유. field는 잘못된 입력칸 이름이고, 붙일 수 없는 이미지는 그 미디어 UUID다. (COM-NFR-09, COM-INT-04)
public record ErrorDetail(
	String field,
	String reason
) {
}
