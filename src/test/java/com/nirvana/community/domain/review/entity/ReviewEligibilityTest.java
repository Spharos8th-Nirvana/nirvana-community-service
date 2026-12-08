package com.nirvana.community.domain.review.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.nirvana.community.global.auth.AccountType;
import com.nirvana.community.global.auth.Requester;
import com.nirvana.community.global.exception.BusinessException;
import com.nirvana.community.global.exception.ErrorCode;

// 작성권의 본인 확인과 소비 규칙을 확인한다. (COM-REV-01, COM-REV-02, COM-REV-05)
class ReviewEligibilityTest {

	private static final UUID USER_UUID = UUID.randomUUID();
	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 3, 0);

	@Test
	void 예약한_USER만_본인이다() {
		ReviewEligibility eligibility = eligibility();

		assertThat(eligibility.isOwnedBy(new Requester(USER_UUID, AccountType.USER))).isTrue();
		assertThat(eligibility.isOwnedBy(new Requester(UUID.randomUUID(), AccountType.USER))).isFalse();
		assertThat(eligibility.isOwnedBy(new Requester(USER_UUID, AccountType.OPERATOR))).isFalse();
		assertThat(eligibility.isOwnedBy(null)).isFalse();
	}

	@Test
	void 소비하면_소비_시각을_남긴다() {
		ReviewEligibility eligibility = eligibility();

		eligibility.consume(NOW);

		assertThat(eligibility.getConsumedAt()).isEqualTo(NOW);
	}

	@Test
	void 이미_소비한_작성권을_다시_쓰면_409이고_시각은_그대로다() {
		ReviewEligibility eligibility = eligibility();
		eligibility.consume(NOW);

		assertThatThrownBy(() -> eligibility.consume(NOW.plusHours(1)))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.REVIEW_ALREADY_WRITTEN);
		assertThat(eligibility.getConsumedAt()).isEqualTo(NOW);
	}

	private static ReviewEligibility eligibility() {
		return ReviewEligibility.create(UUID.randomUUID(), USER_UUID, UUID.randomUUID(), "해인사", UUID.randomUUID(),
			"템플스테이");
	}
}
