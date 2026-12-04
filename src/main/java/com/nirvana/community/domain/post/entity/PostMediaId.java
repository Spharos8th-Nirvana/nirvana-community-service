package com.nirvana.community.domain.post.entity;

import java.io.Serializable;
import java.util.UUID;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

// postMedia의 복합 키(mediaUuid, postId). PostMedia의 @IdClass로 쓴다.
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class PostMediaId implements Serializable {

	private UUID mediaUuid;
	private Long postId;
}
