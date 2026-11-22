package com.servesync.servesync.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class Customer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String name;
    @Column(unique = true) public String phone;
    @JsonIgnore public String passwordHash;
    public String area;
    public LocalDateTime createdAt = LocalDateTime.now();
}
