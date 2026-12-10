package com.nirvana.community.domain.post.pin.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.nirvana.community.domain.post.pin.repository.PostPinRepository;

import lombok.RequiredArgsConstructor;

// 글 삭제 트랜잭션 안에서 그 글의 고정을 지운다. PostWriter가 부른다. (COM-PST-43)
@Component
@RequiredArgsConstructor
public class PostPinRemover {

	private final PostPinRepository postPinRepository;

	@Transactional(propagation = Propagation.MANDATORY)
	public void removeByPostId(Long postId) {
		postPinRepository.deleteByPostId(postId);
	}
}
