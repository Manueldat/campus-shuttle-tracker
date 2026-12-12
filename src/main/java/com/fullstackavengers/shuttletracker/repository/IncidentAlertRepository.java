package com.fullstackavengers.shuttletracker.repository;

import com.fullstackavengers.shuttletracker.model.IncidentAlert;
import com.fullstackavengers.shuttletracker.model.IncidentType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface IncidentAlertRepository extends JpaRepository<IncidentAlert, Long> {

    List<IncidentAlert> findByActiveTrueOrderByCreatedAtDesc();

    List<IncidentAlert> findByRouteRouteIdAndActiveTrue(Long routeId);

    boolean existsByRouteRouteIdAndActiveTrueAndIncidentTypeIn(Long routeId, Collection<IncidentType> types);

    List<IncidentAlert> findAllByOrderByCreatedAtDesc();

    boolean existsByReportedByUserId(Long userId);

    List<IncidentAlert> findByRouteRouteId(Long routeId);

    List<IncidentAlert> findByBusBusId(Long busId);
}
