package com.nirvana.community.domain.post.stats.dto;

import java.util.UUID;

// 조회수 반영 배치가 읽는 한 행. (COM-LIK-10)
public record PostViewCountRow(Long id, UUID postUuid, int viewCount) {
}
