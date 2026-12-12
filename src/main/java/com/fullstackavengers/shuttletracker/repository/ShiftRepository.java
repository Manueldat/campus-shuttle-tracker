package com.fullstackavengers.shuttletracker.repository;

import com.fullstackavengers.shuttletracker.model.Shift;
import com.fullstackavengers.shuttletracker.model.ShiftStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShiftRepository extends JpaRepository<Shift, Long> {

    List<Shift> findByStatus(ShiftStatus status);

    List<Shift> findByRouteRouteIdAndStatus(Long routeId, ShiftStatus status);

    Optional<Shift> findFirstByDriverUserIdAndStatus(Long driverId, ShiftStatus status);

    Optional<Shift> findFirstByBusBusIdAndStatus(Long busId, ShiftStatus status);

    boolean existsByBusBusIdAndStatus(Long busId, ShiftStatus status);

    boolean existsByDriverUserIdAndStatus(Long driverId, ShiftStatus status);

    boolean existsByRouteRouteIdAndStatus(Long routeId, ShiftStatus status);

    boolean existsByRouteRouteId(Long routeId);

    boolean existsByBusBusId(Long busId);

    boolean existsByDriverUserId(Long driverId);
}
