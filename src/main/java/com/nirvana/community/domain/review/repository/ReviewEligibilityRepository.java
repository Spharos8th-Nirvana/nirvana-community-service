package com.nirvana.community.domain.review.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nirvana.community.domain.review.entity.ReviewEligibility;

import jakarta.persistence.LockModeType;

public interface ReviewEligibilityRepository extends JpaRepository<ReviewEligibility, UUID> {

	// 단건 조회: 후기 작성에서만 쓴다. 같은 예약의 작성이 동시에 와도 1건만 저장되게 행을 잠그고 읽는다. (COM-REV-02)
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from ReviewEligibility e where e.bookingUuid = :bookingUuid")
	Optional<ReviewEligibility> findByBookingUuidWithWriteLock(@Param("bookingUuid") UUID bookingUuid);
}
