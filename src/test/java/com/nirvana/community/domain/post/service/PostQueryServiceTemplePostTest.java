package com.nirvana.community.domain.post.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.board.entity.BoardFeatures;
import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.entity.TempleBoard;
import com.nirvana.community.domain.board.service.BoardPermissionChecker;
import com.nirvana.community.domain.board.service.BoardReader;
import com.nirvana.community.domain.post.dto.PostSort;
import com.nirvana.community.domain.post.entity.Post;
import com.nirvana.community.domain.post.entity.PostStatus;
import com.nirvana.community.domain.post.repository.PostMediaRepository;
import com.nirvana.community.domain.post.repository.PostRepository;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 사찰 탭 목록·상세가 열린 탭에서만 보이고, 플랫폼 목록은 templeBoardId 없이 조회하는지 확인한다. (COM-PST-20, COM-BRD-30)
@ExtendWith(MockitoExtension.class)
class PostQueryServiceTemplePostTest {

	private static final UUID TEMPLE_UUID = UUID.randomUUID();
	private static final Long NOTICE_ID = 2L;
	private static final Long TEMPLE_BOARD_ID = 10L;
	private static final Requester OPERATOR = new Requester(UUID.randomUUID(), AccountType.OPERATOR);
	private static final PageRequest FIRST_PAGE = PageRequest.of(0, 10);

	@Mock
	private PostRepository postRepository;
	@Mock
	private PostMediaRepository postMediaRepository;
	@Mock
	private BoardReader boardReader;
	@Mock
	private BoardPermissionChecker boardPermissionChecker;
	@InjectMocks
	private PostQueryService postQueryService;

	@Test
	void 플랫폼_목록은_templeBoardId_없이_조회한다() {
		given(boardReader.getActiveBoardType("NOTICE")).willReturn(board());
		given(postRepository.findVisibleSummaries(eq(NOTICE_ID), isNull(), isNull(), isNull(), any()))
			.willReturn(Page.empty());

		postQueryService.listVisiblePosts("NOTICE", null, null, null, PostSort.LATEST, FIRST_PAGE);

		verify(postRepository).findVisibleSummaries(eq(NOTICE_ID), isNull(), isNull(), isNull(), any());
	}

	@Test
	void 사찰_탭_목록은_그_탭의_id로_조회한다() {
		BoardType notice = board();
		given(boardReader.getActiveBoardType("NOTICE")).willReturn(notice);
		given(boardReader.getOpenTempleBoard(TEMPLE_UUID, notice)).willReturn(tab(notice));
		given(postRepository.findVisibleSummariesOrderByLikes(eq(NOTICE_ID), eq(TEMPLE_BOARD_ID), isNull(), isNull(),
			any())).willReturn(Page.empty());

		postQueryService.listVisibleTemplePosts(TEMPLE_UUID, "NOTICE", null, null, null, PostSort.LIKES, FIRST_PAGE);

		verify(postRepository).findVisibleSummariesOrderByLikes(eq(NOTICE_ID), eq(TEMPLE_BOARD_ID), isNull(),
			isNull(), any());
	}

	@Test
	void 꺼지거나_삭제된_탭의_목록은_404() {
		BoardType notice = board();
		given(boardReader.getActiveBoardType("NOTICE")).willReturn(notice);
		willThrow(new BusinessException(ErrorCode.TEMPLE_BOARD_NOT_FOUND))
			.given(boardReader).getOpenTempleBoard(TEMPLE_UUID, notice);

		assertThatThrownBy(() -> postQueryService.listVisibleTemplePosts(TEMPLE_UUID, "NOTICE", null, null, null,
			PostSort.LATEST, FIRST_PAGE))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.TEMPLE_BOARD_NOT_FOUND);
		verifyNoInteractions(postRepository);
	}

	@Test
	void 꺼진_탭의_글_상세는_404() {
		Post post = templePost();
		given(postRepository.findByUuid(post.getUuid())).willReturn(Optional.of(post));
		given(boardReader.getActiveBoardTypeById(NOTICE_ID)).willReturn(board());
		willThrow(new BusinessException(ErrorCode.TEMPLE_BOARD_NOT_FOUND))
			.given(boardReader).getOpenTempleBoardById(TEMPLE_BOARD_ID);

		assertThatThrownBy(() -> postQueryService.getVisiblePost(post.getUuid(), null))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.TEMPLE_BOARD_NOT_FOUND);
	}

	@Test
	void 사찰_글이면_사찰_UUID를_플랫폼_글이면_null을_준다() {
		Post templePost = templePost();
		Post platformPost = Post.create(NOTICE_ID, null, OPERATOR, "운영자", "글", "<p>글</p>", null, null,
			LocalDateTime.now());
		given(postRepository.findByUuid(templePost.getUuid())).willReturn(Optional.of(templePost));
		given(postRepository.findByUuid(platformPost.getUuid())).willReturn(Optional.of(platformPost));
		given(boardReader.getTempleBoardById(TEMPLE_BOARD_ID)).willReturn(tab(board()));

		assertThat(postQueryService.findTempleUuidOf(templePost.getUuid(), OPERATOR)).isEqualTo(TEMPLE_UUID);
		assertThat(postQueryService.findTempleUuidOf(platformPost.getUuid(), OPERATOR)).isNull();
	}

	private static Post templePost() {
		return Post.createInTempleBoard(NOTICE_ID, TEMPLE_BOARD_ID, null, OPERATOR, "사찰 운영자", "공지", "<p>글</p>",
			null, null, PostStatus.PUBLISHED, LocalDateTime.now());
	}

	private static TempleBoard tab(BoardType notice) {
		TempleBoard tab = TempleBoard.create(notice, TEMPLE_UUID, "해인사 소식", OPERATOR.accountUuid());
		ReflectionTestUtils.setField(tab, "id", TEMPLE_BOARD_ID);
		return tab;
	}

	private static BoardType board() {
		BoardType boardType = BoardType.create(BoardType.NOTICE_CODE, "공지사항",
			new BoardFeatures(false, false, true, true, false, false, false, 0), UUID.randomUUID());
		ReflectionTestUtils.setField(boardType, "id", NOTICE_ID);
		return boardType;
	}
}
