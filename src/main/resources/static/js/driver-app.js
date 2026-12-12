(() => {
    'use strict';

    const state = {
        currentShift: null,
        options: { routes: [], buses: [], activeBusIds: [] },
        busy: false
    };

    const dom = {};
    let incidentModal = null;
    let endShiftModal = null;
    let feedbackTimer = null;

    document.addEventListener('DOMContentLoaded', () => {
        cacheDom();
        incidentModal = new bootstrap.Modal(dom.incidentModalEl);
        endShiftModal = new bootstrap.Modal(dom.endShiftModalEl);
        bindEvents();
        initialize();
    });

    function cacheDom() {
        dom.statusFeedback = document.getElementById('statusFeedback');
        dom.loadingSection = document.getElementById('loadingSection');
        dom.startShiftSection = document.getElementById('startShiftSection');
        dom.activeShiftSection = document.getElementById('activeShiftSection');

        dom.startShiftForm = document.getElementById('startShiftForm');
        dom.routeSelect = document.getElementById('routeSelect');
        dom.busSelect = document.getElementById('busSelect');
        dom.startShiftBtn = document.getElementById('startShiftBtn');

        dom.shiftStartTimeText = document.getElementById('shiftStartTimeText');
        dom.activeRouteTitle = document.getElementById('activeRouteTitle');
        dom.activeBusInfo = document.getElementById('activeBusInfo');
        dom.currentCrowdingBadge = document.getElementById('currentCrowdingBadge');
        dom.crowdingButtons = Array.from(document.querySelectorAll('.crowding-btn'));

        dom.incidentModalEl = document.getElementById('incidentModal');
        dom.incidentForm = document.getElementById('incidentForm');
        dom.incidentTitle = document.getElementById('incidentTitle');
        dom.incidentRemarks = document.getElementById('incidentRemarks');
        dom.submitIncidentBtn = document.getElementById('submitIncidentBtn');

        dom.endShiftBtn = document.getElementById('endShiftBtn');
        dom.endShiftModalEl = document.getElementById('endShiftModal');
        dom.confirmEndShiftBtn = document.getElementById('confirmEndShiftBtn');
    }

    function bindEvents() {
        dom.startShiftForm.addEventListener('submit', handleStartShift);

        dom.crowdingButtons.forEach((btn) => {
            btn.addEventListener('click', () => {
                const level = btn.getAttribute('data-crowding');
                if (level) {
                    handleUpdateCrowding(level);
                }
            });
        });

        dom.incidentForm.addEventListener('submit', handleReportIncident);
        dom.endShiftBtn.addEventListener('click', () => endShiftModal.show());
        dom.confirmEndShiftBtn.addEventListener('click', handleEndShift);
    }

    async function initialize() {
        dom.loadingSection.classList.remove('d-none');
        dom.startShiftSection.classList.add('d-none');
        dom.activeShiftSection.classList.add('d-none');

        try {
            const [shiftRes, optionsData] = await Promise.all([
                apiFetch('/api/driver/shifts/current', { method: 'GET' }, true),
                apiFetch('/api/driver/options', { method: 'GET' })
            ]);

            if (optionsData) {
                state.options = optionsData;
                renderOptions();
            }

            if (shiftRes && shiftRes.status === 200) {
                state.currentShift = await shiftRes.json();
            } else {
                state.currentShift = null;
            }

            renderView();
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể tải dữ liệu ca trực.');
            renderView();
        } finally {
            dom.loadingSection.classList.add('d-none');
        }
    }

    function renderOptions() {
        const routes = state.options.routes || [];
        const buses = state.options.buses || [];
        const activeBusSet = new Set(state.options.activeBusIds || []);

        if (routes.length === 0) {
            dom.routeSelect.innerHTML = '<option value="">Không có tuyến hoạt động</option>';
        } else {
            dom.routeSelect.innerHTML = '<option value="">-- Chọn tuyến xe --</option>' +
                routes.map((r) => `<option value="${r.routeId}">${escapeHtml(r.routeCode)} — ${escapeHtml(r.routeName)}</option>`).join('');
        }

        if (buses.length === 0) {
            dom.busSelect.innerHTML = '<option value="">Không có xe buýt khả dụng</option>';
        } else {
            dom.busSelect.innerHTML = '<option value="">-- Chọn xe buýt --</option>' +
                buses.map((b) => {
                    const busy = activeBusSet.has(b.busId);
                    const suffix = busy ? ' (Đang chạy ca khác)' : '';
                    return `<option value="${b.busId}" ${busy ? 'disabled' : ''}>${escapeHtml(b.busCode)} — ${escapeHtml(b.plateNumber)}${suffix}</option>`;
                }).join('');
        }
    }

    function renderView() {
        if (state.currentShift) {
            dom.startShiftSection.classList.add('d-none');
            dom.activeShiftSection.classList.remove('d-none');

            const s = state.currentShift;
            dom.activeRouteTitle.textContent = `${s.routeCode} — ${s.routeName}`;
            dom.activeBusInfo.textContent = `${s.busCode} (${s.plateNumber})`;
            dom.shiftStartTimeText.textContent = s.startTime ? `Bắt đầu: ${formatTime(s.startTime)}` : '';
            updateCrowdingUI(s.crowdingLevel);
        } else {
            dom.activeShiftSection.classList.add('d-none');
            dom.startShiftSection.classList.remove('d-none');
        }
    }

    function updateCrowdingUI(level) {
        const labels = {
            LOW: { text: 'LOW • Thưa khách', cls: 'text-success' },
            MODERATE: { text: 'MODERATE • Trung bình', cls: 'text-warning' },
            FULL: { text: 'FULL • Đông khách', cls: 'text-danger' }
        };
        const info = labels[level] || { text: level || 'N/A', cls: 'text-secondary' };
        dom.currentCrowdingBadge.textContent = info.text;
        dom.currentCrowdingBadge.className = info.cls;

        dom.crowdingButtons.forEach((btn) => {
            const isSelected = btn.getAttribute('data-crowding') === level;
            btn.classList.toggle('selected-ring', isSelected);
            const check = btn.querySelector('.crowding-check');
            if (check) {
                check.classList.toggle('d-none', !isSelected);
            }
        });
    }

    async function handleStartShift(event) {
        event.preventDefault();
        if (state.busy) return;

        const routeId = Number(dom.routeSelect.value);
        const busId = Number(dom.busSelect.value);
        if (!routeId || !busId) {
            showFeedback('warning', 'Vui lòng chọn đầy đủ tuyến và xe buýt.');
            return;
        }

        state.busy = true;
        dom.startShiftBtn.disabled = true;
        try {
            const started = await apiFetch('/api/driver/shifts/start', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ routeId, busId })
            });
            if (started) {
                state.currentShift = started;
                renderView();
                showFeedback('success', `Đã bắt đầu ca trực trên ${started.busCode} (${started.routeCode})!`);
            }
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể bắt đầu ca trực.');
        } finally {
            state.busy = false;
            dom.startShiftBtn.disabled = false;
        }
    }

    async function handleUpdateCrowding(level) {
        if (state.busy || !state.currentShift) return;
        state.busy = true;
        dom.crowdingButtons.forEach((b) => { b.disabled = true; });

        try {
            const updated = await apiFetch(`/api/driver/shifts/${state.currentShift.shiftId}/crowding`, {
                method: 'PATCH',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ crowdingLevel: level })
            });
            if (updated) {
                state.currentShift = updated;
                updateCrowdingUI(updated.crowdingLevel);
                showFeedback('success', `Đã cập nhật mật độ hành khách: ${updated.crowdingLevel}`);
            }
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể cập nhật mật độ hành khách.');
        } finally {
            state.busy = false;
            dom.crowdingButtons.forEach((b) => { b.disabled = false; });
        }
    }

    async function handleReportIncident(event) {
        event.preventDefault();
        if (state.busy || !state.currentShift) return;

        const selectedType = dom.incidentForm.querySelector('input[name="incidentType"]:checked');
        const incidentType = selectedType ? selectedType.value : 'TRAFFIC_JAM';
        const title = dom.incidentTitle.value.trim();
        const remarks = dom.incidentRemarks.value.trim();

        if (!title) {
            showFeedback('warning', 'Vui lòng nhập tiêu đề sự cố.');
            return;
        }

        state.busy = true;
        dom.submitIncidentBtn.disabled = true;
        try {
            const created = await apiFetch('/api/driver/incidents', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    routeId: state.currentShift.routeId,
                    busId: state.currentShift.busId,
                    incidentType,
                    title,
                    remarks: remarks || null
                })
            });
            if (created) {
                incidentModal.hide();
                dom.incidentForm.reset();
                document.getElementById('typeTraffic').checked = true;
                showFeedback('success', `Đã phát cảnh báo sự cố "${created.title}" tới sinh viên & quản trị viên!`);
            }
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể gửi báo cáo sự cố.');
        } finally {
            state.busy = false;
            dom.submitIncidentBtn.disabled = false;
        }
    }

    async function handleEndShift() {
        if (state.busy || !state.currentShift) return;
        state.busy = true;
        dom.confirmEndShiftBtn.disabled = true;

        try {
            const ended = await apiFetch(`/api/driver/shifts/${state.currentShift.shiftId}/end`, {
                method: 'POST'
            });
            if (ended) {
                endShiftModal.hide();
                state.currentShift = null;
                const optionsData = await apiFetch('/api/driver/options', { method: 'GET' });
                if (optionsData) {
                    state.options = optionsData;
                    renderOptions();
                }
                renderView();
                showFeedback('info', 'Đã kết thúc ca trực. Xe đã được gỡ khỏi bản đồ live.');
            }
        } catch (err) {
            showFeedback('danger', err.message || 'Không thể kết thúc ca trực.');
        } finally {
            state.busy = false;
            dom.confirmEndShiftBtn.disabled = false;
        }
    }

    async function apiFetch(url, options = {}, returnRawResponse = false) {
        const res = await fetch(url, {
            cache: 'no-store',
            ...options
        });
        if (res.redirected) {
            window.location.href = res.url;
            return null;
        }
        if (returnRawResponse) {
            if (!res.ok && res.status !== 204) {
                throw new Error(await extractErrorMessage(res));
            }
            return res;
        }
        if (res.status === 204) {
            return null;
        }
        if (!res.ok) {
            throw new Error(await extractErrorMessage(res));
        }
        return res.json();
    }

    async function extractErrorMessage(res) {
        try {
            const body = await res.json();
            if (body && body.message) return body.message;
            if (body && body.error) return `${body.error} (${res.status})`;
        } catch (_) {
            // ignore parse error
        }
        return `Yêu cầu thất bại (HTTP ${res.status})`;
    }

    function showFeedback(type, message) {
        dom.statusFeedback.className = `alert alert-${type} py-2 px-3 small fw-semibold shadow-sm`;
        dom.statusFeedback.textContent = message;
        dom.statusFeedback.classList.remove('d-none');

        if (feedbackTimer) {
            clearTimeout(feedbackTimer);
        }
        feedbackTimer = setTimeout(() => {
            dom.statusFeedback.classList.add('d-none');
        }, 5000);
    }

    function formatTime(isoStr) {
        const d = new Date(isoStr);
        if (Number.isNaN(d.getTime())) return isoStr;
        return d.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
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
