package com.servesync.servesync.repository;

import com.servesync.servesync.entity.Feedback;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {
    List<Feedback> findByWorkerIdOrderByIdDesc(Long workerId);
    boolean existsByBookingId(Long bookingId);
}
