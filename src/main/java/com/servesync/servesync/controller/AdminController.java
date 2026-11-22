package com.servesync.servesync.controller;

import com.servesync.servesync.entity.*;
import com.servesync.servesync.repository.*;
import com.servesync.servesync.service.AuthService;
import com.servesync.servesync.service.BookingService;
import com.servesync.servesync.service.BookingService.BookingView;
import com.servesync.servesync.service.ReliabilityService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    public record ServiceReq(@NotBlank String name, String description) {}

    private final WorkerRepository workers;
    private final CustomerRepository customers;
    private final ServiceCategoryRepository categories;
    private final ServiceRequestRepository requests;
    private final BookingRepository bookings;
    private final FeedbackRepository feedbacks;
    private final BookingService bookingService;
    private final ReliabilityService reliability;
    private final AuthService auth;
    private static final String H = "Authorization";

    public AdminController(WorkerRepository workers, CustomerRepository customers, ServiceCategoryRepository categories,
                           ServiceRequestRepository requests, BookingRepository bookings, FeedbackRepository feedbacks,
                           BookingService bookingService, ReliabilityService reliability, AuthService auth) {
        this.workers = workers; this.customers = customers; this.categories = categories; this.requests = requests;
        this.bookings = bookings; this.feedbacks = feedbacks; this.bookingService = bookingService;
        this.reliability = reliability; this.auth = auth;
    }

    @GetMapping("/workers")
    public List<Worker> workers(@RequestHeader(value = H, required = false) String h) {
        auth.require(h, "ADMIN");
        return workers.findAll();
    }

    @GetMapping("/customers")
    public List<Customer> customers(@RequestHeader(value = H, required = false) String h) {
        auth.require(h, "ADMIN");
        return customers.findAll();
    }

    /** Verification flow: PENDING -> VERIFIED or REJECTED. */
    @PostMapping("/workers/{id}/status")
    public Worker setStatus(@RequestHeader(value = H, required = false) String h, @PathVariable Long id, @RequestParam String value) {
        auth.require(h, "ADMIN");
        Worker w = workers.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Worker not found"));
        try { w.verificationStatus = Verification.valueOf(value.toUpperCase()); }
        catch (IllegalArgumentException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status must be PENDING, VERIFIED or REJECTED"); }
        workers.save(w);
        reliability.recalculate(w.id);   // skill verification is one reliability factor (only matters once rated)
        return workers.findById(id).orElseThrow();
    }

    @PostMapping("/services")
    public ServiceCategory addService(@RequestHeader(value = H, required = false) String h, @Valid @RequestBody ServiceReq r) {
        auth.require(h, "ADMIN");
        if (categories.existsByNameIgnoreCase(r.name().trim())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Service already exists");
        ServiceCategory c = new ServiceCategory();
        c.name = r.name().trim(); c.description = r.description();
        return categories.save(c);
    }

    @DeleteMapping("/services/{id}")
    public Map<String, String> deleteService(@RequestHeader(value = H, required = false) String h, @PathVariable Long id) {
        auth.require(h, "ADMIN");
        categories.deleteById(id);
        return Map.of("message", "Deleted");
    }

    @GetMapping("/bookings")
    public List<BookingView> allBookings(@RequestHeader(value = H, required = false) String h) {
        auth.require(h, "ADMIN");
        return bookingService.all();
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(@RequestHeader(value = H, required = false) String h) {
        auth.require(h, "ADMIN");
        List<Worker> ws = workers.findAll();
        List<Booking> bs = bookings.findAll();
        List<Feedback> fs = feedbacks.findAll();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("workersTotal", ws.size());
        m.put("workersPending", ws.stream().filter(w -> w.verificationStatus == Verification.PENDING).count());
        m.put("workersVerified", ws.stream().filter(w -> w.verificationStatus == Verification.VERIFIED).count());
        m.put("workersRejected", ws.stream().filter(w -> w.verificationStatus == Verification.REJECTED).count());
        m.put("workersNotRated", ws.stream().filter(w -> w.verificationStatus == Verification.VERIFIED && w.reliabilityScore == null).count());
        m.put("customersTotal", customers.count());
        m.put("requestsTotal", requests.count());
        m.put("bookingsTotal", bs.size());
        m.put("completed", bs.stream().filter(b -> b.status == Status.COMPLETED).count());
        m.put("paid", bs.stream().filter(b -> "PAID".equals(b.paymentStatus)).count());
        m.put("avgRating", fs.isEmpty() ? 0 : Math.round(fs.stream().mapToInt(f -> f.overallRating).average().orElse(0) * 10) / 10.0);
        m.put("bookingsByStatus", bs.stream().collect(Collectors.groupingBy(b -> b.status.name(), TreeMap::new, Collectors.counting())));
        long opp = bs.stream().filter(b -> b.opportunityBooking).count();
        m.put("opportunitySharePercent", bs.isEmpty() ? 0 : Math.round(100.0 * opp / bs.size()));
        List<Map<String, Object>> dist = new ArrayList<>();
        for (Worker w : ws) {
            if (w.verificationStatus != Verification.VERIFIED) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", w.id); row.put("name", w.name); row.put("skill", w.skill);
            row.put("reliability", w.getReliabilityLabel());
            row.put("bookings", bs.stream().filter(b -> w.id.equals(b.workerId)).count());
            row.put("completed", w.completedJobs); row.put("cancelled", w.cancelledJobs);
            row.put("newWorker", w.reliabilityScore == null);
            dist.add(row);
        }
        m.put("opportunityDistribution", dist);
        return m;
    }
}
