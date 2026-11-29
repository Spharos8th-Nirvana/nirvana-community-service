package com.nirvana.community.domain.post.stats.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.post.stats.repository.PostCountRepository;

import lombok.RequiredArgsConstructor;

// 조회수를 MySQL postsCount에 더하는 쓰기 트랜잭션만 맡는다. 글 상세의 읽기 트랜잭션이 끝난 뒤 따로 부른다.
// 부르는 쪽 안의 메서드로 두면 같은 클래스 안 호출이라 @Transactional이 걸리지 않아(self-invocation) 클래스를 나눴다.
@Component
@RequiredArgsConstructor
public class PostViewCountWriter {

	private final PostCountRepository postCountRepository;

	// 글의 조회수를 1 올린다. 행이 없으면 만든다. (COM-LIK-10)
	@Transactional
	public void increaseViewCount(Long postId) {
		postCountRepository.increaseViewCount(postId);
	}
}
