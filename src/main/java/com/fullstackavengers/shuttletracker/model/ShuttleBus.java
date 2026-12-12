package com.fullstackavengers.shuttletracker.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "shuttle_buses")
public class ShuttleBus {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "bus_id")
    private Long busId;

    @Column(name = "plate_number", nullable = false, unique = true, length = 30)
    private String plateNumber;

    @Column(name = "bus_code", nullable = false, unique = true, length = 30)
    private String busCode;

    @Column(name = "current_lat")
    private Double currentLat;

    @Column(name = "current_lng")
    private Double currentLng;

    @Column(name = "avg_speed_kmh", nullable = false)
    private Double avgSpeedKmh = 25.0;

    @Enumerated(EnumType.STRING)
    @Column(name = "crowding_level", nullable = false, length = 20)
    private CrowdingLevel crowdingLevel = CrowdingLevel.LOW;

    @Column(name = "last_updated_at")
    private LocalDateTime lastUpdatedAt;

    public ShuttleBus() {
    }

    public ShuttleBus(String plateNumber, String busCode, Double currentLat, Double currentLng,
                      Double avgSpeedKmh, CrowdingLevel crowdingLevel) {
        this.plateNumber = plateNumber;
        this.busCode = busCode;
        this.currentLat = currentLat;
        this.currentLng = currentLng;
        this.avgSpeedKmh = avgSpeedKmh;
        this.crowdingLevel = crowdingLevel;
        this.lastUpdatedAt = LocalDateTime.now();
    }

    @PrePersist
    protected void onCreate() {
        if (this.lastUpdatedAt == null) {
            this.lastUpdatedAt = LocalDateTime.now();
        }
        if (this.crowdingLevel == null) {
            this.crowdingLevel = CrowdingLevel.LOW;
        }
        if (this.avgSpeedKmh == null) {
            this.avgSpeedKmh = 25.0;
        }
    }

    public Long getBusId() {
        return busId;
    }

    public void setBusId(Long busId) {
        this.busId = busId;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public void setPlateNumber(String plateNumber) {
        this.plateNumber = plateNumber;
    }

    public String getBusCode() {
        return busCode;
    }

    public void setBusCode(String busCode) {
        this.busCode = busCode;
    }

    public Double getCurrentLat() {
        return currentLat;
    }

    public void setCurrentLat(Double currentLat) {
        this.currentLat = currentLat;
    }

    public Double getCurrentLng() {
        return currentLng;
    }

    public void setCurrentLng(Double currentLng) {
        this.currentLng = currentLng;
    }

    public Double getAvgSpeedKmh() {
        return avgSpeedKmh;
    }

    public void setAvgSpeedKmh(Double avgSpeedKmh) {
        this.avgSpeedKmh = avgSpeedKmh;
    }

    public CrowdingLevel getCrowdingLevel() {
        return crowdingLevel;
    }

    public void setCrowdingLevel(CrowdingLevel crowdingLevel) {
        this.crowdingLevel = crowdingLevel;
    }

    public LocalDateTime getLastUpdatedAt() {
        return lastUpdatedAt;
    }

    public void setLastUpdatedAt(LocalDateTime lastUpdatedAt) {
        this.lastUpdatedAt = lastUpdatedAt;
    }
}
