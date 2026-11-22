package com.servesync.servesync.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "service_category")
public class ServiceCategory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(unique = true) public String name;
    public String description;
}
