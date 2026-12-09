package com.nirvana.community.domain.review.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nirvana.community.domain.review.entity.ReviewEligibility;

public interface ReviewEligibilityRepository extends JpaRepository<ReviewEligibility, UUID> {
}
