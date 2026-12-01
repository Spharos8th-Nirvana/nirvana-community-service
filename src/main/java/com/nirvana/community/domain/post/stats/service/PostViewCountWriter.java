package com.nirvana.community.domain.post.stats.service;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.post.stats.dto.PostViewCountRow;
import com.nirvana.community.domain.post.stats.repository.PostCountRepository;

import lombok.RequiredArgsConstructor;

// 조회수를 MySQL postsCount에 더하고 빼는 쓰기 트랜잭션만 맡는다.
// 같은 클래스 안 호출에는 @Transactional이 걸리지 않아 클래스를 나눴다.
@Component
@RequiredArgsConstructor
public class PostViewCountWriter {

	private final PostCountRepository postCountRepository;

	// 글의 조회수를 1 올린다. 행이 없으면 만든다. (COM-LIK-10)
	@Transactional
	public void increaseViewCount(Long postId) {
		postCountRepository.increaseViewCount(postId);
	}

	// 한 묶음을 한 트랜잭션으로 뺀다. (COM-LIK-10)
	@Transactional
	public void decreaseViewCounts(List<PostViewCountRow> reflectedRows) {
		reflectedRows.forEach(row -> postCountRepository.decreaseViewCount(row.id(), row.viewCount()));
	}
}
