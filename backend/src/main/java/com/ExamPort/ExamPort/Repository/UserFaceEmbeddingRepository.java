package com.ExamPort.ExamPort.Repository;

import com.ExamPort.ExamPort.Entity.UserFaceEmbedding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserFaceEmbeddingRepository extends JpaRepository<UserFaceEmbedding, Long> {
    Optional<UserFaceEmbedding> findByUserId(Long userId);
    boolean existsByUserId(Long userId);
    void deleteByUserId(Long userId);
}
