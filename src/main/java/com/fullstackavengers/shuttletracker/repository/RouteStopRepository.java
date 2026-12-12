package com.fullstackavengers.shuttletracker.repository;

import com.fullstackavengers.shuttletracker.model.RouteStop;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RouteStopRepository extends JpaRepository<RouteStop, Long> {

    List<RouteStop> findByRouteRouteIdOrderByStopSequenceAsc(Long routeId);

    List<RouteStop> findByStopStopId(Long stopId);

    void deleteByRouteRouteId(Long routeId);

    void deleteByStopStopId(Long stopId);
}
