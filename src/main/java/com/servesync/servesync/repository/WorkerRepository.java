package com.servesync.servesync.repository;

import com.servesync.servesync.entity.*;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkerRepository extends JpaRepository<Worker, Long> {
    Optional<Worker> findByPhone(String phone);
    List<Worker> findByVerificationStatus(Verification status);
}
