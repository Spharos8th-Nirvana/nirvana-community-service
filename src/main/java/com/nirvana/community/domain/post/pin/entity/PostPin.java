package com.nirvana.community.domain.post.pin.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

import com.nirvana.community.global.entity.BaseTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 글의 상단 고정 정보. 글당 한 행(UNIQUE postId)이고 해제하면 행을 지운다. (COM-PST-40, COM-PST-43)
@Getter
@Entity
@Table(name = "postPins")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PostPin extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, updatable = false)
	private Long postId;

	// 고정 개수를 셀 게시판 종류. 글의 typeId와 같다. (COM-PST-41)
	@Column(nullable = false, updatable = false)
	private Long typeId;

	@Column(nullable = false)
	private int sortOrder;

	// NULL이면 계속 고정한다. (COM-PST-40)
	private LocalDateTime pinnedUntil;

	// 고정한 관리자. (COM-NFR-06)
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID createdBy;

	// 마지막으로 고정을 바꾼 관리자. 새로 고정하면 NULL이다. (COM-NFR-06)
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(length = 36)
	private UUID updatedBy;

	private PostPin(Long postId, Long typeId, int sortOrder, @Nullable LocalDateTime pinnedUntil, UUID createdBy) {
		this.postId = postId;
		this.typeId = typeId;
		this.sortOrder = sortOrder;
		this.pinnedUntil = pinnedUntil;
		this.createdBy = createdBy;
	}

	public static PostPin create(Long postId, Long typeId, int sortOrder, @Nullable LocalDateTime pinnedUntil,
		UUID createdBy) {
		return new PostPin(postId, typeId, sortOrder, pinnedUntil, createdBy);
	}

	// 기간이 끝나지 않은 고정인지. 끝난 고정은 개수에 넣지 않는다. (COM-PST-41)
	public boolean isActiveAt(LocalDateTime now) {
		return pinnedUntil == null || pinnedUntil.isAfter(now);
	}

	// 다시 고정하면 종료 일시만 바꾼다. (COM-PST-40)
	public void changePinnedUntil(@Nullable LocalDateTime pinnedUntil, UUID updatedBy) {
		this.pinnedUntil = pinnedUntil;
		this.updatedBy = updatedBy;
	}
}
