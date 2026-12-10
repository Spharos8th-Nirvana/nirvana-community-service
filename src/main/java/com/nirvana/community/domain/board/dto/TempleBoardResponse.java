package com.nirvana.community.domain.board.dto;

import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.entity.TempleBoard;

// 사용자용 사찰 탭 항목. 탭은 사찰 UUID + boardCode로 가리키므로 내부 id는 넣지 않는다. (COM-BRD-30, COM-BRD-34)
public record TempleBoardResponse(
	String boardCode,
	String name
) {

	public static TempleBoardResponse of(TempleBoard templeBoard, BoardType boardType) {
		return new TempleBoardResponse(boardType.getCode(), templeBoard.getName());
	}
}
