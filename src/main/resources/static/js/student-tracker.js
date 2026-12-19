(() => {
    'use strict';

    const STORAGE_KEYS = {
        ROUTES: 'cst_cached_routes',
        ALERTS: 'cst_cached_alerts',
        FAVORITES: 'cst_favorite_stops',
        RECENT: 'cst_recent_stops',
        LAST_SYNC: 'cst_last_sync',
        ETA_PREFIX: 'cst_cached_eta_'
    };

    const OU_CENTER = [10.7654, 106.6928];
    const DEFAULT_ZOOM = 12;

    const state = {
        routes: [],
        stopsById: new Map(),
        alerts: [],
        shuttles: new Map(), // busId -> ShuttlePositionDto
        selectedRouteId: 'ALL',
        selectedStopId: null,
        searchQuery: '',
        favorites: loadJson(STORAGE_KEYS.FAVORITES, []),
        recentStops: loadJson(STORAGE_KEYS.RECENT, []),
        offlineMode: !navigator.onLine,
        stompClient: null,
        reconnectTimer: null,
        etaRefreshTimer: null
    };

    const mapLayers = {
        map: null,
        routeLayerGroup: null,
        stopLayerGroup: null,
        busLayerGroup: null,
        busMarkers: new Map(), // busId -> Leaflet marker
        stopMarkers: new Map() // stopId -> Leaflet circleMarker
    };

    const dom = {};

    document.addEventListener('DOMContentLoaded', init);

    function init() {
        cacheDom();
        initMap();
        bindEvents();
        updateOfflineUI(!navigator.onLine);
        loadInitialData().then(() => {
            if (navigator.onLine) {
                connectWebSocket();
            }
        });
    }

    function cacheDom() {
        dom.wsStatusBadge = document.getElementById('wsStatusBadge');
        dom.offlineBanner = document.getElementById('offlineBanner');
        dom.lastSyncText = document.getElementById('lastSyncText');
        dom.retryConnectBtn = document.getElementById('retryConnectBtn');
        dom.alertsSection = document.getElementById('alertsSection');
        dom.alertsList = document.getElementById('alertsList');
        dom.routeFilter = document.getElementById('routeFilter');
        dom.routeChips = document.getElementById('routeChips');
        dom.recenterMapBtn = document.getElementById('recenterMapBtn');
        dom.detailStopTitle = document.getElementById('detailStopTitle');
        dom.detailPinBtn = document.getElementById('detailPinBtn');
        dom.refreshEtaBtn = document.getElementById('refreshEtaBtn');
        dom.stopDetailPlaceholder = document.getElementById('stopDetailPlaceholder');
        dom.stopDetailContent = document.getElementById('stopDetailContent');
        dom.detailStopMeta = document.getElementById('detailStopMeta');
        dom.etaOfflineNotice = document.getElementById('etaOfflineNotice');
        dom.etaList = document.getElementById('etaList');
        dom.timetableList = document.getElementById('timetableList');
        dom.favoriteCountBadge = document.getElementById('favoriteCountBadge');
        dom.favoriteStopsList = document.getElementById('favoriteStopsList');
        dom.stopSearchInput = document.getElementById('stopSearchInput');
        dom.recentStopsWrapper = document.getElementById('recentStopsWrapper');
        dom.recentStopsList = document.getElementById('recentStopsList');
        dom.allStopsList = document.getElementById('allStopsList');
    }

    function initMap() {
        mapLayers.map = L.map('map').setView(OU_CENTER, DEFAULT_ZOOM);
        L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
            maxZoom: 19,
            attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
        }).addTo(mapLayers.map);

        mapLayers.routeLayerGroup = L.layerGroup().addTo(mapLayers.map);
        mapLayers.stopLayerGroup = L.layerGroup().addTo(mapLayers.map);
        mapLayers.busLayerGroup = L.layerGroup().addTo(mapLayers.map);
    }

    function bindEvents() {
        dom.routeFilter.addEventListener('change', (e) => {
            setRouteFilter(e.target.value);
        });

        dom.stopSearchInput.addEventListener('input', (e) => {
            state.searchQuery = e.target.value.trim().toLowerCase();
            renderAllStops();
        });

        dom.recenterMapBtn.addEventListener('click', () => {
            fitMapToVisibleRoutes();
        });

        dom.detailPinBtn.addEventListener('click', () => {
            if (state.selectedStopId != null) {
                toggleFavorite(state.selectedStopId);
            }
        });

        dom.refreshEtaBtn.addEventListener('click', () => {
            if (state.selectedStopId != null) {
                fetchAndRenderEta(state.selectedStopId);
            }
        });

        dom.retryConnectBtn.addEventListener('click', () => {
            loadInitialData().then(() => connectWebSocket());
        });

        window.addEventListener('offline', () => {
            updateOfflineUI(true);
            disconnectWebSocket();
        });

        window.addEventListener('online', () => {
            updateOfflineUI(false);
            loadInitialData().then(() => {
                connectWebSocket();
                if (state.selectedStopId != null) {
                    fetchAndRenderEta(state.selectedStopId);
                }
            });
        });
    }

    async function loadInitialData() {
        try {
            const [routesRes, alertsRes, shuttlesRes] = await Promise.all([
                fetch('/api/public/routes', { cache: 'no-store' }),
                fetch('/api/public/alerts', { cache: 'no-store' }),
                fetch('/api/public/shuttles', { cache: 'no-store' })
            ]);

            if (!routesRes.ok) {
                throw new Error('Failed to load routes: ' + routesRes.status);
            }

            const routes = await routesRes.json();
            const alerts = alertsRes.ok ? await alertsRes.json() : [];
            const shuttles = shuttlesRes.ok ? await shuttlesRes.json() : [];

            state.routes = routes;
            state.alerts = alerts;
            state.shuttles.clear();
            shuttles.forEach(s => state.shuttles.set(s.busId, s));

            saveJson(STORAGE_KEYS.ROUTES, routes);
            saveJson(STORAGE_KEYS.ALERTS, alerts);
            localStorage.setItem(STORAGE_KEYS.LAST_SYNC, new Date().toISOString());

            updateOfflineUI(false);
            rebuildStopsIndex();
            renderAll();
            fitMapToVisibleRoutes();
        } catch (err) {
            console.warn('Network unavailable, switching to localStorage cache:', err);
            updateOfflineUI(true);
            state.routes = loadJson(STORAGE_KEYS.ROUTES, []);
            state.alerts = loadJson(STORAGE_KEYS.ALERTS, []);
            rebuildStopsIndex();
            renderAll();
            fitMapToVisibleRoutes();
        }
    }

    function rebuildStopsIndex() {
        state.stopsById.clear();
        state.routes.forEach(route => {
            (route.stops || []).forEach(stop => {
                if (!state.stopsById.has(stop.stopId)) {
                    state.stopsById.set(stop.stopId, {
                        stopId: stop.stopId,
                        stopName: stop.stopName,
                        latitude: stop.latitude,
                        longitude: stop.longitude,
                        routes: []
                    });
                }
                const entry = state.stopsById.get(stop.stopId);
                if (!entry.routes.some(r => r.routeId === route.routeId)) {
                    entry.routes.push(route);
                }
            });
        });
    }

    function renderAll() {
        renderAlerts();
        renderRouteControls();
        renderMapRoutesAndStops();
        renderBusMarkers();
        renderFavoriteStops();
        renderRecentStops();
        renderAllStops();
        if (state.selectedStopId != null && state.stopsById.has(state.selectedStopId)) {
            renderStopDetailHeader(state.stopsById.get(state.selectedStopId));
            renderStopTimetable(state.stopsById.get(state.selectedStopId));
        }
    }

    function renderAlerts() {
        const activeAlerts = (state.alerts || []).filter(a => a.active !== false);
        if (activeAlerts.length === 0) {
            dom.alertsSection.classList.add('d-none');
            dom.alertsList.innerHTML = '';
            return;
        }

        dom.alertsSection.classList.remove('d-none');
        dom.alertsList.innerHTML = activeAlerts.map(alert => {
            const isDanger = alert.incidentType === 'BREAKDOWN' || alert.incidentType === 'TRAFFIC_JAM';
            const cls = isDanger ? 'alert-danger' : (alert.incidentType === 'DETOUR' ? 'alert-warning' : 'alert-info');
            const badge = alert.routeCode ? `<span class="badge text-bg-dark me-1">${escapeHtml(alert.routeCode)}</span>` : '';
            const typeLabel = formatIncidentType(alert.incidentType);
            return `
                <div class="alert ${cls} py-2 px-3 mb-0 d-flex flex-wrap align-items-center justify-content-between gap-2 shadow-sm small" role="alert">
                    <div>
                        <i class="bi bi-exclamation-octagon-fill me-1"></i>
                        ${badge}
                        <strong class="me-1">[${escapeHtml(typeLabel)}] ${escapeHtml(alert.title || '')}</strong>
                        ${alert.remarks ? `<span class="text-body-secondary">— ${escapeHtml(alert.remarks)}</span>` : ''}
                    </div>
                    <span class="text-muted">${formatTime(alert.createdAt)}</span>
                </div>
            `;
        }).join('');
    }

    function renderRouteControls() {
        const currentVal = String(state.selectedRouteId);
        dom.routeFilter.innerHTML = '<option value="ALL">Tất cả tuyến đang hoạt động</option>' +
            state.routes.map(r => `<option value="${r.routeId}">${escapeHtml(r.routeCode)} — ${escapeHtml(r.routeName)}</option>`).join('');
        dom.routeFilter.value = currentVal;

        const allActive = currentVal === 'ALL' ? 'active' : '';
        let chipsHtml = `
            <button type="button" class="badge rounded-pill text-bg-secondary border-0 py-2 px-3 route-chip ${allActive}" data-route-id="ALL">
                Tất cả (${state.routes.length})
            </button>
        `;
        state.routes.forEach(r => {
            const isActive = currentVal === String(r.routeId) ? 'active' : '';
            const color = r.colorHex || '#2563EB';
            chipsHtml += `
                <button type="button" class="badge rounded-pill border-0 py-2 px-3 route-chip ${isActive}"
                        style="background-color: ${escapeHtml(color)}; color: #fff;"
                        data-route-id="${r.routeId}">
                    ${escapeHtml(r.routeCode)}
                </button>
            `;
        });
        dom.routeChips.innerHTML = chipsHtml;
        dom.routeChips.querySelectorAll('.route-chip').forEach(btn => {
            btn.addEventListener('click', () => setRouteFilter(btn.dataset.routeId));
        });
    }

    function setRouteFilter(routeId) {
        state.selectedRouteId = routeId;
        renderRouteControls();
        renderMapRoutesAndStops();
        renderBusMarkers();
        renderAllStops();
        fitMapToVisibleRoutes();
    }

    function getVisibleRoutes() {
        if (state.selectedRouteId === 'ALL') {
            return state.routes;
        }
        return state.routes.filter(r => String(r.routeId) === String(state.selectedRouteId));
    }

    function renderMapRoutesAndStops() {
        mapLayers.routeLayerGroup.clearLayers();
        mapLayers.stopLayerGroup.clearLayers();
        mapLayers.stopMarkers.clear();

        const visibleRoutes = getVisibleRoutes();
        const visibleStopIds = new Set();

        visibleRoutes.forEach(route => {
            const color = route.colorHex || '#2563EB';
            let latLngs = parseGeoJsonPolyline(route.polylineGeojson);
            if (!latLngs.length && route.stops && route.stops.length > 0) {
                latLngs = route.stops.map(s => [s.latitude, s.longitude]);
            }
            if (latLngs.length > 1) {
                L.polyline(latLngs, {
                    color: color,
                    weight: 5,
                    opacity: 0.8
                }).bindTooltip(`${escapeHtml(route.routeCode)}: ${escapeHtml(route.routeName)}`, { sticky: true })
                  .addTo(mapLayers.routeLayerGroup);
            }

            (route.stops || []).forEach(s => visibleStopIds.add(s.stopId));
        });

        visibleStopIds.forEach(stopId => {
            const stop = state.stopsById.get(stopId);
            if (!stop) return;

            const isFav = state.favorites.includes(stop.stopId);
            const isSelected = state.selectedStopId === stop.stopId;
            const marker = L.circleMarker([stop.latitude, stop.longitude], {
                radius: isSelected ? 10 : 7,
                fillColor: isFav ? '#f59e0b' : '#ffffff',
                color: isSelected ? '#dc2626' : '#1d4ed8',
                weight: 3,
                opacity: 1,
                fillOpacity: 1
            }).addTo(mapLayers.stopLayerGroup);

            marker.bindTooltip(escapeHtml(stop.stopName), { direction: 'top', offset: [0, -8] });
            marker.on('click', () => selectStop(stop.stopId, false));
            mapLayers.stopMarkers.set(stop.stopId, marker);
        });
    }

    function renderBusMarkers() {
        mapLayers.busLayerGroup.clearLayers();
        mapLayers.busMarkers.clear();

        state.shuttles.forEach(shuttle => {
            if (shuttle.status === 'ENDED') return;
            if (state.selectedRouteId !== 'ALL' && String(shuttle.routeId) !== String(state.selectedRouteId)) {
                return;
            }
            upsertBusMarker(shuttle);
        });
    }

    function upsertBusMarker(shuttle) {
        if (!shuttle || shuttle.busId == null) return;

        if (shuttle.status === 'ENDED') {
            const existing = mapLayers.busMarkers.get(shuttle.busId);
            if (existing) {
                mapLayers.busLayerGroup.removeLayer(existing);
                mapLayers.busMarkers.delete(shuttle.busId);
            }
            return;
        }

        if (state.selectedRouteId !== 'ALL' && String(shuttle.routeId) !== String(state.selectedRouteId)) {
            const existing = mapLayers.busMarkers.get(shuttle.busId);
            if (existing) {
                mapLayers.busLayerGroup.removeLayer(existing);
                mapLayers.busMarkers.delete(shuttle.busId);
            }
            return;
        }

        const crowding = shuttle.crowdingLevel || 'LOW';
        const icon = L.divIcon({
            className: '',
            html: `<div class="bus-marker-badge crowding-${escapeHtml(crowding)}">
                       <i class="bi bi-bus-front-fill"></i>
                       <span>${escapeHtml(shuttle.busCode)}</span>
                   </div>`,
            iconSize: [90, 28],
            iconAnchor: [45, 14]
        });

        const popupHtml = `
            <div class="small">
                <div class="fw-bold">${escapeHtml(shuttle.busCode)} (${escapeHtml(shuttle.routeCode || '')})</div>
                <div>Mức đông: <span class="badge crowding-${escapeHtml(crowding)}">${escapeHtml(crowding)}</span></div>
                <div class="text-muted">Trạng thái: ${escapeHtml(shuttle.status || 'ACTIVE')}</div>
            </div>
        `;

        const existing = mapLayers.busMarkers.get(shuttle.busId);
        if (existing) {
            existing.setLatLng([shuttle.lat, shuttle.lng]);
            existing.setIcon(icon);
            existing.setPopupContent(popupHtml);
        } else {
            const marker = L.marker([shuttle.lat, shuttle.lng], { icon: icon, zIndexOffset: 1000 })
                .bindPopup(popupHtml)
                .addTo(mapLayers.busLayerGroup);
            mapLayers.busMarkers.set(shuttle.busId, marker);
        }
    }

    function fitMapToVisibleRoutes() {
        const coords = [];
        getVisibleRoutes().forEach(r => {
            (r.stops || []).forEach(s => coords.push([s.latitude, s.longitude]));
        });
        if (coords.length > 0) {
            mapLayers.map.fitBounds(coords, { padding: [35, 35], maxZoom: 15 });
        } else {
            mapLayers.map.setView(OU_CENTER, DEFAULT_ZOOM);
        }
    }

    function renderFavoriteStops() {
        const favStops = state.favorites
            .map(id => state.stopsById.get(id))
            .filter(Boolean);

        dom.favoriteCountBadge.textContent = String(favStops.length);

        if (favStops.length === 0) {
            dom.favoriteStopsList.innerHTML = '<div class="list-group-item text-muted text-center py-2">Bấm ngôi sao (☆) ở bất kỳ trạm nào để ghim nhanh.</div>';
            return;
        }

        dom.favoriteStopsList.innerHTML = favStops.map(stop => renderStopListItemHtml(stop)).join('');
        bindStopListHandlers(dom.favoriteStopsList);
    }

    function renderRecentStops() {
        const recent = state.recentStops
            .map(id => state.stopsById.get(id))
            .filter(Boolean);

        if (recent.length === 0) {
            dom.recentStopsWrapper.classList.add('d-none');
            dom.recentStopsList.innerHTML = '';
            return;
        }

        dom.recentStopsWrapper.classList.remove('d-none');
        dom.recentStopsList.innerHTML = recent.map(stop => `
            <button type="button" class="btn btn-outline-secondary btn-sm py-0 px-2 recent-stop-btn" data-stop-id="${stop.stopId}">
                ${escapeHtml(stop.stopName)}
            </button>
        `).join('');

        dom.recentStopsList.querySelectorAll('.recent-stop-btn').forEach(btn => {
            btn.addEventListener('click', () => selectStop(Number(btn.dataset.stopId), true));
        });
    }

    function renderAllStops() {
        const visibleStopIds = new Set();
        getVisibleRoutes().forEach(r => (r.stops || []).forEach(s => visibleStopIds.add(s.stopId)));

        const stops = Array.from(visibleStopIds)
            .map(id => state.stopsById.get(id))
            .filter(Boolean)
            .filter(stop => !state.searchQuery || stop.stopName.toLowerCase().includes(state.searchQuery));

        if (stops.length === 0) {
            dom.allStopsList.innerHTML = '<div class="list-group-item text-muted text-center py-3">Không tìm thấy trạm phù hợp.</div>';
            return;
        }

        dom.allStopsList.innerHTML = stops.map(stop => renderStopListItemHtml(stop)).join('');
        bindStopListHandlers(dom.allStopsList);
    }

    function renderStopListItemHtml(stop) {
        const isFav = state.favorites.includes(stop.stopId);
        const isSelected = state.selectedStopId === stop.stopId;
        const routeBadges = stop.routes.map(r =>
            `<span class="badge me-1" style="background-color:${escapeHtml(r.colorHex || '#2563EB')}">${escapeHtml(r.routeCode)}</span>`
        ).join('');

        return `
            <div class="list-group-item d-flex align-items-center justify-content-between gap-2 stop-item ${isSelected ? 'selected' : ''}"
                 data-stop-id="${stop.stopId}">
                <div class="flex-grow-1">
                    <div class="fw-semibold">${escapeHtml(stop.stopName)}</div>
                    <div class="mt-1">${routeBadges}</div>
                </div>
                <button type="button" class="stop-pin-btn ${isFav ? 'text-warning' : 'text-secondary'}"
                        data-pin-stop-id="${stop.stopId}"
                        title="${isFav ? 'Bỏ ghim yêu thích' : 'Ghim trạm yêu thích'}">
                    <i class="bi ${isFav ? 'bi-star-fill' : 'bi-star'}"></i>
                </button>
            </div>
        `;
    }

    function bindStopListHandlers(container) {
        container.querySelectorAll('.stop-item').forEach(item => {
            item.addEventListener('click', (e) => {
                if (e.target.closest('.stop-pin-btn')) return;
                selectStop(Number(item.dataset.stopId), true);
            });
        });
        container.querySelectorAll('.stop-pin-btn').forEach(btn => {
            btn.addEventListener('click', (e) => {
                e.stopPropagation();
                toggleFavorite(Number(btn.dataset.pinStopId));
            });
        });
    }

    function toggleFavorite(stopId) {
        const idx = state.favorites.indexOf(stopId);
        if (idx >= 0) {
            state.favorites.splice(idx, 1);
        } else {
            state.favorites.unshift(stopId);
        }
        saveJson(STORAGE_KEYS.FAVORITES, state.favorites);
        renderFavoriteStops();
        renderAllStops();
        renderMapRoutesAndStops();
        if (state.selectedStopId === stopId && state.stopsById.has(stopId)) {
            renderStopDetailHeader(state.stopsById.get(stopId));
        }
    }

    function recordRecentStop(stopId) {
        state.recentStops = [stopId, ...state.recentStops.filter(id => id !== stopId)].slice(0, 5);
        saveJson(STORAGE_KEYS.RECENT, state.recentStops);
        renderRecentStops();
    }

    function selectStop(stopId, panMap) {
        const stop = state.stopsById.get(stopId);
        if (!stop) return;

        state.selectedStopId = stopId;
        recordRecentStop(stopId);
        renderStopDetailHeader(stop);
        renderStopTimetable(stop);
        renderMapRoutesAndStops();
        renderFavoriteStops();
        renderAllStops();

        if (panMap) {
            mapLayers.map.panTo([stop.latitude, stop.longitude]);
        }
        fetchAndRenderEta(stopId);
    }

    function renderStopDetailHeader(stop) {
        dom.stopDetailPlaceholder.classList.add('d-none');
        dom.stopDetailContent.classList.remove('d-none');
        dom.detailPinBtn.classList.remove('d-none');
        dom.refreshEtaBtn.classList.remove('d-none');

        dom.detailStopTitle.textContent = stop.stopName;
        const isFav = state.favorites.includes(stop.stopId);
        const pinLabel = isFav ? 'Bỏ ghim yêu thích' : 'Ghim trạm yêu thích';
        dom.detailPinBtn.innerHTML = `<i class="bi ${isFav ? 'bi-star-fill' : 'bi-star'}"></i>`;
        dom.detailPinBtn.className = isFav
            ? 'btn btn-warning btn-sm py-0 px-2'
            : 'btn btn-outline-warning btn-sm py-0 px-2';
        dom.detailPinBtn.title = pinLabel;
        dom.detailPinBtn.setAttribute('aria-label', pinLabel);

        const routeCodes = stop.routes.map(r => r.routeCode).join(', ');
        dom.detailStopMeta.textContent = `Tuyến đi qua: ${routeCodes} • Tọa độ: ${stop.latitude.toFixed(4)}, ${stop.longitude.toFixed(4)}`;
    }

    function renderStopTimetable(stop) {
        if (!stop.routes || stop.routes.length === 0) {
            dom.timetableList.innerHTML = '<div class="text-muted">Chưa có lịch trình.</div>';
            return;
        }

        dom.timetableList.innerHTML = stop.routes.map(route => {
            const schedules = route.schedules || [];
            const weekday = schedules.filter(s => s.dayType === 'WEEKDAY').map(s => formatDeparture(s.departureTime));
            const weekend = schedules.filter(s => s.dayType !== 'WEEKDAY').map(s => formatDeparture(s.departureTime));
            return `
                <div class="border rounded-2 p-2 mb-2 bg-light">
                    <div class="fw-semibold mb-1">
                        <span class="badge me-1" style="background-color:${escapeHtml(route.colorHex || '#2563EB')}">${escapeHtml(route.routeCode)}</span>
                        ${escapeHtml(route.routeName)}
                    </div>
                    <div><strong>T2–T6:</strong> ${weekday.length ? weekday.join(', ') : '—'}</div>
                    <div><strong>Cuối tuần:</strong> ${weekend.length ? weekend.join(', ') : '—'}</div>
                </div>
            `;
        }).join('');
    }

    async function fetchAndRenderEta(stopId) {
        dom.etaList.innerHTML = '<div class="text-muted small"><span class="spinner-border spinner-border-sm me-1"></span>Đang tính ETA...</div>';

        try {
            const res = await fetch(`/api/public/stops/${stopId}/eta`, { cache: 'no-store' });
            if (!res.ok) {
                throw new Error('ETA HTTP ' + res.status);
            }
            const etas = await res.json();
            const cacheEntry = { updatedAt: new Date().toISOString(), etas };
            saveJson(STORAGE_KEYS.ETA_PREFIX + stopId, cacheEntry);
            dom.etaOfflineNotice.classList.add('d-none');
            renderEtaList(etas, false);
        } catch (err) {
            console.warn('ETA fetch failed, reading cached ETA:', err);
            updateOfflineUI(true);
            const cached = loadJson(STORAGE_KEYS.ETA_PREFIX + stopId, null);
            if (cached && Array.isArray(cached.etas)) {
                dom.etaOfflineNotice.classList.remove('d-none');
                dom.etaOfflineNotice.innerHTML = `<i class="bi bi-clock me-1"></i>Dữ liệu ETA lưu lúc <strong>${formatTime(cached.updatedAt)}</strong> (Offline).`;
                renderEtaList(cached.etas, true);
            } else {
                dom.etaOfflineNotice.classList.remove('d-none');
                dom.etaOfflineNotice.textContent = 'Không có dữ liệu ETA đã lưu cho trạm này khi Offline. Vui lòng xem Lịch trình bên dưới.';
                dom.etaList.innerHTML = '';
            }
        }
    }

    function renderEtaList(etas, isOffline) {
        if (!etas || etas.length === 0) {
            dom.etaList.innerHTML = '<div class="alert alert-light border py-2 px-3 small text-muted mb-0">Hiện chưa có xe buýt đang hoạt động (ACTIVE) đi qua trạm này.</div>';
            return;
        }

        dom.etaList.innerHTML = etas.map(item => {
            const crowding = item.crowdingLevel || 'LOW';
            const crowdingLabel = formatCrowding(crowding);
            const delayBadge = item.delayWarning
                ? '<span class="badge text-bg-danger ms-1"><i class="bi bi-exclamation-triangle-fill me-1"></i>Delayed</span>'
                : '';
            const etaTextClass = item.delayWarning ? 'text-danger' : 'text-primary';

            return `
                <div class="border rounded-3 p-2 bg-white shadow-sm d-flex align-items-center justify-content-between gap-2">
                    <div>
                        <div class="fw-bold">
                            <i class="bi bi-bus-front me-1 text-primary"></i>${escapeHtml(item.busCode)}
                            <span class="badge text-bg-secondary ms-1">${escapeHtml(item.routeCode)}</span>
                            ${delayBadge}
                        </div>
                        <div class="small text-muted">
                            Cách trạm ${Number(item.distanceKm).toFixed(2)} km
                            ${isOffline ? ' • (Cache)' : ''}
                        </div>
                    </div>
                    <div class="text-end">
                        <div class="fw-bold ${etaTextClass}">${escapeHtml(item.etaDisplay)}</div>
                        <span class="badge crowding-${escapeHtml(crowding)}">${escapeHtml(crowdingLabel)}</span>
                    </div>
                </div>
            `;
        }).join('');
    }

    function connectWebSocket() {
        if (!navigator.onLine) {
            updateOfflineUI(true);
            return;
        }
        if (state.stompClient && state.stompClient.connected) {
            return;
        }

        clearReconnectTimer();
        setWsStatus('connecting');

        try {
            const socket = new SockJS('/ws');
            const client = Stomp.over(socket);
            client.debug = null; // keep console clean

            client.connect({}, () => {
                state.stompClient = client;
                setWsStatus('connected');
                updateOfflineUI(false);

                client.subscribe('/topic/shuttles', (message) => {
                    try {
                        const shuttle = JSON.parse(message.body);
                        handleShuttleUpdate(shuttle);
                    } catch (e) {
                        console.error('Invalid shuttle payload:', e);
                    }
                });

                client.subscribe('/topic/alerts', (message) => {
                    try {
                        const alert = JSON.parse(message.body);
                        handleAlertUpdate(alert);
                    } catch (e) {
                        console.error('Invalid alert payload:', e);
                    }
                });
            }, () => {
                state.stompClient = null;
                setWsStatus(navigator.onLine ? 'reconnecting' : 'offline');
                scheduleReconnect();
            });
        } catch (err) {
            console.warn('WebSocket init failed:', err);
            setWsStatus(navigator.onLine ? 'reconnecting' : 'offline');
            scheduleReconnect();
        }
    }

    function disconnectWebSocket() {
        clearReconnectTimer();
        if (state.stompClient) {
            try {
                state.stompClient.disconnect();
            } catch (_) {
                // ignore
            }
            state.stompClient = null;
        }
        setWsStatus('offline');
    }

    function scheduleReconnect() {
        clearReconnectTimer();
        state.reconnectTimer = setTimeout(() => {
            if (navigator.onLine) {
                connectWebSocket();
            }
        }, 5000);
    }

    function clearReconnectTimer() {
        if (state.reconnectTimer) {
            clearTimeout(state.reconnectTimer);
            state.reconnectTimer = null;
        }
    }

    function handleShuttleUpdate(shuttle) {
        if (!shuttle || shuttle.busId == null) return;
        if (shuttle.status === 'ENDED') {
            state.shuttles.delete(shuttle.busId);
        } else {
            state.shuttles.set(shuttle.busId, shuttle);
        }
        upsertBusMarker(shuttle);

        // Refresh open stop ETA gently when buses move or crowding changes
        if (state.selectedStopId != null && navigator.onLine) {
            if (state.etaRefreshTimer) {
                clearTimeout(state.etaRefreshTimer);
            }
            state.etaRefreshTimer = setTimeout(() => {
                if (state.selectedStopId != null && navigator.onLine) {
                    fetchAndRenderEta(state.selectedStopId);
                }
            }, 400);
        }
    }

    function handleAlertUpdate(alert) {
        if (!alert || alert.alertId == null) return;
        const filtered = state.alerts.filter(a => a.alertId !== alert.alertId);
        if (alert.active !== false) {
            filtered.unshift(alert);
        }
        state.alerts = filtered;
        saveJson(STORAGE_KEYS.ALERTS, state.alerts);
        renderAlerts();

        if (state.selectedStopId != null && navigator.onLine) {
            fetchAndRenderEta(state.selectedStopId);
        }
    }

    function updateOfflineUI(isOffline) {
        state.offlineMode = isOffline;
        if (isOffline) {
            dom.offlineBanner.classList.remove('d-none');
            const lastSync = localStorage.getItem(STORAGE_KEYS.LAST_SYNC);
            dom.lastSyncText.textContent = lastSync ? `(Đồng bộ lần cuối: ${formatTime(lastSync)})` : '';
            setWsStatus('offline');
        } else {
            dom.offlineBanner.classList.add('d-none');
        }
    }

    function setWsStatus(mode) {
        if (mode === 'connected') {
            dom.wsStatusBadge.className = 'badge rounded-pill text-bg-success d-inline-flex align-items-center gap-1 py-2 px-3';
            dom.wsStatusBadge.innerHTML = '<i class="bi bi-broadcast"></i><span>Live Realtime</span>';
        } else if (mode === 'reconnecting' || mode === 'connecting') {
            dom.wsStatusBadge.className = 'badge rounded-pill text-bg-warning text-dark d-inline-flex align-items-center gap-1 py-2 px-3';
            dom.wsStatusBadge.innerHTML = '<i class="bi bi-arrow-repeat"></i><span>Đang kết nối lại...</span>';
        } else {
            dom.wsStatusBadge.className = 'badge rounded-pill text-bg-danger d-inline-flex align-items-center gap-1 py-2 px-3';
            dom.wsStatusBadge.innerHTML = '<i class="bi bi-wifi-off"></i><span>Offline</span>';
        }
    }

    function parseGeoJsonPolyline(geojsonStr) {
        if (!geojsonStr) return [];
        try {
            const parsed = JSON.parse(geojsonStr);
            if (parsed && parsed.type === 'LineString' && Array.isArray(parsed.coordinates)) {
                return parsed.coordinates.map(([lng, lat]) => [lat, lng]);
            }
        } catch (e) {
            console.warn('Invalid GeoJSON polyline:', e);
        }
        return [];
    }

    function formatCrowding(level) {
        switch (level) {
            case 'LOW': return 'LOW • Thưa khách';
            case 'MODERATE': return 'MODERATE • Trung bình';
            case 'FULL': return 'FULL • Đông khách';
            default: return level;
        }
    }

    function formatIncidentType(type) {
        switch (type) {
            case 'TRAFFIC_JAM': return 'Kẹt xe';
            case 'BREAKDOWN': return 'Sự cố xe';
            case 'DETOUR': return 'Đổi lộ trình';
            case 'CAMPUS_NOTICE': return 'Thông báo trường';
            default: return type || 'Cảnh báo';
        }
    }

    function formatDeparture(timeStr) {
        if (!timeStr) return '';
        return String(timeStr).slice(0, 5);
    }

    function formatTime(isoStr) {
        if (!isoStr) return '';
        const d = new Date(isoStr);
        if (Number.isNaN(d.getTime())) return String(isoStr);
        return d.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
    }

    function loadJson(key, fallback) {
        try {
            const raw = localStorage.getItem(key);
            return raw ? JSON.parse(raw) : fallback;
        } catch (_) {
            return fallback;
        }
    }

    function saveJson(key, value) {
        try {
            localStorage.setItem(key, JSON.stringify(value));
        } catch (e) {
            console.warn('Failed to write localStorage key ' + key, e);
        }
    }

    function escapeHtml(str) {
        return String(str ?? '')
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }
})();
