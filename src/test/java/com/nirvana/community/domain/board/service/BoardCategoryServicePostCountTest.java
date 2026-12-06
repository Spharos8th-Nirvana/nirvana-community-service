package com.nirvana.community.domain.board.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.nirvana.community.domain.board.dto.AdminBoardCategoryResponse;
import com.nirvana.community.domain.board.dto.CreateBoardCategoryRequest;
import com.nirvana.community.domain.board.dto.UpdateBoardCategoryRequest;
import com.nirvana.community.domain.board.entity.BoardCategory;
import com.nirvana.community.domain.board.entity.BoardFeatures;
import com.nirvana.community.domain.board.entity.BoardType;
import com.nirvana.community.domain.board.repository.BoardCategoryRepository;
import com.nirvana.community.domain.board.repository.BoardTypeRepository;
import com.nirvana.community.domain.post.service.PostQueryService;
import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;

// 관리용 카테고리 응답의 게시글 수를 확인한다. Repository와 PostQueryService는 가짜다. (COM-BRD-33)
@ExtendWith(MockitoExtension.class)
class BoardCategoryServicePostCountTest {

	private static final Requester ADMIN = new Requester(UUID.randomUUID(), AccountType.ADMIN);
	private static final Long TYPE_ID = 1L;

	@Mock
	private BoardCategoryRepository boardCategoryRepository;
	@Mock
	private BoardTypeRepository boardTypeRepository;
	@Mock
	private PostQueryService postQueryService;
	@InjectMocks
	private BoardCategoryService boardCategoryService;

	@Test
	void 목록은_보관된_카테고리까지_한_번에_세고_글이_없으면_0() {
		BoardCategory active = savedCategory(10L, "후기");
		BoardCategory archived = savedCategory(20L, "옛 공지");
		archived.archive(ADMIN.accountUuid());
		BoardCategory empty = savedCategory(30L, "질문");
		given(boardTypeRepository.findByCode("COMMUNITY")).willReturn(Optional.of(savedBoardType()));
		given(boardCategoryRepository.findAllByTypeIdOrderBySortOrderAscIdAsc(TYPE_ID))
			.willReturn(List.of(active, archived, empty));
		given(postQueryService.countVisiblePostsByCategoryIds(List.of(10L, 20L, 30L)))
			.willReturn(Map.of(10L, 3L, 20L, 2L));

		List<AdminBoardCategoryResponse> responses = boardCategoryService.getAllCategories("COMMUNITY");

		assertThat(responses).extracting(AdminBoardCategoryResponse::postCount).containsExactly(3L, 2L, 0L);
		assertThat(responses).extracting(AdminBoardCategoryResponse::active).containsExactly(true, false, true);
		verify(postQueryService, times(1)).countVisiblePostsByCategoryIds(anyCollection());
	}

	@Test
	void 등록_응답의_게시글_수는_0이고_글을_세지_않는다() {
		given(boardTypeRepository.findByCode("COMMUNITY")).willReturn(Optional.of(savedBoardType()));

		AdminBoardCategoryResponse response = boardCategoryService.create(
			ADMIN, "COMMUNITY", new CreateBoardCategoryRequest("후기", 1));

		assertThat(response.postCount()).isZero();
		verifyNoInteractions(postQueryService);
	}

	@Test
	void 수정_응답에는_그_카테고리의_게시글_수를_준다() {
		BoardCategory category = savedCategory(10L, "후기");
		given(boardCategoryRepository.findByUuid(category.getUuid())).willReturn(Optional.of(category));
		given(postQueryService.countVisiblePostsByCategoryIds(List.of(10L))).willReturn(Map.of(10L, 5L));

		AdminBoardCategoryResponse response = boardCategoryService.update(
			ADMIN, category.getUuid(), new UpdateBoardCategoryRequest("방문 후기", 2));

		assertThat(response.postCount()).isEqualTo(5L);
		assertThat(response.name()).isEqualTo("방문 후기");
	}

	@Test
	void 수정한_카테고리에_글이_없으면_0() {
		BoardCategory category = savedCategory(10L, "후기");
		given(boardCategoryRepository.findByUuid(category.getUuid())).willReturn(Optional.of(category));
		given(postQueryService.countVisiblePostsByCategoryIds(List.of(10L))).willReturn(Map.of());

		AdminBoardCategoryResponse response = boardCategoryService.update(
			ADMIN, category.getUuid(), new UpdateBoardCategoryRequest("후기", 1));

		assertThat(response.postCount()).isZero();
	}

	private BoardCategory savedCategory(Long id, String name) {
		BoardCategory category = BoardCategory.create(TYPE_ID, name, 1, UUID.randomUUID());
		ReflectionTestUtils.setField(category, "id", id);
		return category;
	}

	private BoardType savedBoardType() {
		BoardType boardType = BoardType.create("COMMUNITY", "자유게시판",
			new BoardFeatures(false, true, true, true, false, true, false, 5), UUID.randomUUID());
		ReflectionTestUtils.setField(boardType, "id", TYPE_ID);
		return boardType;
	}
}
