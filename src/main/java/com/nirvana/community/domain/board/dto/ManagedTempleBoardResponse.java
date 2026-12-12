package com.nirvana.community.domain.board.dto;

import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.entity.TempleBoard;

// 관리용 사찰 탭 항목. 꺼둔 탭도 다시 켜거나 고칠 수 있게 active를 함께 준다. (COM-BRD-33)
public record ManagedTempleBoardResponse(
	String boardCode,
	String name,
	boolean active
) {

	public static ManagedTempleBoardResponse of(TempleBoard templeBoard, BoardType boardType) {
		return new ManagedTempleBoardResponse(boardType.getCode(), templeBoard.getName(), templeBoard.isActive());
	}
}
