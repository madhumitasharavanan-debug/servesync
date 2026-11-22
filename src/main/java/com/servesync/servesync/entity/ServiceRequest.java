package com.servesync.servesync.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "service_request")
public class ServiceRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(unique = true) public String code;
    public Long customerId;
    public String serviceName;
    @Column(length = 1000) public String description;
    public String location;
    public LocalDate serviceDate;
    public String preferredTime;
    @Enumerated(EnumType.STRING) public Status status = Status.REQUESTED;
    /** ranked eligible workers (JSON) produced by the matching engine */
    @JsonIgnore @Column(columnDefinition = "TEXT") public String rankingJson;
    @JsonIgnore public String triedWorkerIds = "";
    public LocalDateTime createdAt = LocalDateTime.now();
}
