package com.fullstackavengers.shuttletracker.repository;

import com.fullstackavengers.shuttletracker.model.Route;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RouteRepository extends JpaRepository<Route, Long> {

    List<Route> findByActiveTrue();

    Optional<Route> findByRouteCode(String routeCode);

    boolean existsByRouteCode(String routeCode);
}
