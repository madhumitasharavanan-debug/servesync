package com.servesync.servesync.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class Worker {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String name;
    @Column(unique = true) public String phone;
    @JsonIgnore public String passwordHash;
    public String skill;
    public int experienceYears;
    /** comma separated areas, e.g. "Erode, Perundurai" */
    public String serviceArea;
    /** comma separated slots: MORNING, AFTERNOON, EVENING */
    public String availability = "MORNING,AFTERNOON,EVENING";
    public boolean available = true;
    @Enumerated(EnumType.STRING) public Verification verificationStatus = Verification.PENDING;
    @Column(length = 1000) public String qualificationNotes;
    /** null = NOT RATED YET (never an artificial 100) */
    public Double reliabilityScore;
    public int completedJobs;
    public int cancelledJobs;
    public LocalDateTime createdAt = LocalDateTime.now();

    public String getReliabilityLabel() {
        return reliabilityScore == null ? "NOT RATED YET" : String.valueOf(reliabilityScore);
    }
}
