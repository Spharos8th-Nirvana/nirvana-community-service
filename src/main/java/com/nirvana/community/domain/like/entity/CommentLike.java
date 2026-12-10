package com.nirvana.community.domain.like.entity;

import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nirvana.community.global.entity.BaseTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 회원 한 명이 댓글 하나에 누른 좋아요. 회원·댓글마다 행은 하나이고 취소해도 지우지 않고 liked만 끈다. (COM-LIK-03, COM-LIK-04)
@Getter
@Entity
@Table(name = "commentLikes", uniqueConstraints = @UniqueConstraint(name = "UK_commentLikes_comment_user",
	columnNames = {"commentId", "userUuid"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CommentLike extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, updatable = false)
	private Long commentId;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID userUuid;

	@Column(nullable = false)
	private boolean liked;

	private CommentLike(Long commentId, UUID userUuid) {
		this.commentId = commentId;
		this.userUuid = userUuid;
		this.liked = true;
	}

	// 처음 누른 좋아요를 켜진 상태로 만든다.
	public static CommentLike create(Long commentId, UUID userUuid) {
		return new CommentLike(commentId, userUuid);
	}

	// 좋아요를 켠다. 이미 켜져 있으면 false라 좋아요 수를 올리지 않는다. (COM-LIK-04)
	public boolean like() {
		if (liked) {
			return false;
		}
		this.liked = true;
		return true;
	}

	// 좋아요를 끈다. 이미 꺼져 있으면 false라 좋아요 수를 내리지 않는다. (COM-LIK-04)
	public boolean unlike() {
		if (!liked) {
			return false;
		}
		this.liked = false;
		return true;
	}
}
