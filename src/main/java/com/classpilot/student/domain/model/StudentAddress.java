package com.classpilot.student.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "student_addresses")
public class StudentAddress {

    @Id
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_profile_id", nullable = false)
    private StudentProfile studentProfile;

    @Column(name = "address_type", nullable = false, length = 30)
    private String addressType;

    @Column(name = "line1", nullable = false, length = 200)
    private String line1;

    @Column(name = "line2", length = 200)
    private String line2;

    @Column(name = "city", nullable = false, length = 100)
    private String city;

    @Column(name = "state_or_province", nullable = false, length = 100)
    private String stateOrProvince;

    @Column(name = "postal_code", nullable = false, length = 20)
    private String postalCode;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "is_primary", nullable = false)
    private boolean primaryAddress;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected StudentAddress() {
    }

    public StudentAddress(
            StudentProfile studentProfile,
            String addressType,
            String line1,
            String line2,
            String city,
            String stateOrProvince,
            String postalCode,
            String countryCode,
            boolean primaryAddress) {
        this.studentProfile = studentProfile;
        this.addressType = addressType.trim().toUpperCase();
        this.line1 = line1.trim();
        this.line2 = line2 == null || line2.isBlank() ? null : line2.trim();
        this.city = city.trim();
        this.stateOrProvince = stateOrProvince.trim();
        this.postalCode = postalCode.trim();
        this.countryCode = countryCode.trim().toUpperCase();
        this.primaryAddress = primaryAddress;
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) id = UUID.randomUUID().toString();
        if (createdAt == null) createdAt = Instant.now();
    }

    public String getId() { return id; }
    public StudentProfile getStudentProfile() { return studentProfile; }
    public String getAddressType() { return addressType; }
    public String getLine1() { return line1; }
    public String getLine2() { return line2; }
    public String getCity() { return city; }
    public String getStateOrProvince() { return stateOrProvince; }
    public String getPostalCode() { return postalCode; }
    public String getCountryCode() { return countryCode; }
    public boolean isPrimaryAddress() { return primaryAddress; }
}
