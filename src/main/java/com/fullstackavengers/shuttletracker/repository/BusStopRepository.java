package com.fullstackavengers.shuttletracker.repository;

import com.fullstackavengers.shuttletracker.model.BusStop;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BusStopRepository extends JpaRepository<BusStop, Long> {

    List<BusStop> findAllByOrderByStopIdAsc();

    Optional<BusStop> findByStopName(String stopName);
}
