package com.nirvana.community.domain.post.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.entity.BaseTimeEntity;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 게시글 루트. 게시판·카테고리·사찰 탭은 id로만 가리키고 연관관계는 매핑하지 않는다.
// createdAt, updatedAt은 BaseTimeEntity가 채운다.
// @DynamicUpdate: 바뀐 컬럼만 UPDATE한다. 수정과 삭제·숨김이 동시에 와도 서로의 값(deleted, hidden)을 덮어쓰지 않는다.
@Getter
@Entity
@DynamicUpdate
@Table(name = "posts")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Post extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	// 밖에 보여 주는 식별자. 응답과 주소에는 id 대신 이 값을 쓴다. (COM-NFR-01)
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID uuid;

	@Column(nullable = false, updatable = false)
	private Long typeId;

	// 카테고리를 쓰지 않는 게시판의 글은 NULL이다. (COM-PST-02)
	private Long categoryId;

	// 사찰 탭 글이면 그 탭의 id, 플랫폼 글이면 NULL이다. (COM-PST-03)
	@Column(updatable = false)
	private Long templeBoardId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private AccountType authorType;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID authorUuid;

	// 작성 당시 표시 이름. 이름 변경 이벤트로 갱신될 수 있다. (COM-INT-01)
	@Column(nullable = false, length = 100)
	private String authorName;

	@Column(nullable = false, length = 200)
	private String title;

	@Column(nullable = false, columnDefinition = "MEDIUMTEXT")
	private String content;

	// 대표 이미지. 본문 이미지 중 하나이고, 지정하지 않으면 NULL이다. (COM-PST-32)
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(length = 36)
	private UUID thumbnailMediaUuid;

	// 대표 이미지 주소. 본문 img src 그대로이고 thumbnailMediaUuid와 항상 짝이다. (COM-PST-21, COM-PST-32)
	@Column(length = 500)
	private String thumbnailUrl;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private PostStatus status;

	// 공개된 시각. 목록 정렬과 화면의 작성 일시 기준이다. 임시저장 글은 NULL이다. (COM-PST-14)
	private LocalDateTime scheduledAt;

	@Column(nullable = false)
	private boolean hidden;

	private LocalDateTime hiddenAt;

	@Column(nullable = false)
	private boolean deleted;

	// 마지막으로 수정한 사람의 구분. 새 글은 NULL이다. (COM-PST-08)
	@Enumerated(EnumType.STRING)
	private AccountType updateByType;

	private Post(Long typeId, @Nullable Long templeBoardId, @Nullable Long categoryId, Requester author, String authorName, String title,
		String content, @Nullable UUID thumbnailMediaUuid, @Nullable String thumbnailUrl, PostStatus status,
		@Nullable LocalDateTime publishedAt) {
		this.uuid = UUID.randomUUID();
		this.typeId = typeId;
		this.templeBoardId = templeBoardId;
		this.categoryId = categoryId;
		this.authorType = author.accountType();
		this.authorUuid = author.accountUuid();
		this.authorName = authorName;
		this.title = title;
		this.content = content;
		this.thumbnailMediaUuid = thumbnailMediaUuid;
		this.thumbnailUrl = thumbnailUrl;
		this.status = status;
		this.scheduledAt = publishedAt;
		this.hidden = false;
		this.deleted = false;
	}

	// 바로 공개되는 플랫폼 글을 만든다. 작성자는 요청자다. (COM-PST-01, COM-BRD-02)
	public static Post create(Long typeId, @Nullable Long categoryId, Requester author, String authorName,
		String title, String content, @Nullable UUID thumbnailMediaUuid, @Nullable String thumbnailUrl,
		LocalDateTime publishedAt) {
		return new Post(typeId, null, categoryId, author, authorName, title, content, thumbnailMediaUuid, thumbnailUrl,
			PostStatus.PUBLISHED, publishedAt);
	}

	// 임시저장 글을 만든다. 아직 공개되지 않아 공개 시각(scheduledAt)은 비워 둔다. 작성자 본인만 본다. (COM-PST-05, 4.5)
	public static Post createDraft(Long typeId, @Nullable Long categoryId, Requester author, String authorName,
		String title, String content, @Nullable UUID thumbnailMediaUuid, @Nullable String thumbnailUrl) {
		return new Post(typeId, null, categoryId, author, authorName, title, content, thumbnailMediaUuid, thumbnailUrl,
			PostStatus.DRAFT, null);
	}

	// 사찰 탭 글을 만든다. 임시저장이면 공개 시각을 비운다. (COM-PST-03, COM-PST-05)
	public static Post createInTempleBoard(Long typeId, Long templeBoardId, @Nullable Long categoryId,
		Requester author, String authorName, String title, String content, @Nullable UUID thumbnailMediaUuid,
		@Nullable String thumbnailUrl, PostStatus status, LocalDateTime now) {
		LocalDateTime publishedAt = status == PostStatus.DRAFT ? null : now;
		return new Post(typeId, templeBoardId, categoryId, author, authorName, title, content, thumbnailMediaUuid,
			thumbnailUrl, status, publishedAt);
	}

	// 수정·공개할 수 있는 요청자인지 확인한다. 플랫폼 글은 작성자 본인만(COM-BRD-04), 삭제된 글은 불가(COM-PST-15).
	// 사찰 글은 noticeManage로 판단(사용자 결정 12/10, COM-BRD-03): 여기선 OPERATOR·ADMIN인지만 보고 noticeManage는 PostService가 먼저 확인한다.
	public void validateUpdatableBy(Requester editor) {
		if (isTemplePost() ? !isTempleManagerType(editor) : !isWrittenBy(editor)) {
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}
		if (deleted) {
			throw new BusinessException(ErrorCode.POST_ALREADY_DELETED);
		}
	}

	// 제목·본문·카테고리·대표 이미지를 바꾸고 수정한 사람의 구분을 남긴다. 수정 시각은 Auditing이 갱신한다. (COM-PST-08)
	// 본문은 정제한 HTML, categoryId는 게시판 규칙으로 확인한 값이어야 한다(COM-PST-02, COM-PST-04).
	public void update(Requester editor, String title, String content, @Nullable Long categoryId,
		@Nullable UUID thumbnailMediaUuid, @Nullable String thumbnailUrl) {
		validateUpdatableBy(editor);
		this.title = title;
		this.content = content;
		this.categoryId = categoryId;
		this.thumbnailMediaUuid = thumbnailMediaUuid;
		this.thumbnailUrl = thumbnailUrl;
		this.updateByType = editor.accountType();
	}

	// 임시저장 글을 공개한다. 공개 시각을 기록하고 바꾼 사람의 구분을 남긴다. (COM-PST-05, COM-PST-12, COM-PST-14)
	// 수정과 같은 요청자만, 삭제되지 않은 글만 공개한다. 이미 공개된 글은 되돌리거나 다시 공개하지 않는다.
	// 예약 글(SCHEDULED)의 공개는 예약 기능(COM-PST-07)에서 다루므로 여기서는 임시저장 글만 받는다.
	public void publish(Requester editor, LocalDateTime publishedAt) {
		validateUpdatableBy(editor);
		if (status != PostStatus.DRAFT) {
			throw new BusinessException(ErrorCode.POST_NOT_DRAFT);
		}
		this.status = PostStatus.PUBLISHED;
		this.scheduledAt = publishedAt;
		this.updateByType = editor.accountType();
	}

	// 행을 지우지 않고 삭제 표시만 한다. 상태(status)는 바꾸지 않는다. (COM-PST-09, COM-PST-12)
	// 플랫폼 글은 작성자 본인 또는 ADMIN만 삭제한다(COM-BRD-04). 사찰 글은 수정과 같다. 이미 삭제된 글은 false(COM-PST-15).
	public boolean delete(Requester requester) {
		boolean allowed = isTemplePost()
			? isTempleManagerType(requester)
			: isWrittenBy(requester) || isAdmin(requester);
		if (!allowed) {
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}
		if (deleted) {
			return false;
		}
		this.deleted = true;
		this.updateByType = requester.accountType();
		return true;
	}

	// 수정·공개·삭제 대상으로 찾을 수 있는지. 사찰 글은 남의 임시저장 글도 OPERATOR·ADMIN이면 찾는다(사용자 결정 12/10, COM-BRD-03).
	public boolean isEditableTargetFor(@Nullable Requester requester) {
		return isVisibleTo(requester) || (isTemplePost() && isTempleManagerType(requester));
	}

	// 이 요청자에게 글이 있는 것으로 보이는지. false면 없는 글(404)로 응답한다. (4.5)
	// 임시저장·예약 글은 아직 공개된 적이 없어 작성자 본인에게만 있다. ADMIN도 남의 것은 못 본다.
	// 숨김·삭제보다 먼저 본다: 남의 임시저장 글은 삭제·숨김이어도 "볼 수 없는 글"이 아니라 404여야 글이 있다는 것조차 새지 않는다.
	public boolean isVisibleTo(@Nullable Requester requester) {
		return status == PostStatus.PUBLISHED || isWrittenBy(requester);
	}

	// 본문까지 볼 수 있는지. false면 본문 없이 "볼 수 없는 글"로 응답한다. (COM-PST-24, COM-PST-09, 4.5)
	// 삭제 글은 작성자·ADMIN을 포함해 아무도 못 본다(삭제가 숨김보다 우선).
	// 숨김 글은 ADMIN과 작성자 본인만 본다. 작성자는 자기 글이 왜 안 보이는지 확인할 수 있어야 한다.
	public boolean isContentViewableBy(@Nullable Requester requester) {
		if (deleted) {
			return false;
		}
		if (hidden) {
			return isAdmin(requester) || isWrittenBy(requester);
		}
		return true;
	}

	// 댓글을 달 수 있는 글인지. 공개 상태이고 숨김·삭제되지 않은 글에만 댓글을 쓴다. (COM-CMT-01)
	public boolean isCommentable() {
		return status == PostStatus.PUBLISHED && !hidden && !deleted;
	}

	// 사찰 탭 글인지. (COM-PST-03)
	public boolean isTemplePost() {
		return templeBoardId != null;
	}

	// 요청자가 이 글의 작성자인지. 비회원(null)은 작성자가 아니다. 다른 계정 종류끼리 UUID가 겹쳐도 구분되게 종류도 본다.
	public boolean isWrittenBy(@Nullable Requester requester) {
		return requester != null
			&& authorUuid.equals(requester.accountUuid())
			&& authorType == requester.accountType();
	}

	// 좋아요를 누르거나 취소할 수 있는 글인지. 공개 상태이고 숨김·삭제되지 않은 글만 된다. (COM-LIK-01, COM-LIK-12)
	public boolean isLikeable() {
		return status == PostStatus.PUBLISHED && !hidden && !deleted;
	}

	// 상단에 고정할 수 있는 글인지. 공개 상태이고 숨김·삭제되지 않은 글만 된다. (COM-PST-40)
	public boolean isPinnable() {
		return status == PostStatus.PUBLISHED && !hidden && !deleted;
	}

	// 조회수를 셀 글인지. 누구나 본문을 볼 수 있는 글(공개 상태이고 숨김·삭제되지 않은 글)만 센다.
	// 작성자 본인이 보는 임시저장·예약 글, 작성자·ADMIN이 보는 숨김 글은 세지 않는다. 작성자 본인의 공개 글 조회는 센다. (COM-LIK-10)
	public boolean isViewCountable() {
		return status == PostStatus.PUBLISHED && !hidden && !deleted;
	}

	private boolean isTempleManagerType(@Nullable Requester requester) {
		return requester != null
			&& (requester.accountType() == AccountType.OPERATOR || requester.accountType() == AccountType.ADMIN);
	}

	private boolean isAdmin(@Nullable Requester requester) {
		return requester != null && requester.accountType() == AccountType.ADMIN;
	}
}
