package com.fullstackavengers.shuttletracker.repository;

import com.fullstackavengers.shuttletracker.model.ShuttleBus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ShuttleBusRepository extends JpaRepository<ShuttleBus, Long> {

    Optional<ShuttleBus> findByBusCode(String busCode);

    Optional<ShuttleBus> findByPlateNumber(String plateNumber);

    boolean existsByBusCode(String busCode);

    boolean existsByPlateNumber(String plateNumber);
}
