(() => {
    'use strict';

    const DEFAULT_CENTER = [10.7654, 106.6928];

    const state = {
        routes: [],
        stops: [],
        buses: [],
        schedules: [],
        drivers: [],
        alerts: [],
        liveShuttles: new Map(),
        simulatorEnabled: false
    };

    let map = null;
    let routeLayerGroup = null;
    let stopLayerGroup = null;
    let pickMarker = null;
    const busMarkers = new Map();

    let stompClient = null;
    let reconnectTimer = null;
    let feedbackTimer = null;

    document.addEventListener('DOMContentLoaded', () => {
        initMap();
        bindEvents();
        loadAllData();
        connectWebSocket();
    });

    // ==================== MAP & WEBSOCKET ====================

    function initMap() {
        map = L.map('adminMap').setView(DEFAULT_CENTER, 12);
        L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
            maxZoom: 19,
            attribution: '&copy; OpenStreetMap contributors'
        }).addTo(map);

        routeLayerGroup = L.layerGroup().addTo(map);
        stopLayerGroup = L.layerGroup().addTo(map);

        map.on('click', (e) => {
            const lat = Number(e.latlng.lat.toFixed(6));
            const lng = Number(e.latlng.lng.toFixed(6));

            document.getElementById('stopLatInput').value = lat;
            document.getElementById('stopLngInput').value = lng;

            if (pickMarker) {
                pickMarker.setLatLng([lat, lng]);
            } else {
                pickMarker = L.marker([lat, lng]).addTo(map);
            }
            pickMarker.bindPopup(`Tọa độ đã chọn:<br><strong>${lat}, ${lng}</strong>`).openPopup();
            showFeedback('info', `Đã lấy tọa độ (${lat}, ${lng}) điền vào biểu mẫu Trạm dừng.`);
        });
    }

    function renderMapOverlays() {
        routeLayerGroup.clearLayers();
        stopLayerGroup.clearLayers();

        state.routes.forEach((route) => {
            if (!route.active) return;
            const coords = parseGeoJsonPolyline(route.polylineGeojson);
            if (coords.length >= 2) {
                L.polyline(coords, {
                    color: route.colorHex || '#2563EB',
                    weight: 4,
                    opacity: 0.75
                }).bindPopup(`<strong>${escapeHtml(route.routeCode)}</strong><br>${escapeHtml(route.routeName)}`)
                  .addTo(routeLayerGroup);
            }
        });

        state.stops.forEach((stop) => {
            L.circleMarker([stop.latitude, stop.longitude], {
                radius: 6,
                color: '#1e293b',
                weight: 2,
                fillColor: '#ffffff',
                fillOpacity: 1
            }).bindPopup(`<strong>${escapeHtml(stop.stopName)}</strong><br><small>${stop.latitude}, ${stop.longitude}</small>`)
              .addTo(stopLayerGroup);
        });
    }

    function upsertBusMarker(shuttle) {
        if (!shuttle || shuttle.busId == null) return;

        if (shuttle.status === 'ENDED') {
            state.liveShuttles.delete(shuttle.busId);
            const existing = busMarkers.get(shuttle.busId);
            if (existing) {
                map.removeLayer(existing);
                busMarkers.delete(shuttle.busId);
            }
            updateLiveBusCount();
            return;
        }

        if (shuttle.lat == null || shuttle.lng == null) return;

        state.liveShuttles.set(shuttle.busId, shuttle);
        const crowd = shuttle.crowdingLevel || 'LOW';
        const icon = L.divIcon({
            className: '',
            html: `<div class="bus-marker-badge crowding-${escapeHtml(crowd)}"><i class="bi bi-bus-front-fill"></i>${escapeHtml(shuttle.busCode)}</div>`,
            iconSize: [86, 28],
            iconAnchor: [43, 14]
        });

        const popupHtml = `
            <div class="small">
                <div class="fw-bold">${escapeHtml(shuttle.busCode)} (${escapeHtml(shuttle.routeCode || '')})</div>
                <div>Mật độ: <strong>${escapeHtml(crowd)}</strong></div>
                <div class="text-muted">Trạng thái: ${escapeHtml(shuttle.status || 'ACTIVE')}</div>
            </div>
        `;

        const existing = busMarkers.get(shuttle.busId);
        if (existing) {
            existing.setLatLng([shuttle.lat, shuttle.lng]);
            existing.setIcon(icon);
            existing.setPopupContent(popupHtml);
        } else {
            const marker = L.marker([shuttle.lat, shuttle.lng], { icon }).addTo(map);
            marker.bindPopup(popupHtml);
            busMarkers.set(shuttle.busId, marker);
        }
        updateLiveBusCount();
    }

    function updateLiveBusCount() {
        document.getElementById('liveBusCountBadge').textContent = `${state.liveShuttles.size} xe live`;
    }

    function connectWebSocket() {
        if (reconnectTimer) {
            clearTimeout(reconnectTimer);
            reconnectTimer = null;
        }
        setWsBadge('connecting');

        try {
            const socket = new SockJS('/ws');
            const client = Stomp.over(socket);
            client.debug = null;
            stompClient = client;

            client.connect({}, () => {
                setWsBadge('connected');
                client.subscribe('/topic/shuttles', (frame) => {
                    try {
                        upsertBusMarker(JSON.parse(frame.body));
                    } catch (_) { /* ignore */ }
                });
                client.subscribe('/topic/alerts', (frame) => {
                    try {
                        handleIncomingAlert(JSON.parse(frame.body));
                    } catch (_) { /* ignore */ }
                });
            }, () => {
                setWsBadge('disconnected');
                reconnectTimer = setTimeout(connectWebSocket, 5000);
            });
        } catch (_) {
            setWsBadge('disconnected');
            reconnectTimer = setTimeout(connectWebSocket, 5000);
        }
    }

    function setWsBadge(mode) {
        const badge = document.getElementById('adminWsBadge');
        if (mode === 'connected') {
            badge.className = 'badge rounded-pill text-bg-success py-2 px-3';
            badge.innerHTML = '<i class="bi bi-broadcast me-1"></i>Live Realtime';
        } else if (mode === 'connecting') {
            badge.className = 'badge rounded-pill text-bg-warning text-dark py-2 px-3';
            badge.innerHTML = '<i class="bi bi-arrow-repeat me-1"></i>Đang kết nối...';
        } else {
            badge.className = 'badge rounded-pill text-bg-danger py-2 px-3';
            badge.innerHTML = '<i class="bi bi-wifi-off me-1"></i>Mất kết nối WS';
        }
    }

    // ==================== INITIAL DATA LOAD ====================

    async function loadAllData() {
        try {
            const [routes, stops, buses, schedules, drivers, alerts, simStatus, liveShuttles] = await Promise.all([
                apiFetch('/api/admin/routes'),
                apiFetch('/api/admin/stops'),
                apiFetch('/api/admin/buses'),
                apiFetch('/api/admin/schedules'),
                apiFetch('/api/admin/drivers'),
                apiFetch('/api/admin/alerts'),
                apiFetch('/api/admin/simulator/status'),
                apiFetch('/api/public/shuttles')
            ]);

            if (routes) state.routes = routes;
            if (stops) state.stops = stops;
            if (buses) state.buses = buses;
            if (schedules) state.schedules = schedules;
            if (drivers) state.drivers = drivers;
            if (alerts) state.alerts = alerts;
            if (simStatus) {
                state.simulatorEnabled = Boolean(simStatus.enabled);
                renderSimulatorButton();
            }

            renderAll();

            if (Array.isArray(liveShuttles)) {
                liveShuttles.forEach(upsertBusMarker);
            }
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể tải dữ liệu quản trị.');
        }
    }

    function renderAll() {
        renderMapOverlays();
        renderRouteDropdowns();
        renderRoutesTable();
        renderStopsTable();
        renderBusesTable();
        renderSchedulesTable();
        renderDriversTable();
        renderAlertsList();
        if (document.getElementById('routeStopsEditor').children.length === 0) {
            addRouteStopRow();
        }
    }

    // ==================== EVENT BINDINGS ====================

    function bindEvents() {
        document.getElementById('simToggleBtn').addEventListener('click', handleToggleSimulator);
        document.getElementById('broadcastAlertForm').addEventListener('submit', handleBroadcastAlert);

        document.getElementById('routeForm').addEventListener('submit', handleSaveRoute);
        document.getElementById('resetRouteFormBtn').addEventListener('click', resetRouteForm);
        document.getElementById('addRouteStopRowBtn').addEventListener('click', () => addRouteStopRow());

        document.getElementById('stopForm').addEventListener('submit', handleSaveStop);
        document.getElementById('resetStopFormBtn').addEventListener('click', resetStopForm);

        document.getElementById('busForm').addEventListener('submit', handleSaveBus);
        document.getElementById('resetBusFormBtn').addEventListener('click', resetBusForm);

        document.getElementById('scheduleForm').addEventListener('submit', handleSaveSchedule);
        document.getElementById('resetScheduleFormBtn').addEventListener('click', resetScheduleForm);

        document.getElementById('driverForm').addEventListener('submit', handleSaveDriver);
        document.getElementById('resetDriverFormBtn').addEventListener('click', resetDriverForm);
    }

    // ==================== SIMULATOR ====================

    function renderSimulatorButton() {
        const btn = document.getElementById('simToggleBtn');
        const label = document.getElementById('simToggleLabel');
        if (state.simulatorEnabled) {
            btn.className = 'btn btn-sm btn-success fw-semibold';
            label.textContent = 'Mock GPS: BẬT (ON)';
        } else {
            btn.className = 'btn btn-sm btn-outline-warning fw-semibold';
            label.textContent = 'Mock GPS: TẮT (OFF)';
        }
    }

    async function handleToggleSimulator() {
        try {
            const res = await apiFetch('/api/admin/simulator/toggle', { method: 'POST' });
            if (res) {
                state.simulatorEnabled = Boolean(res.enabled);
                renderSimulatorButton();
                showFeedback('success', `Mock GPS Simulator đã chuyển sang: ${state.simulatorEnabled ? 'BẬT' : 'TẮT'}`);
            }
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể bật/tắt simulator.');
        }
    }

    // ==================== ALERTS ====================

    function handleIncomingAlert(alert) {
        if (!alert || alert.alertId == null) return;
        const others = state.alerts.filter((a) => a.alertId !== alert.alertId);
        others.unshift(alert);
        state.alerts = others;
        renderAlertsList();
    }

    function renderAlertsList() {
        const container = document.getElementById('adminAlertsList');
        const activeCount = state.alerts.filter((a) => a.active).length;
        document.getElementById('activeAlertCountBadge').textContent = `${activeCount} active`;

        if (state.alerts.length === 0) {
            container.innerHTML = '<div class="text-muted small text-center py-3">Chưa có thông báo hoặc sự cố nào.</div>';
            return;
        }

        container.innerHTML = state.alerts.map((a) => {
            const badgeCls = a.active ? 'text-bg-danger' : 'text-bg-secondary';
            const statusText = a.active ? 'ACTIVE' : 'RESOLVED';
            const routeTag = a.routeCode ? `<span class="badge text-bg-dark me-1">${escapeHtml(a.routeCode)}</span>` : '';
            const resolveBtn = a.active
                ? `<button type="button" class="btn btn-outline-success btn-sm py-0 px-2 fw-semibold resolve-alert-btn" data-id="${a.alertId}">
                       <i class="bi bi-check2-circle me-1"></i>Resolve
                   </button>`
                : '';

            return `
                <div class="border rounded-3 p-2 bg-white small ${a.active ? 'border-danger-subtle' : 'opacity-75'}">
                    <div class="d-flex align-items-center justify-content-between gap-1 mb-1">
                        <div>
                            <span class="badge ${badgeCls} me-1">${statusText}</span>
                            ${routeTag}
                            <span class="badge text-bg-light border text-dark">${escapeHtml(a.incidentType)}</span>
                        </div>
                        ${resolveBtn}
                    </div>
                    <div class="fw-semibold">${escapeHtml(a.title)}</div>
                    ${a.remarks ? `<div class="text-muted">${escapeHtml(a.remarks)}</div>` : ''}
                    <div class="text-muted" style="font-size: 0.72rem;">${formatDateTime(a.createdAt)}</div>
                </div>
            `;
        }).join('');

        container.querySelectorAll('.resolve-alert-btn').forEach((btn) => {
            btn.addEventListener('click', () => handleResolveAlert(Number(btn.dataset.id)));
        });
    }

    async function handleBroadcastAlert(event) {
        event.preventDefault();
        const incidentType = document.getElementById('alertTypeSelect').value;
        const routeIdVal = document.getElementById('alertRouteSelect').value;
        const title = document.getElementById('alertTitleInput').value.trim();
        const remarks = document.getElementById('alertRemarksInput').value.trim();

        if (!title) return;

        try {
            const created = await apiFetch('/api/admin/alerts', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    routeId: routeIdVal ? Number(routeIdVal) : null,
                    busId: null,
                    incidentType,
                    title,
                    remarks: remarks || null
                })
            });
            if (created) {
                handleIncomingAlert(created);
                document.getElementById('broadcastAlertForm').reset();
                document.getElementById('alertTypeSelect').value = 'CAMPUS_NOTICE';
                showFeedback('success', `Đã phát thông báo "${created.title}" tới toàn hệ thống!`);
            }
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể phát thông báo.');
        }
    }

    async function handleResolveAlert(alertId) {
        try {
            const resolved = await apiFetch(`/api/admin/alerts/${alertId}/resolve`, { method: 'PATCH' });
            if (resolved) {
                handleIncomingAlert(resolved);
                showFeedback('success', `Đã đánh dấu xử lý xong cảnh báo #${alertId}.`);
            }
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể resolve cảnh báo.');
        }
    }

    // ==================== ROUTES CRUD ====================

    function renderRouteDropdowns() {
        const routeOpts = state.routes.map((r) =>
            `<option value="${r.routeId}">${escapeHtml(r.routeCode)} — ${escapeHtml(r.routeName)}</option>`
        ).join('');

        const alertSelect = document.getElementById('alertRouteSelect');
        const prevAlertVal = alertSelect.value;
        alertSelect.innerHTML = '<option value="">Toàn trường</option>' + routeOpts;
        alertSelect.value = prevAlertVal;

        const scheduleSelect = document.getElementById('scheduleRouteSelect');
        const prevSchedVal = scheduleSelect.value;
        scheduleSelect.innerHTML = routeOpts || '<option value="">Chưa có tuyến</option>';
        if (prevSchedVal) scheduleSelect.value = prevSchedVal;
    }

    function addRouteStopRow(stopId = '', seq = null, travelMins = 5) {
        const container = document.getElementById('routeStopsEditor');
        const nextSeq = seq != null ? seq : container.children.length + 1;

        const row = document.createElement('div');
        row.className = 'input-group input-group-sm route-stop-row';
        const stopOptions = '<option value="">-- Chọn trạm --</option>' +
            state.stops.map((s) => `<option value="${s.stopId}" ${String(s.stopId) === String(stopId) ? 'selected' : ''}>${escapeHtml(s.stopName)}</option>`).join('');

        row.innerHTML = `
            <select class="form-select route-stop-select">${stopOptions}</select>
            <input type="number" class="form-control route-stop-seq" style="max-width: 60px;" min="1" value="${nextSeq}" title="Thứ tự">
            <input type="number" class="form-control route-stop-mins" style="max-width: 65px;" min="0" value="${travelMins}" title="Phút di chuyển">
            <button type="button" class="btn btn-outline-danger remove-stop-row-btn" title="Xóa dòng"><i class="bi bi-x"></i></button>
        `;
        row.querySelector('.remove-stop-row-btn').addEventListener('click', () => row.remove());
        container.appendChild(row);
    }

    function renderRoutesTable() {
        const tbody = document.getElementById('routesTableBody');
        if (state.routes.length === 0) {
            tbody.innerHTML = '<tr><td colspan="5" class="text-center text-muted py-3">Chưa có tuyến nào.</td></tr>';
            return;
        }
        tbody.innerHTML = state.routes.map((r) => `
            <tr>
                <td class="fw-semibold">
                    <span class="color-dot me-1" style="background-color: ${escapeHtml(r.colorHex || '#2563EB')};"></span>
                    ${escapeHtml(r.routeCode)}
                </td>
                <td>${escapeHtml(r.routeName)}</td>
                <td><span class="badge text-bg-light border text-dark">${(r.stops || []).length} trạm</span></td>
                <td>
                    <span class="badge ${r.active ? 'text-bg-success' : 'text-bg-secondary'}">
                        ${r.active ? 'Active' : 'Inactive'}
                    </span>
                </td>
                <td class="text-end text-nowrap">
                    <button type="button" class="btn btn-outline-primary btn-sm py-0 px-2 edit-route-btn" data-id="${r.routeId}">Sửa</button>
                    <button type="button" class="btn btn-outline-danger btn-sm py-0 px-2 delete-route-btn" data-id="${r.routeId}">Xóa</button>
                </td>
            </tr>
        `).join('');

        tbody.querySelectorAll('.edit-route-btn').forEach((btn) =>
            btn.addEventListener('click', () => fillRouteForm(Number(btn.dataset.id)))
        );
        tbody.querySelectorAll('.delete-route-btn').forEach((btn) =>
            btn.addEventListener('click', () => handleDeleteRoute(Number(btn.dataset.id)))
        );
    }

    function fillRouteForm(routeId) {
        const r = state.routes.find((item) => item.routeId === routeId);
        if (!r) return;
        document.getElementById('routeIdInput').value = r.routeId;
        document.getElementById('routeFormTitle').textContent = `Cập nhật tuyến ${r.routeCode}`;
        document.getElementById('routeCodeInput').value = r.routeCode;
        document.getElementById('routeNameInput').value = r.routeName;
        document.getElementById('routeColorInput').value = r.colorHex || '#2563EB';
        document.getElementById('routeGeoJsonInput').value = r.polylineGeojson || '';
        document.getElementById('routeActiveInput').checked = Boolean(r.active);

        const editor = document.getElementById('routeStopsEditor');
        editor.innerHTML = '';
        if (r.stops && r.stops.length > 0) {
            r.stops.forEach((s) => addRouteStopRow(s.stopId, s.stopSequence, s.avgTravelMins));
        } else {
            addRouteStopRow();
        }
    }

    function resetRouteForm() {
        document.getElementById('routeForm').reset();
        document.getElementById('routeIdInput').value = '';
        document.getElementById('routeFormTitle').textContent = 'Thêm tuyến mới';
        document.getElementById('routeColorInput').value = '#2563EB';
        document.getElementById('routeActiveInput').checked = true;
        document.getElementById('routeStopsEditor').innerHTML = '';
        addRouteStopRow();
    }

    async function handleSaveRoute(event) {
        event.preventDefault();
        const id = document.getElementById('routeIdInput').value;
        const stops = [];
        document.querySelectorAll('#routeStopsEditor .route-stop-row').forEach((row) => {
            const stopIdVal = row.querySelector('.route-stop-select').value;
            if (stopIdVal) {
                stops.push({
                    stopId: Number(stopIdVal),
                    stopSequence: Number(row.querySelector('.route-stop-seq').value) || 1,
                    avgTravelMins: Number(row.querySelector('.route-stop-mins').value) || 0
                });
            }
        });

        const payload = {
            routeCode: document.getElementById('routeCodeInput').value.trim(),
            routeName: document.getElementById('routeNameInput').value.trim(),
            colorHex: document.getElementById('routeColorInput').value,
            polylineGeojson: document.getElementById('routeGeoJsonInput').value.trim() || null,
            active: document.getElementById('routeActiveInput').checked,
            stops
        };

        try {
            if (id) {
                await apiFetch(`/api/admin/routes/${id}`, {
                    method: 'PUT',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(payload)
                });
                showFeedback('success', 'Đã cập nhật tuyến đường.');
            } else {
                await apiFetch('/api/admin/routes', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(payload)
                });
                showFeedback('success', 'Đã tạo tuyến đường mới.');
            }
            resetRouteForm();
            state.routes = await apiFetch('/api/admin/routes') || [];
            renderRouteDropdowns();
            renderRoutesTable();
            renderMapOverlays();
        } catch (err) {
            showFeedback('danger', err.message || 'Lưu tuyến thất bại.');
        }
    }

    async function handleDeleteRoute(routeId) {
        if (!window.confirm('Bạn có chắc chắn muốn xóa tuyến đường này?')) return;
        try {
            await apiFetch(`/api/admin/routes/${routeId}`, { method: 'DELETE' });
            state.routes = await apiFetch('/api/admin/routes') || [];
            state.schedules = await apiFetch('/api/admin/schedules') || [];
            renderRouteDropdowns();
            renderRoutesTable();
            renderSchedulesTable();
            renderMapOverlays();
            showFeedback('success', 'Đã xóa tuyến đường.');
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể xóa tuyến đường.');
        }
    }

    // ==================== BUS STOPS CRUD ====================

    function renderStopsTable() {
        const tbody = document.getElementById('stopsTableBody');
        if (state.stops.length === 0) {
            tbody.innerHTML = '<tr><td colspan="5" class="text-center text-muted py-3">Chưa có trạm dừng nào.</td></tr>';
            return;
        }
        tbody.innerHTML = state.stops.map((s) => `
            <tr>
                <td>#${s.stopId}</td>
                <td class="fw-semibold">${escapeHtml(s.stopName)}</td>
                <td>${s.latitude}</td>
                <td>${s.longitude}</td>
                <td class="text-end text-nowrap">
                    <button type="button" class="btn btn-outline-primary btn-sm py-0 px-2 edit-stop-btn" data-id="${s.stopId}">Sửa</button>
                    <button type="button" class="btn btn-outline-danger btn-sm py-0 px-2 delete-stop-btn" data-id="${s.stopId}">Xóa</button>
                </td>
            </tr>
        `).join('');

        tbody.querySelectorAll('.edit-stop-btn').forEach((btn) =>
            btn.addEventListener('click', () => fillStopForm(Number(btn.dataset.id)))
        );
        tbody.querySelectorAll('.delete-stop-btn').forEach((btn) =>
            btn.addEventListener('click', () => handleDeleteStop(Number(btn.dataset.id)))
        );
    }

    function fillStopForm(stopId) {
        const s = state.stops.find((item) => item.stopId === stopId);
        if (!s) return;
        document.getElementById('stopIdInput').value = s.stopId;
        document.getElementById('stopFormTitle').textContent = `Cập nhật trạm #${s.stopId}`;
        document.getElementById('stopNameInput').value = s.stopName;
        document.getElementById('stopLatInput').value = s.latitude;
        document.getElementById('stopLngInput').value = s.longitude;
    }

    function resetStopForm() {
        document.getElementById('stopForm').reset();
        document.getElementById('stopIdInput').value = '';
        document.getElementById('stopFormTitle').textContent = 'Thêm trạm dừng mới';
    }

    async function handleSaveStop(event) {
        event.preventDefault();
        const id = document.getElementById('stopIdInput').value;
        const payload = {
            stopName: document.getElementById('stopNameInput').value.trim(),
            latitude: Number(document.getElementById('stopLatInput').value),
            longitude: Number(document.getElementById('stopLngInput').value)
        };

        try {
            if (id) {
                await apiFetch(`/api/admin/stops/${id}`, {
                    method: 'PUT',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(payload)
                });
                showFeedback('success', 'Đã cập nhật trạm dừng.');
            } else {
                await apiFetch('/api/admin/stops', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(payload)
                });
                showFeedback('success', 'Đã thêm trạm dừng mới.');
            }
            resetStopForm();
            state.stops = await apiFetch('/api/admin/stops') || [];
            renderStopsTable();
            renderMapOverlays();
        } catch (err) {
            showFeedback('danger', err.message || 'Lưu trạm dừng thất bại.');
        }
    }

    async function handleDeleteStop(stopId) {
        if (!window.confirm('Xóa trạm dừng này (cùng các liên kết tuyến và log tra cứu liên quan)?')) return;
        try {
            await apiFetch(`/api/admin/stops/${stopId}`, { method: 'DELETE' });
            state.stops = await apiFetch('/api/admin/stops') || [];
            state.routes = await apiFetch('/api/admin/routes') || [];
            renderStopsTable();
            renderRoutesTable();
            renderMapOverlays();
            showFeedback('success', 'Đã xóa trạm dừng.');
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể xóa trạm dừng.');
        }
    }

    // ==================== SHUTTLE BUSES CRUD ====================

    function renderBusesTable() {
        const tbody = document.getElementById('busesTableBody');
        if (state.buses.length === 0) {
            tbody.innerHTML = '<tr><td colspan="6" class="text-center text-muted py-3">Chưa có xe buýt nào.</td></tr>';
            return;
        }
        tbody.innerHTML = state.buses.map((b) => `
            <tr>
                <td class="fw-semibold">${escapeHtml(b.busCode)}</td>
                <td>${escapeHtml(b.plateNumber)}</td>
                <td>${b.avgSpeedKmh != null ? b.avgSpeedKmh + ' km/h' : '-'}</td>
                <td><span class="badge crowding-${escapeHtml(b.crowdingLevel || 'LOW')}">${escapeHtml(b.crowdingLevel || 'LOW')}</span></td>
                <td class="text-muted">${b.currentLat != null && b.currentLng != null ? `${b.currentLat.toFixed(4)}, ${b.currentLng.toFixed(4)}` : 'Chưa có'}</td>
                <td class="text-end text-nowrap">
                    <button type="button" class="btn btn-outline-primary btn-sm py-0 px-2 edit-bus-btn" data-id="${b.busId}">Sửa</button>
                    <button type="button" class="btn btn-outline-danger btn-sm py-0 px-2 delete-bus-btn" data-id="${b.busId}">Xóa</button>
                </td>
            </tr>
        `).join('');

        tbody.querySelectorAll('.edit-bus-btn').forEach((btn) =>
            btn.addEventListener('click', () => fillBusForm(Number(btn.dataset.id)))
        );
        tbody.querySelectorAll('.delete-bus-btn').forEach((btn) =>
            btn.addEventListener('click', () => handleDeleteBus(Number(btn.dataset.id)))
        );
    }

    function fillBusForm(busId) {
        const b = state.buses.find((item) => item.busId === busId);
        if (!b) return;
        document.getElementById('busIdInput').value = b.busId;
        document.getElementById('busFormTitle').textContent = `Cập nhật xe ${b.busCode}`;
        document.getElementById('busCodeInput').value = b.busCode;
        document.getElementById('busPlateInput').value = b.plateNumber;
        document.getElementById('busSpeedInput').value = b.avgSpeedKmh ?? 25;
        document.getElementById('busCrowdingInput').value = b.crowdingLevel || 'LOW';
        document.getElementById('busLatInput').value = b.currentLat ?? '';
        document.getElementById('busLngInput').value = b.currentLng ?? '';
    }

    function resetBusForm() {
        document.getElementById('busForm').reset();
        document.getElementById('busIdInput').value = '';
        document.getElementById('busFormTitle').textContent = 'Thêm xe buýt mới';
        document.getElementById('busSpeedInput').value = 28;
    }

    async function handleSaveBus(event) {
        event.preventDefault();
        const id = document.getElementById('busIdInput').value;
        const latVal = document.getElementById('busLatInput').value;
        const lngVal = document.getElementById('busLngInput').value;

        const payload = {
            busCode: document.getElementById('busCodeInput').value.trim(),
            plateNumber: document.getElementById('busPlateInput').value.trim(),
            avgSpeedKmh: Number(document.getElementById('busSpeedInput').value) || 25,
            crowdingLevel: document.getElementById('busCrowdingInput').value,
            currentLat: latVal !== '' ? Number(latVal) : null,
            currentLng: lngVal !== '' ? Number(lngVal) : null
        };

        try {
            if (id) {
                await apiFetch(`/api/admin/buses/${id}`, {
                    method: 'PUT',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(payload)
                });
                showFeedback('success', 'Đã cập nhật thông tin xe buýt.');
            } else {
                await apiFetch('/api/admin/buses', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(payload)
                });
                showFeedback('success', 'Đã thêm xe buýt mới.');
            }
            resetBusForm();
            state.buses = await apiFetch('/api/admin/buses') || [];
            renderBusesTable();
        } catch (err) {
            showFeedback('danger', err.message || 'Lưu xe buýt thất bại.');
        }
    }

    async function handleDeleteBus(busId) {
        if (!window.confirm('Bạn có chắc chắn muốn xóa xe buýt này?')) return;
        try {
            await apiFetch(`/api/admin/buses/${busId}`, { method: 'DELETE' });
            state.buses = await apiFetch('/api/admin/buses') || [];
            renderBusesTable();
            showFeedback('success', 'Đã xóa xe buýt.');
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể xóa xe buýt.');
        }
    }

    // ==================== SCHEDULES CRUD ====================

    function renderSchedulesTable() {
        const tbody = document.getElementById('schedulesTableBody');
        if (state.schedules.length === 0) {
            tbody.innerHTML = '<tr><td colspan="4" class="text-center text-muted py-3">Chưa có lịch trình nào.</td></tr>';
            return;
        }
        const routeMap = new Map(state.routes.map((r) => [r.routeId, r.routeCode]));
        tbody.innerHTML = state.schedules.map((sc) => `
            <tr>
                <td class="fw-semibold">${escapeHtml(routeMap.get(sc.routeId) || ('#' + sc.routeId))}</td>
                <td>${escapeHtml(String(sc.departureTime || '').slice(0, 5))}</td>
                <td><span class="badge text-bg-light border text-dark">${escapeHtml(sc.dayType)}</span></td>
                <td class="text-end text-nowrap">
                    <button type="button" class="btn btn-outline-primary btn-sm py-0 px-2 edit-sched-btn" data-id="${sc.scheduleId}">Sửa</button>
                    <button type="button" class="btn btn-outline-danger btn-sm py-0 px-2 delete-sched-btn" data-id="${sc.scheduleId}">Xóa</button>
                </td>
            </tr>
        `).join('');

        tbody.querySelectorAll('.edit-sched-btn').forEach((btn) =>
            btn.addEventListener('click', () => fillScheduleForm(Number(btn.dataset.id)))
        );
        tbody.querySelectorAll('.delete-sched-btn').forEach((btn) =>
            btn.addEventListener('click', () => handleDeleteSchedule(Number(btn.dataset.id)))
        );
    }

    function fillScheduleForm(scheduleId) {
        const sc = state.schedules.find((item) => item.scheduleId === scheduleId);
        if (!sc) return;
        document.getElementById('scheduleIdInput').value = sc.scheduleId;
        document.getElementById('scheduleFormTitle').textContent = `Cập nhật lịch #${sc.scheduleId}`;
        document.getElementById('scheduleRouteSelect').value = sc.routeId;
        document.getElementById('scheduleTimeInput').value = String(sc.departureTime || '').slice(0, 5);
        document.getElementById('scheduleDayTypeInput').value = sc.dayType || 'WEEKDAY';
    }

    function resetScheduleForm() {
        document.getElementById('scheduleForm').reset();
        document.getElementById('scheduleIdInput').value = '';
        document.getElementById('scheduleFormTitle').textContent = 'Thêm giờ khởi hành';
    }

    async function handleSaveSchedule(event) {
        event.preventDefault();
        const id = document.getElementById('scheduleIdInput').value;
        const timeVal = document.getElementById('scheduleTimeInput').value;
        const payload = {
            routeId: Number(document.getElementById('scheduleRouteSelect').value),
            departureTime: timeVal.length === 5 ? `${timeVal}:00` : timeVal,
            dayType: document.getElementById('scheduleDayTypeInput').value
        };

        try {
            if (id) {
                await apiFetch(`/api/admin/schedules/${id}`, {
                    method: 'PUT',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(payload)
                });
                showFeedback('success', 'Đã cập nhật lịch chạy.');
            } else {
                await apiFetch('/api/admin/schedules', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(payload)
                });
                showFeedback('success', 'Đã thêm giờ khởi hành mới.');
            }
            resetScheduleForm();
            state.schedules = await apiFetch('/api/admin/schedules') || [];
            renderSchedulesTable();
        } catch (err) {
            showFeedback('danger', err.message || 'Lưu lịch chạy thất bại.');
        }
    }

    async function handleDeleteSchedule(scheduleId) {
        if (!window.confirm('Bạn có chắc chắn muốn xóa giờ khởi hành này?')) return;
        try {
            await apiFetch(`/api/admin/schedules/${scheduleId}`, { method: 'DELETE' });
            state.schedules = await apiFetch('/api/admin/schedules') || [];
            renderSchedulesTable();
            showFeedback('success', 'Đã xóa lịch chạy.');
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể xóa lịch chạy.');
        }
    }

    // ==================== DRIVERS CRUD ====================

    function renderDriversTable() {
        const tbody = document.getElementById('driversTableBody');
        if (state.drivers.length === 0) {
            tbody.innerHTML = '<tr><td colspan="5" class="text-center text-muted py-3">Chưa có tài xế nào.</td></tr>';
            return;
        }
        tbody.innerHTML = state.drivers.map((d) => `
            <tr>
                <td class="fw-semibold">${escapeHtml(d.username)}</td>
                <td>${escapeHtml(d.fullName)}</td>
                <td><span class="badge text-bg-light border text-dark">${escapeHtml(d.role)}</span></td>
                <td>
                    <span class="badge ${d.active ? 'text-bg-success' : 'text-bg-secondary'}">
                        ${d.active ? 'Active' : 'Disabled'}
                    </span>
                </td>
                <td class="text-end text-nowrap">
                    <button type="button" class="btn btn-outline-primary btn-sm py-0 px-2 edit-driver-btn" data-id="${d.userId}">Sửa</button>
                    <button type="button" class="btn btn-outline-danger btn-sm py-0 px-2 delete-driver-btn" data-id="${d.userId}">Xóa</button>
                </td>
            </tr>
        `).join('');

        tbody.querySelectorAll('.edit-driver-btn').forEach((btn) =>
            btn.addEventListener('click', () => fillDriverForm(Number(btn.dataset.id)))
        );
        tbody.querySelectorAll('.delete-driver-btn').forEach((btn) =>
            btn.addEventListener('click', () => handleDeleteDriver(Number(btn.dataset.id)))
        );
    }

    function fillDriverForm(userId) {
        const d = state.drivers.find((item) => item.userId === userId);
        if (!d) return;
        document.getElementById('driverIdInput').value = d.userId;
        document.getElementById('driverFormTitle').textContent = `Cập nhật tài xế ${d.username}`;
        document.getElementById('driverUsernameInput').value = d.username;
        document.getElementById('driverFullNameInput').value = d.fullName;
        document.getElementById('driverPasswordInput').value = '';
        document.getElementById('driverPassHint').textContent = '(để trống nếu giữ mật khẩu cũ)';
        document.getElementById('driverActiveInput').checked = Boolean(d.active);
    }

    function resetDriverForm() {
        document.getElementById('driverForm').reset();
        document.getElementById('driverIdInput').value = '';
        document.getElementById('driverFormTitle').textContent = 'Thêm tài khoản tài xế';
        document.getElementById('driverPassHint').textContent = '(bắt buộc khi tạo mới)';
        document.getElementById('driverActiveInput').checked = true;
    }

    async function handleSaveDriver(event) {
        event.preventDefault();
        const id = document.getElementById('driverIdInput').value;
        const password = document.getElementById('driverPasswordInput').value;
        if (!id && !password.trim()) {
            showFeedback('warning', 'Vui lòng nhập mật khẩu cho tài xế mới.');
            return;
        }

        const payload = {
            username: document.getElementById('driverUsernameInput').value.trim(),
            fullName: document.getElementById('driverFullNameInput').value.trim(),
            password: password.trim() || null,
            active: document.getElementById('driverActiveInput').checked
        };

        try {
            if (id) {
                await apiFetch(`/api/admin/drivers/${id}`, {
                    method: 'PUT',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(payload)
                });
                showFeedback('success', 'Đã cập nhật tài khoản tài xế.');
            } else {
                await apiFetch('/api/admin/drivers', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(payload)
                });
                showFeedback('success', 'Đã tạo tài khoản tài xế mới (mật khẩu mã hóa BCrypt).');
            }
            resetDriverForm();
            state.drivers = await apiFetch('/api/admin/drivers') || [];
            renderDriversTable();
        } catch (err) {
            showFeedback('danger', err.message || 'Lưu tài khoản tài xế thất bại.');
        }
    }

    async function handleDeleteDriver(userId) {
        if (!window.confirm('Bạn có chắc chắn muốn xóa tài khoản tài xế này?')) return;
        try {
            await apiFetch(`/api/admin/drivers/${userId}`, { method: 'DELETE' });
            state.drivers = await apiFetch('/api/admin/drivers') || [];
            renderDriversTable();
            showFeedback('success', 'Đã xóa tài khoản tài xế.');
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể xóa tài khoản tài xế.');
        }
    }

    // ==================== UTILITIES ====================

    async function apiFetch(url, options = {}) {
        const res = await fetch(url, { cache: 'no-store', ...options });
        if (res.redirected) {
            window.location.href = res.url;
            return null;
        }
        if (res.status === 204) {
            return null;
        }
        if (!res.ok) {
            let msg = `Yêu cầu thất bại (HTTP ${res.status})`;
            try {
                const body = await res.json();
                if (body && body.message) msg = body.message;
                else if (body && body.error) msg = `${body.error} (${res.status})`;
            } catch (_) { /* ignore */ }
            throw new Error(msg);
        }
        return res.json();
    }

    function showFeedback(type, message) {
        const el = document.getElementById('adminFeedback');
        el.className = `alert alert-${type} py-2 px-3 small fw-semibold shadow-sm`;
        el.textContent = message;
        el.classList.remove('d-none');

        if (feedbackTimer) clearTimeout(feedbackTimer);
        feedbackTimer = setTimeout(() => el.classList.add('d-none'), 5000);
    }

    function parseGeoJsonPolyline(geojsonStr) {
        if (!geojsonStr) return [];
        try {
            const parsed = JSON.parse(geojsonStr);
            if (parsed && parsed.type === 'LineString' && Array.isArray(parsed.coordinates)) {
                return parsed.coordinates.map(([lng, lat]) => [lat, lng]);
            }
        } catch (_) { /* ignore */ }
        return [];
    }

    function formatDateTime(isoStr) {
        if (!isoStr) return '';
        const d = new Date(isoStr);
        if (Number.isNaN(d.getTime())) return isoStr;
        return d.toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit' });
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
