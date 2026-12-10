package com.nirvana.community.domain.post.pin.service;

import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import com.nirvana.community.domain.post.pin.dto.PinPostRequest;
import com.nirvana.community.domain.post.pin.dto.PostPinResponse;
import com.nirvana.community.domain.post.pin.entity.PostPin;
import com.nirvana.community.global.auth.Requester;

import lombok.RequiredArgsConstructor;

// 상단 고정·해제를 조립한다. 트랜잭션은 PostPinWriter 안에서만 열린다.
@Service
@RequiredArgsConstructor
public class PostPinService {

	private final PostPinWriter postPinWriter;

	// 본문이 없거나 pinnedUntil이 없으면 계속 고정한다. (COM-PST-40)
	public PostPinResponse pin(Requester requester, UUID postUuid, @Nullable PinPostRequest request) {
		PostPin pin = postPinWriter.pin(postUuid, requester, request == null ? null : request.pinnedUntilInUtc());
		return PostPinResponse.of(postUuid, pin);
	}

	public void unpin(Requester requester, UUID postUuid) {
		postPinWriter.unpin(postUuid, requester);
	}
}
