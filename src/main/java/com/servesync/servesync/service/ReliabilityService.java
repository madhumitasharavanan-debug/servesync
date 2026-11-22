package com.servesync.servesync.service;

import com.servesync.servesync.entity.*;
import com.servesync.servesync.repository.*;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Reliability Score (0-100) recalculated from stored feedback and booking history. */
@Service
public class ReliabilityService {
    private final WorkerRepository workers;
    private final BookingRepository bookings;
    private final FeedbackRepository feedbacks;

    @Value("${servesync.reliability.weight.rating:0.30}") double wRating;
    @Value("${servesync.reliability.weight.ontime:0.30}") double wOnTime;
    @Value("${servesync.reliability.weight.jobs:0.20}") double wJobs;
    @Value("${servesync.reliability.weight.cancellation:0.10}") double wCancel;
    @Value("${servesync.reliability.weight.skill-verification:0.10}") double wSkill;
    @Value("${servesync.reliability.full-credit-jobs:20}") int fullCreditJobs;

    public ReliabilityService(WorkerRepository workers, BookingRepository bookings, FeedbackRepository feedbacks) {
        this.workers = workers;
        this.bookings = bookings;
        this.feedbacks = feedbacks;
    }

    public void recalculate(Long workerId) {
        Worker w = workers.findById(workerId).orElseThrow();
        List<Feedback> fb = feedbacks.findByWorkerIdOrderByIdDesc(workerId);
        List<Booking> done = bookings.findByWorkerIdAndStatus(workerId, Status.COMPLETED);
        w.completedJobs = done.size();
        if (fb.isEmpty()) {            // no feedback yet -> still NOT RATED YET
            w.reliabilityScore = null;
            workers.save(w);
            return;
        }
        double rating = fb.stream().mapToInt(f -> f.overallRating).average().orElse(0) / 5.0 * 100;
        double onTime = done.isEmpty() ? 0 : 100.0 * done.stream().filter(b -> Boolean.TRUE.equals(b.onTime)).count() / done.size();
        double jobs = Math.min(1.0, done.size() / (double) fullCreditJobs) * 100;
        int total = done.size() + w.cancelledJobs;
        double cancel = total == 0 ? 100 : 100.0 * (1 - (double) w.cancelledJobs / total);
        double skill = w.verificationStatus == Verification.VERIFIED ? 100 : 0;
        double sum = wRating + wOnTime + wJobs + wCancel + wSkill;
        double score = (wRating * rating + wOnTime * onTime + wJobs * jobs + wCancel * cancel + wSkill * skill) / sum;
        w.reliabilityScore = Math.round(score * 10.0) / 10.0;
        workers.save(w);
    }
}
