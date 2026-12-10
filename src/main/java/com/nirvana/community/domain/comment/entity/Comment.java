package com.nirvana.community.domain.comment.entity;

import java.util.ArrayList;
import java.util.List;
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

// 댓글과 답글. 글(postId)과 부모 댓글(parentId)은 id로만 가리키고 연관관계는 매핑하지 않는다.
// 원댓글은 깊이 0, 답글은 부모 깊이 + 1이고 깊이 2까지만 있다(DDL CK_comments_depth). createdAt, updatedAt은 BaseTimeEntity가 채운다.
// @DynamicUpdate: 바뀐 컬럼만 UPDATE한다. 수정과 삭제·숨김이 동시에 와도 서로의 값(deleted, hidden)을 덮어쓰지 않는다.
@Getter
@Entity
@DynamicUpdate
@Table(name = "comments")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Comment extends BaseTimeEntity {

	private static final int ROOT_DEPTH = 0;
	private static final int MAX_DEPTH = 2;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	// 밖에 보여 주는 식별자. 응답과 주소에는 id 대신 이 값을 쓴다. (COM-NFR-01)
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID uuid;

	@Column(nullable = false, updatable = false)
	private Long postId;

	// 원댓글은 NULL이다. (COM-CMT-02)
	@Column(updatable = false)
	private Long parentId;

	@Column(nullable = false, updatable = false)
	private int depth;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private AccountType authorType;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID authorUuid;

	// 작성 당시 표시 이름. 이름 변경 이벤트로 갱신될 수 있다. (COM-INT-01)
	@Column(nullable = false, length = 100)
	private String authorName;

	// 일반 텍스트 그대로 저장한다. HTML로 해석하지 않는다. (COM-NFR-04)
	@Column(nullable = false, columnDefinition = "TEXT")
	private String content;

	@Column(nullable = false)
	private boolean hidden;

	@Column(nullable = false)
	private boolean deleted;

	private Comment(Long postId, @Nullable Long parentId, int depth, Requester author, String authorName,
		String content) {
		this.uuid = UUID.randomUUID();
		this.postId = postId;
		this.parentId = parentId;
		this.depth = depth;
		this.authorType = author.accountType();
		this.authorUuid = author.accountUuid();
		this.authorName = authorName;
		this.content = content;
		this.hidden = false;
		this.deleted = false;
	}

	// 글에 원댓글을 만든다. 작성자는 요청자다. (COM-CMT-01, COM-BRD-02)
	public static Comment create(Long postId, Requester author, String authorName, String content) {
		return new Comment(postId, null, ROOT_DEPTH, author, authorName, content);
	}

	// 이 댓글에 답글을 만든다. 깊이는 이 댓글 깊이 + 1이다. (COM-CMT-02)
	// 같은 글의 댓글이어야 하고, 삭제·숨김된 댓글에는 답글을 달 수 없다(없는 댓글과 같이 거절한다).
	// 깊이 2인 댓글에는 답글을 달 수 없다.
	public Comment reply(Long postId, Requester author, String authorName, String content) {
		if (!this.postId.equals(postId) || deleted || hidden) {
			throw new BusinessException(ErrorCode.INVALID_PARENT_COMMENT);
		}
		if (depth >= MAX_DEPTH) {
			throw new BusinessException(ErrorCode.COMMENT_DEPTH_EXCEEDED);
		}
		return new Comment(postId, id, depth + 1, author, authorName, content);
	}

	// 내용을 바꾼다. 작성자 본인만 수정하고 ADMIN도 남의 댓글은 수정하지 않는다(COM-BRD-04).
	// 삭제된 댓글은 수정하지 못한다. 수정 시각은 Auditing이 갱신한다. (COM-CMT-04)
	public void update(Requester editor, String content) {
		if (!isWrittenBy(editor)) {
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}
		if (deleted) {
			throw new BusinessException(ErrorCode.COMMENT_ALREADY_DELETED);
		}
		this.content = content;
	}

	// 행을 지우지 않고 삭제 표시만 한다. 작성자 본인 또는 ADMIN만 삭제한다(COM-BRD-04).
	// 이미 삭제된 댓글은 그대로 두고 false를 준다. 댓글 수는 true일 때만 내린다. (COM-CMT-05)
	public boolean delete(Requester requester) {
		if (!isWrittenBy(requester) && !isAdmin(requester)) {
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}
		if (deleted) {
			return false;
		}
		this.deleted = true;
		return true;
	}

	// 목록에서 빼거나 자리만 남기는 댓글인지(삭제 또는 숨김). 답글이 있으면 자리만 남고 없으면 목록에서 빠진다. (COM-CMT-06)
	public boolean isRemoved() {
		return deleted || hidden;
	}

	// 좋아요를 누르거나 취소할 수 있는 댓글인지. 삭제·숨김 댓글은 안 된다. (COM-LIK-03, COM-LIK-12)
	public boolean isLikeable() {
		return !deleted && !hidden;
	}

	// 내용까지 볼 수 있는지. 규칙은 게시글(Post.isContentViewableBy)과 같다. (COM-CMT-06, 4.5)
	// 삭제 댓글은 아무도 못 보고, 숨김 댓글은 ADMIN과 작성자 본인만 본다.
	public boolean isContentViewableBy(@Nullable Requester requester) {
		if (deleted) {
			return false;
		}
		if (hidden) {
			return isAdmin(requester) || isWrittenBy(requester);
		}
		return true;
	}

	// 요청자가 이 댓글의 작성자인지. 비회원(null)은 작성자가 아니다. 다른 계정 종류끼리 UUID가 겹쳐도 구분되게 종류도 본다.
	public boolean isWrittenBy(@Nullable Requester requester) {
		return requester != null
			&& authorUuid.equals(requester.accountUuid())
			&& authorType == requester.accountType();
	}

	// 알림 받을 사람을 정한다. 답글이면 부모 댓글 작성자를 먼저 넣어 글 작성자와 같으면 COMMENT_REPLIED만 남긴다. (COM-INT-05)
	public List<CommentRecipient> notificationRecipients(AccountType postAuthorType, UUID postAuthorUuid,
		@Nullable Comment parent) {
		List<CommentRecipient> recipients = new ArrayList<>();
		if (parent != null) {
			addRecipient(recipients, parent.authorType, parent.authorUuid, CommentRecipient.Reason.COMMENT_REPLIED);
		}
		addRecipient(recipients, postAuthorType, postAuthorUuid, CommentRecipient.Reason.POST_COMMENTED);
		return List.copyOf(recipients);
	}

	// ADMIN(알림 대상 아님), 쓴 사람 본인, 이미 들어간 사람은 넣지 않는다.
	private void addRecipient(List<CommentRecipient> recipients, AccountType type, UUID uuid,
		CommentRecipient.Reason reason) {
		boolean isSelf = authorType == type && authorUuid.equals(uuid);
		if (type == AccountType.ADMIN || isSelf
			|| recipients.stream().anyMatch(recipient -> recipient.isSameAccount(type, uuid))) {
			return;
		}
		recipients.add(new CommentRecipient(type, uuid, reason));
	}

	private boolean isAdmin(@Nullable Requester requester) {
		return requester != null && requester.accountType() == AccountType.ADMIN;
	}
}
