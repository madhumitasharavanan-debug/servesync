package com.servesync.servesync.controller;

import com.servesync.servesync.service.AuthService;
import com.servesync.servesync.service.AuthService.Session;
import com.servesync.servesync.service.BookingService;
import com.servesync.servesync.service.BookingService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {
    public record BookReq(@NotNull Long requestId, Long workerId) {}
    public record FeedbackReq(@Min(1) @Max(5) int overallRating, boolean onTime, boolean completedProperly,
                              @Min(1) @Max(5) int workerBehaviour, @Min(1) @Max(5) int serviceQuality,
                              @Size(max = 1000) String comments) {}

    private final BookingService service;
    private final AuthService auth;
    private static final String H = "Authorization";

    public BookingController(BookingService service, AuthService auth) { this.service = service; this.auth = auth; }

    @GetMapping("/mine")
    public List<BookingView> mine(@RequestHeader(value = H, required = false) String h) {
        return service.listFor(auth.require(h, "CUSTOMER", "WORKER"));
    }

    @PostMapping
    public BookingView book(@RequestHeader(value = H, required = false) String h, @Valid @RequestBody BookReq r) {
        return service.book(auth.require(h, "CUSTOMER").id(), r.requestId(), r.workerId());
    }

    @PostMapping("/{id}/accept")
    public BookingView accept(@RequestHeader(value = H, required = false) String h, @PathVariable Long id) {
        return service.respond(auth.require(h, "WORKER").id(), id, true);
    }

    @PostMapping("/{id}/reject")
    public BookingView reject(@RequestHeader(value = H, required = false) String h, @PathVariable Long id) {
        return service.respond(auth.require(h, "WORKER").id(), id, false);
    }

    @PostMapping("/{id}/start")
    public BookingView start(@RequestHeader(value = H, required = false) String h, @PathVariable Long id) {
        return service.start(auth.require(h, "WORKER").id(), id);
    }

    @PostMapping("/{id}/complete")
    public BookingView complete(@RequestHeader(value = H, required = false) String h, @PathVariable Long id) {
        return service.complete(auth.require(h, "WORKER").id(), id);
    }

    @PostMapping("/{id}/confirm")
    public BookingView confirm(@RequestHeader(value = H, required = false) String h, @PathVariable Long id) {
        return service.confirm(auth.require(h, "CUSTOMER").id(), id);
    }

    @PostMapping("/{id}/cancel")
    public BookingView cancel(@RequestHeader(value = H, required = false) String h, @PathVariable Long id) {
        Session s = auth.require(h, "CUSTOMER", "WORKER");
        return service.cancel(s, id);
    }

    @PostMapping("/{id}/pay")
    public BookingView pay(@RequestHeader(value = H, required = false) String h, @PathVariable Long id) {
        return service.pay(auth.require(h, "CUSTOMER").id(), id);
    }

    @PostMapping("/{id}/feedback")
    public BookingView feedback(@RequestHeader(value = H, required = false) String h, @PathVariable Long id, @Valid @RequestBody FeedbackReq f) {
        return service.feedback(auth.require(h, "CUSTOMER").id(), id,
                new FeedbackInput(f.overallRating(), f.onTime(), f.completedProperly(), f.workerBehaviour(), f.serviceQuality(), f.comments()));
    }
}
