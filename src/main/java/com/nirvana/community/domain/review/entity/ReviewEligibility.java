package com.nirvana.community.domain.review.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.entity.BaseCreatedEntity;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 이용을 마친 예약 1건의 후기 작성권. BookingCompleted로 만들어지고 후기를 쓰면 소비된다. (COM-REV-01, COM-REV-03)
@Getter
@Entity
@Table(name = "reviewEligibilities")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReviewEligibility extends BaseCreatedEntity {

	public static final int TEMPLE_NAME_MAX_LENGTH = 100;
	public static final int PROGRAM_TITLE_MAX_LENGTH = 150;

	@Id
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(length = 36)
	private UUID bookingUuid;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID userUuid;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID templeUuid;

	@Column(nullable = false, updatable = false, length = TEMPLE_NAME_MAX_LENGTH)
	private String templeName;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, updatable = false, length = 36)
	private UUID programUuid;

	@Column(nullable = false, updatable = false, length = PROGRAM_TITLE_MAX_LENGTH)
	private String programTitle;

	// 후기를 쓴 시각(UTC). NULL이면 아직 쓸 수 있다.
	private LocalDateTime consumedAt;

	private ReviewEligibility(UUID bookingUuid, UUID userUuid, UUID templeUuid, String templeName, UUID programUuid,
		String programTitle) {
		this.bookingUuid = bookingUuid;
		this.userUuid = userUuid;
		this.templeUuid = templeUuid;
		this.templeName = templeName;
		this.programUuid = programUuid;
		this.programTitle = programTitle;
	}

	public static ReviewEligibility create(UUID bookingUuid, UUID userUuid, UUID templeUuid, String templeName,
		UUID programUuid, String programTitle) {
		return new ReviewEligibility(bookingUuid, userUuid, templeUuid, templeName, programUuid, programTitle);
	}

	// 이 예약을 한 회원인지 확인한다. 작성권은 USER에게만 있다. (COM-REV-01)
	public boolean isOwnedBy(@Nullable Requester requester) {
		return requester != null
			&& requester.accountType() == AccountType.USER
			&& userUuid.equals(requester.accountUuid());
	}

	// 작성권을 쓴다. 이미 쓴 작성권이면 409다(삭제한 후기 포함). (COM-REV-02, COM-REV-05)
	public void consume(LocalDateTime consumedAt) {
		if (this.consumedAt != null) {
			throw new BusinessException(ErrorCode.REVIEW_ALREADY_WRITTEN);
		}
		this.consumedAt = consumedAt;
	}
}
