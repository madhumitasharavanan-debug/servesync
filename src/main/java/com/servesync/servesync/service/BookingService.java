package com.servesync.servesync.service;

import com.servesync.servesync.entity.*;
import com.servesync.servesync.matching.MatchingService;
import com.servesync.servesync.matching.MatchingService.Candidate;
import com.servesync.servesync.matching.Slots;
import com.servesync.servesync.repository.*;
import com.servesync.servesync.service.AuthService.Session;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BookingService {

    public record BookingView(Long id, Long requestId, String requestCode, String serviceName, String description,
                              String location, LocalDate serviceDate, String preferredTime, Status status,
                              String paymentStatus, Long workerId, String workerName, String workerPhone,
                              Long customerId, String customerName, String customerPhone,
                              LocalDateTime scheduledCompletion, LocalDateTime actualCompletion, Boolean onTime,
                              boolean workerMarkedComplete, boolean feedbackGiven, boolean opportunityBooking) {}

    public record FeedbackInput(int overallRating, boolean onTime, boolean completedProperly,
                                int workerBehaviour, int serviceQuality, String comments) {}

    private final BookingRepository bookings;
    private final ServiceRequestRepository requests;
    private final WorkerRepository workers;
    private final CustomerRepository customers;
    private final FeedbackRepository feedbacks;
    private final MatchingService matching;
    private final ReliabilityService reliability;

    public BookingService(BookingRepository bookings, ServiceRequestRepository requests, WorkerRepository workers,
                          CustomerRepository customers, FeedbackRepository feedbacks, MatchingService matching,
                          ReliabilityService reliability) {
        this.bookings = bookings; this.requests = requests; this.workers = workers; this.customers = customers;
        this.feedbacks = feedbacks; this.matching = matching; this.reliability = reliability;
    }

    // ---------- helpers ----------
    private static ResponseStatusException err(HttpStatus s, String m) { return new ResponseStatusException(s, m); }
    private Booking get(Long id) { return bookings.findById(id).orElseThrow(() -> err(HttpStatus.NOT_FOUND, "Booking not found")); }
    private ServiceRequest reqOf(Booking b) { return b.requestId == null ? null : requests.findById(b.requestId).orElse(null); }
    private void mine(boolean ok) { if (!ok) throw err(HttpStatus.FORBIDDEN, "This booking is not yours"); }
    private void state(Booking b, Status... allowed) {
        if (!Arrays.asList(allowed).contains(b.status))
            throw err(HttpStatus.CONFLICT, "Not possible while booking is " + b.status);
    }
    private void syncRequest(Booking b, Status s) { ServiceRequest r = reqOf(b); if (r != null) { r.status = s; requests.save(r); } }

    private static Set<Long> ids(String s) {
        Set<Long> out = new LinkedHashSet<>();
        if (s != null) for (String p : s.split(",")) if (!p.isBlank()) out.add(Long.valueOf(p.trim()));
        return out;
    }

    // ---------- booking + allocation ----------
    @Transactional
    public BookingView book(Long customerId, Long requestId, Long workerId) {
        ServiceRequest r = requests.findById(requestId).orElseThrow(() -> err(HttpStatus.NOT_FOUND, "Request not found"));
        if (!r.customerId.equals(customerId)) throw err(HttpStatus.FORBIDDEN, "This request is not yours");
        if (r.status != Status.MATCHED) throw err(HttpStatus.CONFLICT, "Request is " + r.status + ", cannot book");
        List<Candidate> ranked = matching.fromJson(r.rankingJson);
        Candidate pick = workerId == null
                ? ranked.stream().findFirst().orElseThrow(() -> err(HttpStatus.CONFLICT, "No eligible worker"))
                : ranked.stream().filter(c -> c.workerId().equals(workerId)).findFirst()
                        .orElseThrow(() -> err(HttpStatus.BAD_REQUEST, "Worker is not in the recommendation list"));
        if (!matching.isFree(pick.workerId(), r)) throw err(HttpStatus.CONFLICT, "That worker has just been booked, request a new match");

        Booking b = new Booking();
        b.requestId = r.id; b.customerId = customerId; b.workerId = pick.workerId();
        b.serviceName = r.serviceName; b.location = r.location; b.serviceDate = r.serviceDate; b.preferredTime = r.preferredTime;
        b.status = Status.BOOKED;
        b.scheduledCompletion = r.serviceDate.atTime(Slots.end(r.preferredTime));   // stored for automatic on-time tracking
        b.opportunityBooking = pick.newWorker();
        bookings.save(b);
        r.status = Status.BOOKED;
        requests.save(r);
        return view(b);
    }

    /** Next suitable worker from the ranked list (not yet tried and still free), else the request ends as NO_WORKER_AVAILABLE. */
    private void reallocate(Booking b) {
        ServiceRequest r = reqOf(b);
        if (r == null) { b.status = Status.CANCELLED; return; }
        Set<Long> tried = ids(r.triedWorkerIds);
        tried.add(b.workerId);
        r.triedWorkerIds = tried.stream().map(String::valueOf).collect(Collectors.joining(","));
        Optional<Candidate> next = matching.fromJson(r.rankingJson).stream()
                .filter(c -> !tried.contains(c.workerId())).filter(c -> matching.isFree(c.workerId(), r)).findFirst();
        if (next.isPresent()) {
            b.workerId = next.get().workerId();
            b.opportunityBooking = next.get().newWorker();
            b.status = Status.BOOKED;
            r.status = Status.BOOKED;
        } else {
            b.status = Status.CANCELLED;
            r.status = Status.NO_WORKER_AVAILABLE;
        }
        requests.save(r);
    }

    @Transactional
    public BookingView respond(Long workerId, Long id, boolean accept) {
        Booking b = get(id);
        mine(b.workerId.equals(workerId));
        state(b, Status.BOOKED);
        if (accept) { b.status = Status.ACCEPTED; syncRequest(b, Status.ACCEPTED); }
        else reallocate(b);
        bookings.save(b);
        return view(b);
    }

    @Transactional
    public BookingView start(Long workerId, Long id) {
        Booking b = get(id);
        mine(b.workerId.equals(workerId));
        state(b, Status.ACCEPTED);
        b.status = Status.IN_PROGRESS;
        syncRequest(b, Status.IN_PROGRESS);
        return view(bookings.save(b));
    }

    /** Worker taps "Complete Job": actual timestamp stored and compared with the scheduled time. */
    @Transactional
    public BookingView complete(Long workerId, Long id) {
        Booking b = get(id);
        mine(b.workerId.equals(workerId));
        state(b, Status.IN_PROGRESS);
        b.actualCompletion = LocalDateTime.now();
        b.workerMarkedComplete = true;
        b.onTime = !b.actualCompletion.isAfter(b.scheduledCompletion);
        return view(bookings.save(b));
    }

    @Transactional
    public BookingView confirm(Long customerId, Long id) {
        Booking b = get(id);
        mine(b.customerId.equals(customerId));
        state(b, Status.IN_PROGRESS);
        if (!b.workerMarkedComplete) throw err(HttpStatus.CONFLICT, "The worker has not marked the job complete yet");
        b.status = Status.COMPLETED;
        syncRequest(b, Status.COMPLETED);
        bookings.save(b);
        Worker w = workers.findById(b.workerId).orElseThrow();
        w.completedJobs++;
        workers.save(w);
        return view(b);
    }

    @Transactional
    public BookingView cancel(Session s, Long id) {
        Booking b = get(id);
        if (s.role().equals("CUSTOMER")) {
            mine(b.customerId.equals(s.id()));
            state(b, Status.BOOKED, Status.ACCEPTED);
            b.status = Status.CANCELLED;
            syncRequest(b, Status.CANCELLED);
        } else {
            mine(b.workerId.equals(s.id()));
            state(b, Status.ACCEPTED);                 // cancelling after accepting counts against the worker
            Worker w = workers.findById(b.workerId).orElseThrow();
            w.cancelledJobs++;
            workers.save(w);
            reallocate(b);
            reliability.recalculate(w.id);
        }
        return view(bookings.save(b));
    }

    @Transactional
    public BookingView pay(Long customerId, Long id) {
        Booking b = get(id);
        mine(b.customerId.equals(customerId));
        if (b.status == Status.CANCELLED) throw err(HttpStatus.CONFLICT, "Booking is cancelled");
        b.paymentStatus = "PAID";
        return view(bookings.save(b));
    }

    @Transactional
    public BookingView feedback(Long customerId, Long id, FeedbackInput in) {
        Booking b = get(id);
        mine(b.customerId.equals(customerId));
        state(b, Status.COMPLETED);
        if (feedbacks.existsByBookingId(id)) throw err(HttpStatus.CONFLICT, "Feedback already submitted");
        Feedback f = new Feedback();
        f.bookingId = id; f.workerId = b.workerId; f.customerId = customerId;
        f.overallRating = in.overallRating(); f.onTime = in.onTime(); f.completedProperly = in.completedProperly();
        f.workerBehaviour = in.workerBehaviour(); f.serviceQuality = in.serviceQuality(); f.comments = in.comments();
        feedbacks.save(f);                         // raw feedback kept as service history
        reliability.recalculate(b.workerId);       // Reliability update -> future matching
        return view(b);
    }

    // ---------- views ----------
    public List<BookingView> listFor(Session s) {
        List<Booking> l = s.role().equals("CUSTOMER") ? bookings.findByCustomerIdOrderByIdDesc(s.id())
                : bookings.findByWorkerIdOrderByIdDesc(s.id());
        return l.stream().map(this::view).toList();
    }

    public List<BookingView> all() { return bookings.findAll().stream().sorted(Comparator.comparing((Booking x) -> x.id).reversed()).map(this::view).toList(); }

    public BookingView view(Booking b) {
        Worker w = workers.findById(b.workerId).orElse(null);
        Customer c = customers.findById(b.customerId).orElse(null);
        ServiceRequest r = reqOf(b);
        return new BookingView(b.id, b.requestId, r == null ? null : r.code, b.serviceName, r == null ? null : r.description,
                b.location, b.serviceDate, b.preferredTime, b.status, b.paymentStatus,
                b.workerId, w == null ? null : w.name, w == null ? null : w.phone,
                b.customerId, c == null ? null : c.name, c == null ? null : c.phone,
                b.scheduledCompletion, b.actualCompletion, b.onTime, b.workerMarkedComplete,
                feedbacks.existsByBookingId(b.id), b.opportunityBooking);
    }
}
