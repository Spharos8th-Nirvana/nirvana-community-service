package com.nirvana.community.domain.comment.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import com.nirvana.community.domain.comment.repository.CommentRepository;
import com.nirvana.community.domain.post.dto.PostDetailRow;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;

// 댓글 목록 원댓글 쿼리 선택: 회원은 내 원댓글 먼저인 쿼리, 비회원은 작성순 쿼리. 클라이언트 sort는 쓰지 않는다. (COM-CMT-03)
@ExtendWith(MockitoExtension.class)
class CommentQueryServiceListOrderTest {

	private static final Long POST_ID = 1L;
	private static final UUID POST_UUID = UUID.randomUUID();
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);
	private static final PageRequest CLIENT_PAGE = PageRequest.of(1, 20, Sort.by("content"));

	@Mock
	private CommentRepository commentRepository;
	@Mock
	private PostQueryService postQueryService;
	@Mock
	private Post post;

	@InjectMocks
	private CommentQueryService commentQueryService;

	@BeforeEach
	void setUp() {
		given(post.getId()).willReturn(POST_ID);
		given(post.isContentViewableBy(any())).willReturn(true);
		given(postQueryService.getVisiblePost(any(), any())).willReturn(new PostDetailRow(post, null, null));
	}

	@Test
	void 회원은_내_원댓글_먼저인_쿼리로_읽는다() {
		given(commentRepository.findRootsInListWrittenByFirst(anyLong(), any(), any(), any()))
			.willReturn(Page.empty());

		commentQueryService.listCommentRows(POST_UUID, USER, CLIENT_PAGE);

		then(commentRepository).should().findRootsInListWrittenByFirst(POST_ID, AccountType.USER,
			USER.accountUuid(), PageRequest.of(1, 20));
	}

	@Test
	void 비회원은_작성순_쿼리로_읽는다() {
		given(commentRepository.findRootsInList(anyLong(), any())).willReturn(Page.empty());

		commentQueryService.listCommentRows(POST_UUID, null, CLIENT_PAGE);

		then(commentRepository).should().findRootsInList(POST_ID,
			PageRequest.of(1, 20, Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"))));
	}
}
