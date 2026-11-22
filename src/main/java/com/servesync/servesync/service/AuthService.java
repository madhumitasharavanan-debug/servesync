package com.servesync.servesync.service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** BCrypt password hashing + simple in-memory bearer-token sessions (fine for a prototype). */
@Service
public class AuthService {
    public record Session(String role, Long id, String name) {}

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    public String hash(String raw) { return encoder.encode(raw); }
    public boolean matches(String raw, String hash) { return hash != null && encoder.matches(raw, hash); }

    public String login(Session s) {
        String token = UUID.randomUUID().toString();
        sessions.put(token, s);
        return token;
    }

    public Session require(String header, String... roles) {
        if (header == null || !header.startsWith("Bearer "))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in");
        Session s = sessions.get(header.substring(7));
        if (s == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session expired, please log in again");
        for (String r : roles) if (r.equals(s.role())) return s;
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed for your role");
    }
}
