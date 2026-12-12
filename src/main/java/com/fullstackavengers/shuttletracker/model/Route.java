package com.fullstackavengers.shuttletracker.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "routes")
public class Route {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "route_id")
    private Long routeId;

    @Column(name = "route_code", nullable = false, unique = true, length = 30)
    private String routeCode;

    @Column(name = "route_name", nullable = false, length = 150)
    private String routeName;

    @Column(name = "color_hex", nullable = false, length = 20)
    private String colorHex;

    @Column(name = "polyline_geojson", columnDefinition = "TEXT")
    private String polylineGeojson;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    public Route() {
    }

    public Route(String routeCode, String routeName, String colorHex, String polylineGeojson, boolean active) {
        this.routeCode = routeCode;
        this.routeName = routeName;
        this.colorHex = colorHex;
        this.polylineGeojson = polylineGeojson;
        this.active = active;
    }

    public Long getRouteId() {
        return routeId;
    }

    public void setRouteId(Long routeId) {
        this.routeId = routeId;
    }

    public String getRouteCode() {
        return routeCode;
    }

    public void setRouteCode(String routeCode) {
        this.routeCode = routeCode;
    }

    public String getRouteName() {
        return routeName;
    }

    public void setRouteName(String routeName) {
        this.routeName = routeName;
    }

    public String getColorHex() {
        return colorHex;
    }

    public void setColorHex(String colorHex) {
        this.colorHex = colorHex;
    }

    public String getPolylineGeojson() {
        return polylineGeojson;
    }

    public void setPolylineGeojson(String polylineGeojson) {
        this.polylineGeojson = polylineGeojson;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
