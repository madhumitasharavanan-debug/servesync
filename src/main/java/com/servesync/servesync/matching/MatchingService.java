package com.servesync.servesync.matching;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.servesync.servesync.entity.*;
import com.servesync.servesync.repository.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Trust-Based Smart Worker Matching Engine.
 * 1) eligibility filtering  2) Match Score  3) ranking  4) new-worker opportunity rule.
 */
@Service
public class MatchingService {

    public static final List<Status> ACTIVE = List.of(Status.BOOKED, Status.ACCEPTED, Status.IN_PROGRESS);

    public record Candidate(Long workerId, String name, String skill, int experienceYears, String serviceArea,
                            Double reliability, boolean newWorker, boolean opportunitySlot,
                            double skillScore, double distanceScore, double availabilityScore,
                            double matchScore, String explanation) {
        public Candidate withOpportunity() {
            return new Candidate(workerId, name, skill, experienceYears, serviceArea, reliability, newWorker, true,
                    skillScore, distanceScore, availabilityScore, matchScore,
                    explanation + " Placed first by the new-worker opportunity rule.");
        }
    }

    private final WorkerRepository workers;
    private final BookingRepository bookings;
    private final ServiceRequestRepository requests;
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${servesync.match.weight.skill:0.40}") double wSkill;
    @Value("${servesync.match.weight.reliability:0.30}") double wReliability;
    @Value("${servesync.match.weight.distance:0.20}") double wDistance;
    @Value("${servesync.match.weight.availability:0.10}") double wAvailability;
    @Value("${servesync.opportunity.every-n:4}") int everyN;
    @Value("${servesync.opportunity.max-initial-jobs:3}") int maxInitialJobs;

    public MatchingService(WorkerRepository workers, BookingRepository bookings, ServiceRequestRepository requests) {
        this.workers = workers;
        this.bookings = bookings;
        this.requests = requests;
    }

    public List<Candidate> rank(ServiceRequest r) {
        List<Candidate> list = new ArrayList<>();
        Set<Long> slotEligible = new HashSet<>();

        for (Worker w : workers.findByVerificationStatus(Verification.VERIFIED)) {
            // ---- A. eligibility filtering: verified + skill + availability + area ----
            if (w.skill == null || !w.skill.equalsIgnoreCase(r.serviceName)) continue;
            if (!w.available || !hasSlot(w, r.preferredTime)) continue;
            double dist = distanceScore(w.serviceArea, r.location);
            if (dist == 0) continue;
            List<Booking> sameDay = bookings.findByWorkerIdAndServiceDateAndStatusIn(w.id, r.serviceDate, ACTIVE);
            if (sameDay.stream().anyMatch(b -> b.preferredTime.equalsIgnoreCase(r.preferredTime))) continue;

            // ---- B. Match Score ----
            double skill = Math.min(100, 60 + 8.0 * w.experienceYears);
            double avail = Math.max(40, 100 - 20.0 * sameDay.size());
            boolean isNew = w.reliabilityScore == null;
            double score;
            String why;
            if (isNew) {
                // NOT RATED YET: no artificial reliability; use skill + distance + availability only
                double sum = wSkill + wDistance + wAvailability;
                score = (wSkill * skill + wDistance * dist + wAvailability * avail) / sum;
                why = "New worker (reliability not rated yet): score uses skill, distance and availability only.";
                if (w.completedJobs < maxInitialJobs) slotEligible.add(w.id);
            } else {
                double sum = wSkill + wReliability + wDistance + wAvailability;
                score = (wSkill * skill + wReliability * w.reliabilityScore + wDistance * dist + wAvailability * avail) / sum;
                why = String.format("Skill %.0f x %.0f%% + Reliability %.0f x %.0f%% + Distance %.0f x %.0f%% + Availability %.0f x %.0f%%.",
                        skill, wSkill * 100, w.reliabilityScore, wReliability * 100, dist, wDistance * 100, avail, wAvailability * 100);
            }
            list.add(new Candidate(w.id, w.name, w.skill, w.experienceYears, w.serviceArea, w.reliabilityScore, isNew, false,
                    r1(skill), r1(dist), r1(avail), r1(score), why));
        }

        // ---- C. ranking ----
        list.sort(Comparator.comparingDouble(Candidate::matchScore).reversed()
                .thenComparing(Comparator.comparingInt(Candidate::experienceYears).reversed()));

        // ---- D. New Worker Opportunity Rule (controlled): every Nth request ----
        long n = requests.count();
        if (everyN > 0 && n % everyN == 0 && !list.isEmpty() && !list.get(0).newWorker()) {
            for (int i = 1; i < list.size(); i++) {
                Candidate c = list.get(i);
                if (c.newWorker() && slotEligible.contains(c.workerId())) {
                    list.remove(i);
                    list.add(0, c.withOpportunity());
                    break;
                }
            }
        }
        return list;
    }

    public boolean isFree(Long workerId, ServiceRequest r) {
        return bookings.findByWorkerIdAndServiceDateAndStatusIn(workerId, r.serviceDate, ACTIVE).stream()
                .noneMatch(b -> b.preferredTime.equalsIgnoreCase(r.preferredTime));
    }

    private static boolean hasSlot(Worker w, String slot) {
        return w.availability != null && Arrays.asList(w.availability.toUpperCase().split(",")).contains(slot.toUpperCase());
    }

    /** Area based proximity: exact area 100, partial match 70, no match 0 (not eligible). */
    static double distanceScore(String workerAreas, String location) {
        if (workerAreas == null || location == null) return 0;
        String loc = location.trim().toLowerCase();
        double best = 0;
        for (String a : workerAreas.split(",")) {
            String t = a.trim().toLowerCase();
            if (t.isEmpty()) continue;
            if (loc.equals(t)) best = Math.max(best, 100);
            else if (loc.contains(t) || t.contains(loc)) best = Math.max(best, 70);
        }
        return best;
    }

    private static double r1(double v) { return Math.round(v * 10.0) / 10.0; }

    public String toJson(List<Candidate> c) {
        try { return mapper.writeValueAsString(c); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    public List<Candidate> fromJson(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try { return mapper.readValue(json, new TypeReference<List<Candidate>>() {}); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
}
