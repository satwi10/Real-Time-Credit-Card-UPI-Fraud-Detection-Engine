package com.project087.fraud.repository;

import com.project087.fraud.entity.ReviewFeedbackEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReviewFeedbackRepository extends JpaRepository<ReviewFeedbackEntity, Long> {
    List<ReviewFeedbackEntity> findByPredictionId(Long predictionId);
    boolean existsByPredictionId(Long predictionId);
}
