package com.nirvana.community.domain.review.entity;

import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 후기 글(posts 행)에만 붙는 예약·사찰·프로그램 정보. 글과 1:1이고 posts.id를 PK로 쓴다. (COM-REV-03)
@Getter
@Entity
@Table(name = "reviewDetails")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReviewDetail {

	@Id
	@Column(nullable = false, updatable = false)
	private Long postId;

	// 예약당 후기 하나. 삭제한 후기의 예약으로도 다시 쓸 수 없다. (COM-REV-02, COM-REV-05)
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID bookingUuid;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID templeUuid;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID programUuid;

	private ReviewDetail(Long postId, UUID bookingUuid, UUID templeUuid, UUID programUuid) {
		this.postId = postId;
		this.bookingUuid = bookingUuid;
		this.templeUuid = templeUuid;
		this.programUuid = programUuid;
	}

	// 사찰·프로그램은 예약 정보에서 복사한 값을 받는다. (COM-REV-03)
	public static ReviewDetail create(Long postId, UUID bookingUuid, UUID templeUuid, UUID programUuid) {
		return new ReviewDetail(postId, bookingUuid, templeUuid, programUuid);
	}
}
