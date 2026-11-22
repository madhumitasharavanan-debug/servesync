package com.servesync.servesync.controller;

import com.servesync.servesync.entity.*;
import com.servesync.servesync.matching.MatchingService;
import com.servesync.servesync.matching.MatchingService.Candidate;
import com.servesync.servesync.repository.*;
import com.servesync.servesync.service.AuthService;
import com.servesync.servesync.service.AuthService.Session;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class RequestController {
    public record RequestDto(@NotBlank String serviceName, @Size(max = 1000) String description, @NotBlank String location,
                             @NotNull LocalDate serviceDate,
                             @Pattern(regexp = "(?i)MORNING|AFTERNOON|EVENING", message = "must be MORNING, AFTERNOON or EVENING") String preferredTime) {}

    private final ServiceCategoryRepository categories;
    private final ServiceRequestRepository requests;
    private final MatchingService matching;
    private final AuthService auth;

    public RequestController(ServiceCategoryRepository categories, ServiceRequestRepository requests, MatchingService matching, AuthService auth) {
        this.categories = categories; this.requests = requests; this.matching = matching; this.auth = auth;
    }

    @GetMapping("/services")
    public List<ServiceCategory> services() { return categories.findAll(); }

    /** Creates a unique Service Request ID and immediately runs the matching process. */
    @PostMapping("/requests")
    @Transactional
    public Map<String, Object> create(@RequestHeader(value = "Authorization", required = false) String h, @Valid @RequestBody RequestDto d) {
        Session s = auth.require(h, "CUSTOMER");
        ServiceCategory cat = categories.findByNameIgnoreCase(d.serviceName().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown service"));
        if (d.serviceDate().isBefore(LocalDate.now())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date cannot be in the past");
        ServiceRequest r = new ServiceRequest();
        r.code = "SR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        r.customerId = s.id(); r.serviceName = cat.name; r.description = d.description();
        r.location = d.location().trim(); r.serviceDate = d.serviceDate(); r.preferredTime = d.preferredTime().toUpperCase();
        requests.save(r);
        List<Candidate> ranking = matching.rank(r);
        r.rankingJson = matching.toJson(ranking);
        r.status = ranking.isEmpty() ? Status.NO_WORKER_AVAILABLE : Status.MATCHED;
        requests.save(r);
        return Map.of("request", r, "recommendations", ranking);
    }

    @GetMapping("/requests/mine")
    public List<Map<String, Object>> mine(@RequestHeader(value = "Authorization", required = false) String h) {
        Session s = auth.require(h, "CUSTOMER");
        return requests.findByCustomerIdOrderByIdDesc(s.id()).stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("request", r);
            m.put("recommendations", r.status == Status.MATCHED ? matching.fromJson(r.rankingJson) : List.of());
            return m;
        }).toList();
    }
}
