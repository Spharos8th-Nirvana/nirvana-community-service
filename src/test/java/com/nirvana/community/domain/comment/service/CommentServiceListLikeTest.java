package com.nirvana.community.domain.comment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.comment.dto.CommentPageRows;
import com.nirvana.community.domain.comment.dto.CommentResponse;
import com.nirvana.community.domain.comment.entity.Comment;
import com.nirvana.community.domain.comment.repository.CommentRepository;
import com.nirvana.community.domain.comment.stats.service.CommentStatsReader;
import com.nirvana.community.domain.like.service.CommentLikeService;
import com.nirvana.community.domain.post.stats.service.PostStatsWriter;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.author.AuthorNameProvider;
import com.nirvana.community.global.response.PageResponse;

// 댓글 목록의 likeCount·likedByMe가 한 페이지 단위로 한 번에 읽은 값으로 채워지는지 확인한다. (COM-CMT-03, COM-LIK-03)
@ExtendWith(MockitoExtension.class)
class CommentServiceListLikeTest {

	private static final Long POST_ID = 1L;
	private static final UUID POST_UUID = UUID.randomUUID();
	private static final PageRequest PAGE = PageRequest.of(0, 20);
	private static final Requester USER = new Requester(UUID.randomUUID(), AccountType.USER);

	@Mock
	private AuthorNameProvider authorNameProvider;
	@Mock
	private CommentWriter commentWriter;
	@Mock
	private CommentQueryService commentQueryService;
	@Mock
	private CommentRepository commentRepository;
	@Mock
	private PostStatsWriter postStatsWriter;
	@Mock
	private CommentStatsReader commentStatsReader;
	@Mock
	private CommentLikeService commentLikeService;

	@InjectMocks
	private CommentService commentService;

	private Comment root;
	private Comment reply;
	private Comment otherRoot;

	@BeforeEach
	void setUp() {
		Requester author = new Requester(UUID.randomUUID(), AccountType.USER);
		root = Comment.create(POST_ID, author, "작성자", "원댓글");
		ReflectionTestUtils.setField(root, "id", 1L);
		reply = root.reply(POST_ID, author, "작성자", "답글");
		ReflectionTestUtils.setField(reply, "id", 2L);
		otherRoot = Comment.create(POST_ID, author, "작성자", "다른 원댓글");
		ReflectionTestUtils.setField(otherRoot, "id", 3L);
	}

	@Test
	void 원댓글과_답글의_좋아요_수와_내_좋아요를_채우고_문서가_없는_댓글은_0이다() {
		given(commentQueryService.listCommentRows(POST_UUID, USER, PAGE)).willReturn(rows());
		given(commentStatsReader.findLikeCounts(anyCollection()))
			.willReturn(Map.of(root.getUuid(), 2L, reply.getUuid(), 1L));
		given(commentLikeService.findLikedCommentIds(anyCollection(), eq(USER))).willReturn(Set.of(2L));

		PageResponse<CommentResponse> page = commentService.list(POST_UUID, USER, PAGE);

		CommentResponse first = page.content().get(0);
		assertThat(first.likeCount()).isEqualTo(2);
		assertThat(first.likedByMe()).isFalse();
		assertThat(first.replies().get(0).likeCount()).isEqualTo(1);
		assertThat(first.replies().get(0).likedByMe()).isTrue();
		CommentResponse second = page.content().get(1);
		assertThat(second.likeCount()).isZero();
		assertThat(second.likedByMe()).isFalse();
	}

	@Test
	void 좋아요_수와_내_좋아요는_페이지의_모든_댓글로_한_번씩만_읽는다() {
		given(commentQueryService.listCommentRows(POST_UUID, USER, PAGE)).willReturn(rows());
		given(commentStatsReader.findLikeCounts(anyCollection())).willReturn(Map.of());
		given(commentLikeService.findLikedCommentIds(anyCollection(), eq(USER))).willReturn(Set.of());

		commentService.list(POST_UUID, USER, PAGE);

		verify(commentStatsReader, times(1))
			.findLikeCounts(List.of(root.getUuid(), otherRoot.getUuid(), reply.getUuid()));
		verify(commentLikeService, times(1)).findLikedCommentIds(List.of(1L, 3L, 2L), USER);
	}

	@Test
	void 비회원은_좋아요_수만_보이고_likedByMe는_false다() {
		given(commentQueryService.listCommentRows(POST_UUID, null, PAGE)).willReturn(rows());
		given(commentStatsReader.findLikeCounts(anyCollection())).willReturn(Map.of(root.getUuid(), 5L));
		given(commentLikeService.findLikedCommentIds(anyCollection(), isNull())).willReturn(Set.of());

		PageResponse<CommentResponse> page = commentService.list(POST_UUID, null, PAGE);

		assertThat(page.content().get(0).likeCount()).isEqualTo(5);
		assertThat(page.content()).allSatisfy(comment -> assertThat(comment.likedByMe()).isFalse());
	}

	private CommentPageRows rows() {
		return new CommentPageRows(new PageImpl<>(List.of(root, otherRoot), PAGE, 2), List.of(reply));
	}
}
