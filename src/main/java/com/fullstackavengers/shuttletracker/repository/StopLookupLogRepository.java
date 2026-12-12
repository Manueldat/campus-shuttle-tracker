package com.fullstackavengers.shuttletracker.repository;

import com.fullstackavengers.shuttletracker.model.StopLookupLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StopLookupLogRepository extends JpaRepository<StopLookupLog, Long> {

    long countByStopStopId(Long stopId);

    List<StopLookupLog> findByStopStopIdOrderByLookupTimestampDesc(Long stopId);

    void deleteByStopStopId(Long stopId);
}
