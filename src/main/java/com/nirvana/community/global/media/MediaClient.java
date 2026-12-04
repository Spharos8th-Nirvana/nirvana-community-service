package com.nirvana.community.global.media;

import java.util.List;
import java.util.UUID;

// 미디어 서비스 연동. 글에 붙이려는 파일이 그 사용자가 올리고 업로드가 끝난 파일인지 확인한다. (COM-INT-04, MED-GET-04)
public interface MediaClient {

	// 다건 조회: 파일마다 붙일 수 있는지 요청 순서대로 준다. 미디어 서비스가 응답하지 않으면 MEDIA_SERVICE_UNAVAILABLE.
	List<MediaAttachability> checkAttachability(UUID userUuid, List<UUID> mediaUuids);
}
