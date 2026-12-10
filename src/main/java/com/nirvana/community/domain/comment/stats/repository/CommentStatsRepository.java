package com.nirvana.community.domain.comment.stats.repository;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.nirvana.community.domain.comment.stats.document.CommentStats;

public interface CommentStatsRepository extends MongoRepository<CommentStats, String> {
}
