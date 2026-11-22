package com.servesync.servesync.repository;

import com.servesync.servesync.entity.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    List<Booking> findByCustomerIdOrderByIdDesc(Long customerId);
    List<Booking> findByWorkerIdOrderByIdDesc(Long workerId);
    List<Booking> findByWorkerIdAndStatus(Long workerId, Status status);
    List<Booking> findByWorkerIdAndServiceDateAndStatusIn(Long workerId, LocalDate date, Collection<Status> statuses);
}
