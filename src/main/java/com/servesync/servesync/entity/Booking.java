package com.servesync.servesync.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
public class Booking {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public Long requestId;
    public Long customerId;
    public Long workerId;
    public String serviceName;
    public String location;
    public LocalDate serviceDate;
    public String preferredTime;
    @Enumerated(EnumType.STRING) public Status status = Status.BOOKED;
    /** prototype payment status: PENDING / PAID */
    public String paymentStatus = "PENDING";
    public LocalDateTime scheduledCompletion;
    public LocalDateTime actualCompletion;
    public boolean workerMarkedComplete;
    /** automatic on-time result (actual <= scheduled) */
    public Boolean onTime;
    public boolean opportunityBooking;
    public LocalDateTime createdAt = LocalDateTime.now();
}
