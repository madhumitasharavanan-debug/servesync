package com.servesync.servesync.controller;

import com.servesync.servesync.entity.*;
import com.servesync.servesync.matching.Slots;
import com.servesync.servesync.repository.*;
import com.servesync.servesync.service.AuthService;
import com.servesync.servesync.service.AuthService.Session;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    public record CustomerReg(@NotBlank String name, @Pattern(regexp = "\\d{10}", message = "must be a 10-digit number") String phone,
                              @Size(min = 6, message = "must be at least 6 characters") String password, String area) {}
    public record WorkerReg(@NotBlank String name, @Pattern(regexp = "\\d{10}", message = "must be a 10-digit number") String phone,
                            @Size(min = 6, message = "must be at least 6 characters") String password,
                            @NotBlank String skill, @Min(0) int experienceYears, @NotBlank String serviceArea,
                            String availability, String qualificationNotes) {}
    public record Login(@NotBlank String role, @NotBlank String identifier, @NotBlank String password) {}

    private final CustomerRepository customers;
    private final WorkerRepository workers;
    private final AdminRepository admins;
    private final ServiceCategoryRepository categories;
    private final AuthService auth;

    public AuthController(CustomerRepository customers, WorkerRepository workers, AdminRepository admins,
                          ServiceCategoryRepository categories, AuthService auth) {
        this.customers = customers; this.workers = workers; this.admins = admins; this.categories = categories; this.auth = auth;
    }

    @PostMapping("/register/customer")
    public Map<String, Object> registerCustomer(@Valid @RequestBody CustomerReg r) {
        if (customers.findByPhone(r.phone()).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Phone already registered");
        Customer c = new Customer();
        c.name = r.name().trim(); c.phone = r.phone(); c.passwordHash = auth.hash(r.password()); c.area = r.area();
        customers.save(c);
        return Map.of("id", c.id, "message", "Registered");
    }

    /** Worker starts as PENDING with reliability NOT RATED YET; certificates are optional. */
    @PostMapping("/register/worker")
    public Map<String, Object> registerWorker(@Valid @RequestBody WorkerReg r) {
        if (workers.findByPhone(r.phone()).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Phone already registered");
        ServiceCategory cat = categories.findByNameIgnoreCase(r.skill().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown skill / service"));
        Worker w = new Worker();
        w.name = r.name().trim(); w.phone = r.phone(); w.passwordHash = auth.hash(r.password());
        w.skill = cat.name; w.experienceYears = r.experienceYears(); w.serviceArea = r.serviceArea().trim();
        w.availability = Slots.normalize(r.availability()); w.qualificationNotes = r.qualificationNotes();
        w.verificationStatus = Verification.PENDING;
        w.reliabilityScore = null;
        workers.save(w);
        return Map.of("id", w.id, "status", w.verificationStatus.name());
    }

    @PostMapping("/login")
    public Map<String, Object> login(@Valid @RequestBody Login l) {
        Supplier<ResponseStatusException> bad = () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        String role = l.role().toUpperCase();
        Long id; String name;
        switch (role) {
            case "CUSTOMER" -> {
                Customer c = customers.findByPhone(l.identifier().trim()).filter(x -> auth.matches(l.password(), x.passwordHash)).orElseThrow(bad);
                id = c.id; name = c.name;
            }
            case "WORKER" -> {
                Worker w = workers.findByPhone(l.identifier().trim()).filter(x -> auth.matches(l.password(), x.passwordHash)).orElseThrow(bad);
                id = w.id; name = w.name;
            }
            case "ADMIN" -> {
                Admin a = admins.findByUsername(l.identifier().trim()).filter(x -> auth.matches(l.password(), x.passwordHash)).orElseThrow(bad);
                id = a.id; name = a.name;
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown role");
        }
        String token = auth.login(new Session(role, id, name));
        return Map.of("token", token, "role", role, "id", id, "name", name);
    }
}
