package com.fullstackavengers.shuttletracker.repository;

import com.fullstackavengers.shuttletracker.model.Schedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ScheduleRepository extends JpaRepository<Schedule, Long> {

    List<Schedule> findByRouteRouteIdOrderByDepartureTimeAsc(Long routeId);

    List<Schedule> findByRouteRouteIdAndDayTypeOrderByDepartureTimeAsc(Long routeId, String dayType);

    void deleteByRouteRouteId(Long routeId);
}
