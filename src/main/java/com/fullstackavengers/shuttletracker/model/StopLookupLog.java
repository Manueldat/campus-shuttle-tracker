package com.fullstackavengers.shuttletracker.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "stop_lookup_logs")
public class StopLookupLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "log_id")
    private Long logId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stop_id", nullable = false)
    private BusStop stop;

    @Column(name = "lookup_timestamp", nullable = false)
    private LocalDateTime lookupTimestamp;

    public StopLookupLog() {
    }

    public StopLookupLog(BusStop stop, LocalDateTime lookupTimestamp) {
        this.stop = stop;
        this.lookupTimestamp = lookupTimestamp;
    }

    @PrePersist
    protected void onCreate() {
        if (this.lookupTimestamp == null) {
            this.lookupTimestamp = LocalDateTime.now();
        }
    }

    public Long getLogId() {
        return logId;
    }

    public void setLogId(Long logId) {
        this.logId = logId;
    }

    public BusStop getStop() {
        return stop;
    }

    public void setStop(BusStop stop) {
        this.stop = stop;
    }

    public LocalDateTime getLookupTimestamp() {
        return lookupTimestamp;
    }

    public void setLookupTimestamp(LocalDateTime lookupTimestamp) {
        this.lookupTimestamp = lookupTimestamp;
    }
}
