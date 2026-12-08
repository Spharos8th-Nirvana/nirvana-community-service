package com.nirvana.community.domain.review.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import com.nirvana.community.domain.review.entity.ReviewEligibility;
import com.nirvana.community.global.config.JpaAuditingConfig;

// 작성권이 bookingUuid로 저장·조회되고 consumedAt은 비어 있으며 createdAt이 채워지는지 H2 메모리 DB로 확인한다. (COM-REV-01)
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(JpaAuditingConfig.class)
class ReviewEligibilityRepositoryTest {

	@Autowired
	private ReviewEligibilityRepository reviewEligibilityRepository;
	@Autowired
	private TestEntityManager entityManager;

	@Test
	void 작성권을_저장하면_아직_소비되지_않은_상태다() {
		UUID bookingUuid = UUID.randomUUID();
		UUID userUuid = UUID.randomUUID();
		reviewEligibilityRepository.save(ReviewEligibility.create(bookingUuid, userUuid, UUID.randomUUID(), "해인사",
			UUID.randomUUID(), "템플스테이"));
		entityManager.flush();
		entityManager.clear();

		ReviewEligibility found = reviewEligibilityRepository.findById(bookingUuid).orElseThrow();

		assertThat(found.getUserUuid()).isEqualTo(userUuid);
		assertThat(found.getTempleName()).isEqualTo("해인사");
		assertThat(found.getProgramTitle()).isEqualTo("템플스테이");
		assertThat(found.getConsumedAt()).isNull();
		assertThat(found.getCreatedAt()).isNotNull();
		assertThat(reviewEligibilityRepository.existsById(bookingUuid)).isTrue();
		assertThat(reviewEligibilityRepository.existsById(UUID.randomUUID())).isFalse();
	}
}
