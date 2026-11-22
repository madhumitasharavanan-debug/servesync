package com.servesync.servesync.repository;

import com.servesync.servesync.entity.ServiceRequest;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServiceRequestRepository extends JpaRepository<ServiceRequest, Long> {
    List<ServiceRequest> findByCustomerIdOrderByIdDesc(Long customerId);
}
