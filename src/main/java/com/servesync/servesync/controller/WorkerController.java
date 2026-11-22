package com.servesync.servesync.controller;

import com.servesync.servesync.entity.Worker;
import com.servesync.servesync.matching.Slots;
import com.servesync.servesync.repository.*;
import com.servesync.servesync.service.AuthService;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/worker")
public class WorkerController {
    public record WorkerUpdate(String serviceArea, String availability, Boolean available, Integer experienceYears) {}

    private final WorkerRepository workers;
    private final FeedbackRepository feedbacks;
    private final AuthService auth;

    public WorkerController(WorkerRepository workers, FeedbackRepository feedbacks, AuthService auth) {
        this.workers = workers; this.feedbacks = feedbacks; this.auth = auth;
    }

    private Worker me(String h) {
        Long id = auth.require(h, "WORKER").id();
        return workers.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Worker not found"));
    }

    @GetMapping("/me")
    public Map<String, Object> profile(@RequestHeader(value = "Authorization", required = false) String h) {
        Worker w = me(h);
        return Map.of("worker", w, "feedback", feedbacks.findByWorkerIdOrderByIdDesc(w.id).stream().limit(10).toList());
    }

    @PutMapping("/me")
    public Worker update(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody WorkerUpdate u) {
        Worker w = me(h);
        if (u.serviceArea() != null && !u.serviceArea().isBlank()) w.serviceArea = u.serviceArea().trim();
        if (u.availability() != null) w.availability = Slots.normalize(u.availability());
        if (u.available() != null) w.available = u.available();
        if (u.experienceYears() != null && u.experienceYears() >= 0) w.experienceYears = u.experienceYears();
        return workers.save(w);
    }
}
