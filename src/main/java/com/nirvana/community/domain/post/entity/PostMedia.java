package com.nirvana.community.domain.post.entity;

import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nirvana.community.global.entity.BaseCreatedEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 글과 본문 이미지(미디어 UUID)의 연결. 파일 자체는 미디어 서비스가 갖는다. (COM-PST-30, COM-PST-31)
@Getter
@Entity
@IdClass(PostMediaId.class)
@Table(name = "postMedia")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PostMedia extends BaseCreatedEntity {

	@Id
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID mediaUuid;

	@Id
	@Column(nullable = false, updatable = false)
	private Long postId;

	private PostMedia(UUID mediaUuid, Long postId) {
		this.mediaUuid = mediaUuid;
		this.postId = postId;
	}

	public static PostMedia of(UUID mediaUuid, Long postId) {
		return new PostMedia(mediaUuid, postId);
	}
}
