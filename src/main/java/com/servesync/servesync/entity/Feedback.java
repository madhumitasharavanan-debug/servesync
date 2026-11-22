package com.servesync.servesync.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class Feedback {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(unique = true) public Long bookingId;
    public Long workerId;
    public Long customerId;
    public int overallRating;
    public boolean onTime;
    public boolean completedProperly;
    public int workerBehaviour;
    public int serviceQuality;
    @Column(length = 1000) public String comments;
    public LocalDateTime createdAt = LocalDateTime.now();
}
