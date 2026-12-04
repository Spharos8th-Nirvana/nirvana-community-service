package com.nirvana.community.global.media;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

// 파일 하나를 붙일 수 있는지. reason은 미디어 서비스의 실패 코드(예: MEDIA_NOT_OWNED)이고 통과하면 null이다. (MED-GET-04)
public record MediaAttachability(
	UUID mediaUuid,
	boolean attachable,
	@Nullable String reason
) {
}
