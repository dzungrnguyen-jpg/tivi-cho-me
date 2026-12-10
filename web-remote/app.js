(() => {
  'use strict';

  const STORAGE_DB_URL = 'tivichome_firebase_url';
  const STORAGE_ROOM_KEY = 'tivichome_room_key';
  const STORAGE_MODE = 'tivichome_view_mode'; // 'mom' | 'admin'

  let state = {
    firebaseUrl: '',
    roomKey: '',
    mode: 'mom',
    lockedUntil: 0,
    tvStatus: null,
    sseSource: null,
    pollTimer: null,
    wakeLock: null,
    isRecordingMacro: false,
    recordedTokens: [],
    lastNightDismissAt: 0
  };

  // ==================== KHỞI TẠO & ĐỌC LINK TỰ CẤU HÌNH ====================
  function init() {
    parseUrlConfigIfPresent();

    state.firebaseUrl = (localStorage.getItem(STORAGE_DB_URL) || '').trim().replace(/\/+$/, '');
    state.roomKey = (localStorage.getItem(STORAGE_ROOM_KEY) || '').trim();

    const params = new URLSearchParams(window.location.search);
    if (params.get('mode') === 'admin') {
      state.mode = 'admin';
    } else if (params.get('mode') === 'mom') {
      state.mode = 'mom';
    } else {
      state.mode = localStorage.getItem(STORAGE_MODE) || (state.firebaseUrl ? 'mom' : 'admin');
    }

    // Nếu chưa có cấu hình Firebase lần đầu, mở màn hình Cài đặt để con nhập
    if (!state.firebaseUrl || !state.roomKey) {
      state.mode = 'admin';
    }

    registerServiceWorker();
    bindMomAntiTremorTiles();
    bindHoldToOpenAdmin();
    bindAdminControls();
    bindNightVeil();
    applyViewMode(state.mode);
    startRealtimeStatusSync();
    startNightCheckLoop();
  }

  function parseUrlConfigIfPresent() {
    // Cho phép gửi Magic Link sang Xiaomi Pad 7 dạng: https://.../?mode=mom#db=https://...&room=nha-me-8899
    if (window.location.hash && window.location.hash.length > 3) {
      const hashParams = new URLSearchParams(window.location.hash.substring(1));
      const db = hashParams.get('db');
      const room = hashParams.get('room');
      if (db && room) {
        localStorage.setItem(STORAGE_DB_URL, db.trim().replace(/\/+$/, ''));
        localStorage.setItem(STORAGE_ROOM_KEY, room.trim());
        localStorage.setItem(STORAGE_MODE, 'mom');
        history.replaceState(null, '', window.location.pathname + '?mode=mom');
      }
    }
  }

  function registerServiceWorker() {
    if ('serviceWorker' in navigator) {
      navigator.serviceWorker.register('./sw.js').catch(() => {});
    }
  }

  // ==================== CHUYỂN ĐỔI CHẾ ĐỘ MẸ <-> CON ====================
  function applyViewMode(mode) {
    state.mode = mode;
    localStorage.setItem(STORAGE_MODE, mode);
    const momView = document.getElementById('momView');
    const adminView = document.getElementById('adminView');

    if (mode === 'mom') {
      document.body.classList.add('mom-mode');
      momView.classList.remove('hidden');
      adminView.classList.add('hidden');
      requestScreenWakeLock();
      updateFullscreenTileLabel();
    } else {
      document.body.classList.remove('mom-mode');
      momView.classList.add('hidden');
      adminView.classList.remove('hidden');
      document.getElementById('cfgFirebaseUrl').value = state.firebaseUrl;
      document.getElementById('cfgRoomKey').value = state.roomKey;
    }
  }

  async function requestScreenWakeLock() {
    try {
      if ('wakeLock' in navigator && !state.wakeLock) {
        state.wakeLock = await navigator.wakeLock.request('screen');
        state.wakeLock.addEventListener('release', () => {
          state.wakeLock = null;
        });
      }
    } catch (_) {}
  }

  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible' && state.mode === 'mom') {
      requestScreenWakeLock();
    }
  });

  // ==================== BỘ LỌC CHỐNG RUNG TAY CHO MẸ ====================
  function bindMomAntiTremorTiles() {
    const tiles = document.querySelectorAll('.mom-tile');
    tiles.forEach((tile) => {
      // Bắt ngay tại thời điểm ngón tay vừa chạm vào vùng ô (pointerdown)
      // để kể cả khi tay Mẹ rung hoặc trượt nhẹ trong ô vẫn không bị trình duyệt hủy lệnh click!
      tile.addEventListener('pointerdown', (e) => {
        e.preventDefault();
        const now = Date.now();
        if (now < state.lockedUntil) {
          return;
        }

        const action = tile.dataset.action;
        const payload = tile.dataset.payload || '';
        const speakMsg = tile.dataset.speak || '';
        const customCooldown = parseInt(tile.dataset.cooldown || '4500', 10);

        if (action === 'FULLSCREEN_OR_RETRY') {
          handleFullscreenOrRetry();
          return;
        }

        state.lockedUntil = now + customCooldown;
        playGentleChime(action === 'POWER_OFF' ? 340 : 660);
        if (speakMsg) {
          speakVietnamese(speakMsg);
        }

        if (customCooldown >= 3000) {
          showCooldownBanner(action, payload, customCooldown);
        }

        sendCommandToTv(action, payload, 'tablet_mom');
      });
    });

    document.addEventListener('fullscreenchange', updateFullscreenTileLabel);
  }

  function handleFullscreenOrRetry() {
    if (!document.fullscreenElement && document.documentElement.requestFullscreen) {
      document.documentElement.requestFullscreen().catch(() => {});
      requestScreenWakeLock();
      playGentleChime(740);
      speakVietnamese('Đã mở rộng toàn màn hình cho Mẹ');
      return;
    }
    // Nếu đã ở Toàn màn hình rồi thì ô này đóng vai trò "Bấm mở lại kênh đang xem" nếu FPT Play bị đứng
    const lastCh = (state.tvStatus && state.tvStatus.currentChannel) || 'VTV3';
    state.lockedUntil = Date.now() + 4500;
    playGentleChime(660);
    speakVietnamese(`Đang tải lại kênh ${lastCh} cho Mẹ`);
    showCooldownBanner('CHANNEL', lastCh, 4500);
    sendCommandToTv('CHANNEL', lastCh, 'tablet_mom');
  }

  function updateFullscreenTileLabel() {
    const titleEl = document.getElementById('fullscreenTileTitle');
    const subEl = document.getElementById('fullscreenTileSub');
    if (!titleEl || !subEl) return;
    if (document.fullscreenElement) {
      titleEl.textContent = 'MỞ LẠI KÊNH';
      subEl.textContent = 'Bấm khi Tivi bị đứng hình';
    } else {
      titleEl.textContent = 'TOÀN MÀN HÌNH';
      subEl.textContent = 'Phóng to bảng nút bấm';
    }
  }

  function showCooldownBanner(action, payload, durationMs) {
    const overlay = document.getElementById('cooldownOverlay');
    const titleEl = document.getElementById('cooldownTitle');
    const subEl = document.getElementById('cooldownSub');
    const fillEl = document.getElementById('cooldownBarFill');

    if (action === 'CHANNEL') {
      titleEl.textContent = `📺 ĐANG MỞ KÊNH ${payload}`;
      subEl.textContent = 'Mẹ thả tay ra và chờ vài giây Tivi sẽ lên hình nhé...';
    } else if (action === 'POWER_ON') {
      titleEl.textContent = '🟢 ĐANG BẬT TIVI';
      subEl.textContent = 'Mẹ chờ một chút Tivi đang sáng lên...';
    } else if (action === 'POWER_OFF') {
      titleEl.textContent = '🔴 ĐANG TẮT TIVI';
      subEl.textContent = 'Đã gửi lệnh tắt Tivi cho Mẹ nghỉ ngơi...';
    }

    overlay.classList.remove('hidden');
    fillEl.style.width = '100%';

    const start = Date.now();
    const timer = setInterval(() => {
      const elapsed = Date.now() - start;
      const pct = Math.max(0, 100 - (elapsed / durationMs) * 100);
      fillEl.style.width = `${pct}%`;
      if (elapsed >= durationMs) {
        clearInterval(timer);
        overlay.classList.add('hidden');
      }
    }, 80);
  }

  // Giữ nút góc phải 3 giây mới vào cài đặt (chống Mẹ bấm nhầm thoát giao diện)
  function bindHoldToOpenAdmin() {
    const btn = document.getElementById('btnHoldAdmin');
    const fill = document.getElementById('holdProgressFill');
    let holdTimer = null;
    let holdStart = 0;

    const cancelHold = () => {
      if (holdTimer) {
        clearInterval(holdTimer);
        holdTimer = null;
      }
      fill.style.width = '0%';
    };

    btn.addEventListener('pointerdown', (e) => {
      e.preventDefault();
      holdStart = Date.now();
      holdTimer = setInterval(() => {
        const elapsed = Date.now() - holdStart;
        const pct = Math.min(100, (elapsed / 2800) * 100);
        fill.style.width = `${pct}%`;
        if (elapsed >= 2800) {
          cancelHold();
          applyViewMode('admin');
        }
      }, 60);
    });

    btn.addEventListener('pointerup', cancelHold);
    btn.addEventListener('pointerleave', cancelHold);
    btn.addEventListener('pointercancel', cancelHold);
  }

  // ==================== ÂM THANH & GIỌNG ĐỌC TIẾNG VIỆT ====================
  function playGentleChime(freq = 660) {
    try {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (!AudioCtx) return;
      const ctx = new AudioCtx();
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'sine';
      osc.frequency.setValueAtTime(freq, ctx.currentTime);
      gain.gain.setValueAtTime(0.18, ctx.currentTime);
      gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.28);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start();
      osc.stop(ctx.currentTime + 0.3);
      setTimeout(() => ctx.close().catch(() => {}), 450);
    } catch (_) {}
  }

  function speakVietnamese(text) {
    try {
      if (!('speechSynthesis' in window)) return;
      window.speechSynthesis.cancel();
      const utter = new SpeechSynthesisUtterance(text);
      utter.lang = 'vi-VN';
      utter.rate = 0.92; // Đọc chậm rãi, rõ chữ cho người lớn tuổi
      utter.pitch = 1.0;
      const voices = window.speechSynthesis.getVoices();
      const viVoice = voices.find((v) => v.lang && v.lang.toLowerCase().startsWith('vi'));
      if (viVoice) utter.voice = viVoice;
      window.speechSynthesis.speak(utter);
    } catch (_) {}
  }

  // ==================== CHẾ ĐỘ DỊU MÀN HÌNH BAN ĐÊM (22:30 - 05:30) ====================
  function bindNightVeil() {
    const veil = document.getElementById('nightVeil');
    veil.addEventListener('pointerdown', (e) => {
      e.preventDefault();
      state.lastNightDismissAt = Date.now();
      veil.classList.add('hidden');
      playGentleChime(580);
    });
  }

  function startNightCheckLoop() {
    setInterval(() => {
      if (state.mode !== 'mom') return;
      const now = new Date();
      const minutesOfDay = now.getHours() * 60 + now.getMinutes();
      const isLateNight = minutesOfDay >= 22 * 60 + 30 || minutesOfDay <= 5 * 60 + 30;
      const idleSinceWake = Date.now() - state.lastNightDismissAt > 8 * 60 * 1000;
      const veil = document.getElementById('nightVeil');
      if (isLateNight && idleSinceWake) {
        veil.classList.remove('hidden');
      }
    }, 30000);
  }

  // ==================== GIAO DIỆN QUẢN TRỊ 4G (SAMSUNG CỦA CON) ====================
  function bindAdminControls() {
    document.getElementById('btnSwitchToMom').addEventListener('click', () => {
      if (!state.firebaseUrl || !state.roomKey) {
        alert('Vui lòng nhập và lưu Firebase URL & Mã phòng ở mục cuối trang trước!');
        return;
      }
      applyViewMode('mom');
    });

    document.getElementById('btnRefreshStatus').addEventListener('click', () => {
      sendCommandToTv('INSPECT_UI', '', 'phone_son');
      fetchStatusOnce();
    });

    document.querySelectorAll('[data-adm-cmd]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const type = btn.dataset.admCmd;
        const pay = btn.dataset.admPay || '';
        if (state.isRecordingMacro && type === 'LAUNCH_FPT') {
          appendMacroToken('LAUNCH_FPT,WAIT:2500');
        }
        sendCommandToTv(type, pay, 'phone_son');
      });
    });

    document.querySelectorAll('[data-dpad]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const dir = btn.dataset.dpad;
        if (state.isRecordingMacro) {
          appendMacroToken(dir);
        }
        sendCommandToTv('DPAD', dir, 'phone_son');
      });
    });

    const volSlider = document.getElementById('admVolSlider');
    const volLabel = document.getElementById('admVolLabel');
    volSlider.addEventListener('input', () => {
      volLabel.textContent = `${volSlider.value}%`;
    });

    document.getElementById('btnSetVol').addEventListener('click', () => {
      sendCommandToTv('SET_VOL', String(volSlider.value), 'phone_son');
    });

    // Ghi kịch bản Macro từ xa
    const btnRec = document.getElementById('btnToggleRecordMacro');
    btnRec.addEventListener('click', () => {
      state.isRecordingMacro = !state.isRecordingMacro;
      if (state.isRecordingMacro) {
        state.recordedTokens = [];
        document.getElementById('macroStepsInput').value = '';
        btnRec.textContent = '⏹ Đang ghi... (Bấm phím Remote ở trên)';
        btnRec.classList.remove('amber');
        btnRec.classList.add('red');
      } else {
        btnRec.textContent = '⏺ Bắt đầu ghi thao tác';
        btnRec.classList.remove('red');
        btnRec.classList.add('amber');
      }
    });

    document.getElementById('macroChannelSelect').addEventListener('change', populateExistingMacroForChannel);

    document.getElementById('btnSaveMacroToTv').addEventListener('click', () => {
      const ch = document.getElementById('macroChannelSelect').value;
      const steps = document.getElementById('macroStepsInput').value.trim();
      state.isRecordingMacro = false;
      btnRec.textContent = '⏺ Bắt đầu ghi thao tác';
      btnRec.classList.remove('red');
      btnRec.classList.add('amber');

      const payload = JSON.stringify({ code: ch, deepLinkUri: '', macroSteps: steps });
      sendCommandToTv('SAVE_OVERRIDE', payload, 'phone_son');
      alert(steps
        ? `Đã gửi kịch bản mở kênh ${ch} lên TV!`
        : `Đã khôi phục chế độ Trợ năng tự dò thông minh cho kênh ${ch}!`);
    });

    document.getElementById('cfgSleepMode').addEventListener('change', (e) => {
      if (state.firebaseUrl && state.roomKey) {
        sendCommandToTv('SAVE_OVERRIDE', JSON.stringify({ sleepMode: e.target.value }), 'phone_son');
      }
    });

    document.getElementById('btnSaveConfig').addEventListener('click', () => {
      const url = document.getElementById('cfgFirebaseUrl').value.trim().replace(/\/+$/, '');
      const room = document.getElementById('cfgRoomKey').value.trim().replace(/[^a-zA-Z0-9_-]/g, '');
      if (!url.startsWith('https://') || !room) {
        alert('Vui lòng nhập đúng Firebase URL (bắt đầu bằng https://) và Mã phòng!');
        return;
      }
      state.firebaseUrl = url;
      state.roomKey = room;
      localStorage.setItem(STORAGE_DB_URL, url);
      localStorage.setItem(STORAGE_ROOM_KEY, room);
      document.getElementById('cfgNotice').textContent = '✅ Đã lưu và bắt đầu đồng bộ thời gian thực với TV!';
      startRealtimeStatusSync();
    });

    document.getElementById('btnCopyMomLink').addEventListener('click', async () => {
      if (!state.firebaseUrl || !state.roomKey) {
        alert('Hãy bấm Lưu kết nối trước khi chép link!');
        return;
      }
      const base = window.location.origin + window.location.pathname;
      const magicLink = `${base}?mode=mom#db=${encodeURIComponent(state.firebaseUrl)}&room=${encodeURIComponent(state.roomKey)}`;
      try {
        await navigator.clipboard.writeText(magicLink);
        document.getElementById('cfgNotice').textContent =
          '📋 Đã chép Link! Hãy gửi link này qua Zalo sang Xiaomi Pad 7 và bấm mở là tự động cài xong cho Mẹ!';
      } catch (_) {
        prompt('Chép đường dẫn này mở trên Xiaomi Pad 7 của Mẹ:', magicLink);
      }
    });
  }

  function appendMacroToken(token) {
    state.recordedTokens.push(token);
    document.getElementById('macroStepsInput').value = state.recordedTokens.join(',');
  }

  function populateExistingMacroForChannel() {
    if (!state.tvStatus || !state.tvStatus.channelOverrides) return;
    const ch = document.getElementById('macroChannelSelect').value;
    const ov = state.tvStatus.channelOverrides[ch];
    document.getElementById('macroStepsInput').value = (ov && ov.macroSteps) ? ov.macroSteps : '';
  }

  // ==================== ĐỒNG BỘ FIREBASE THỜI GIAN THỰC ====================
  async function sendCommandToTv(type, payload, source) {
    if (!state.firebaseUrl || !state.roomKey) {
      if (state.mode === 'mom') {
        applyViewMode('admin');
      } else {
        alert('Chưa cấu hình Firebase URL và Mã phòng!');
      }
      return;
    }

    const cmd = {
      id: `cmd_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
      type,
      payload,
      source,
      timestamp: Date.now()
    };

    try {
      const endpoint = `${state.firebaseUrl}/rooms/${encodeURIComponent(state.roomKey)}/command.json`;
      await fetch(endpoint, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(cmd)
      });
      if (state.mode === 'admin') {
        document.getElementById('admLastResult').textContent = `⏳ Vừa gửi lệnh: ${type} ${payload}`;
      }
    } catch (err) {
      if (state.mode === 'admin') {
        document.getElementById('admLastResult').textContent = `❌ Lỗi mạng khi gửi lệnh: ${err.message}`;
      }
    }
  }

  function startRealtimeStatusSync() {
    if (state.sseSource) {
      state.sseSource.close();
      state.sseSource = null;
    }
    if (state.pollTimer) {
      clearInterval(state.pollTimer);
      state.pollTimer = null;
    }
    if (!state.firebaseUrl || !state.roomKey) return;

    fetchStatusOnce();

    const statusUrl = `${state.firebaseUrl}/rooms/${encodeURIComponent(state.roomKey)}/status.json`;
    try {
      const es = new EventSource(statusUrl);
      es.addEventListener('put', (ev) => {
        try {
          const parsed = JSON.parse(ev.data);
          if (parsed && parsed.path === '/' && parsed.data) {
            updateTvStatusUi(parsed.data);
          } else {
            fetchStatusOnce();
          }
        } catch (_) {}
      });
      es.addEventListener('patch', () => fetchStatusOnce());
      state.sseSource = es;
    } catch (_) {}

    // Kiểm tra định kỳ mỗi 12 giây để cập nhật chính xác trạng thái Online/Offline
    state.pollTimer = setInterval(fetchStatusOnce, 12000);
  }

  async function fetchStatusOnce() {
    if (!state.firebaseUrl || !state.roomKey) return;
    try {
      const url = `${state.firebaseUrl}/rooms/${encodeURIComponent(state.roomKey)}/status.json`;
      const res = await fetch(url, { cache: 'no-store' });
      if (!res.ok) return;
      const data = await res.json();
      if (data) {
        updateTvStatusUi(data);
      }
    } catch (_) {}
  }

  function updateTvStatusUi(status) {
    state.tvStatus = status;
    const ageMs = Date.now() - (status.lastSeen || 0);
    const isOnline = Boolean(status.online) && ageMs < 55000;
    const isSleeping = Boolean(status.tvSleeping);
    const curCh = status.currentChannel || '--';
    const vol = typeof status.volumePercent === 'number' ? status.volumePercent : '--';

    // 1. Cập nhật trên màn hình của Mẹ
    const dot = document.getElementById('momOnlineDot');
    const onlineTxt = document.getElementById('momOnlineText');
    const infoTxt = document.getElementById('momCurrentInfo');

    dot.className = `status-dot ${isOnline ? 'online' : 'offline'}`;
    onlineTxt.textContent = isOnline
      ? (isSleeping ? 'Tivi đang nghỉ (Bấm kênh để mở)' : 'Tivi sẵn sàng')
      : 'Tivi đang mất kết nối Wi-Fi';

    infoTxt.textContent = isSleeping
      ? '🌙 Tivi đang tắt màn hình'
      : `📺 Kênh: ${curCh}  •  🔊 Âm lượng: ${status.muted ? 'Đang tắt tiếng' : vol + '%'}`;

    // Đánh dấu viền xanh lá nổi bật cho ô kênh đang xem
    document.querySelectorAll('.mom-tile[data-action="CHANNEL"]').forEach((tile) => {
      const isCurrent = !isSleeping && tile.dataset.payload === curCh;
      tile.classList.toggle('active-channel', isCurrent);
      let tag = tile.querySelector('.active-tag');
      if (isCurrent && !tag) {
        tag = document.createElement('span');
        tag.className = 'active-tag';
        tag.textContent = 'ĐANG XEM';
        tile.appendChild(tag);
      } else if (!isCurrent && tag) {
        tag.remove();
      }
    });

    // 2. Cập nhật trên màn hình 4G Samsung của Con
    document.getElementById('admOnline').textContent = isOnline
      ? `🟢 ONLINE (${Math.max(1, Math.round(ageMs / 1000))}s trước)`
      : '🔴 OFFLINE / MẤT MẠNG';
    document.getElementById('admPower').textContent = isSleeping ? '🌙 Đang Tắt / Ngủ' : '☀️ Đang Sáng';
    document.getElementById('admChannelVol').textContent = `${curCh} • 🔊 ${status.muted ? 'Mute' : vol + '%'}`;
    document.getElementById('admA11y').textContent = status.accessibilityConnected
      ? '✅ Đang hoạt động'
      : '⚠️ Chưa bật trên TV!';

    if (status.lastActionResult) {
      document.getElementById('admLastResult').textContent = `📺 TV báo: ${status.lastActionResult}`;
    }

    if (typeof status.volumePercent === 'number') {
      document.getElementById('admVolSlider').value = status.volumePercent;
      document.getElementById('admVolLabel').textContent = `${status.volumePercent}%`;
    }

    if (status.sleepMode) {
      document.getElementById('cfgSleepMode').value = status.sleepMode;
    }

    // Hiển thị các chữ đang có trên màn hình TV (bấm vào chip chữ nào sẽ gửi lệnh click chữ đó từ xa!)
    const box = document.getElementById('admScreenTexts');
    const texts = Array.isArray(status.screenTexts) ? status.screenTexts : [];
    if (texts.length === 0) {
      box.innerHTML = '<span style="color:#64748b;font-size:13px;">Không có chữ hiển thị (hoặc đang phát video toàn màn hình)</span>';
    } else {
      box.innerHTML = '';
      texts.forEach((t) => {
        const chip = document.createElement('button');
        chip.type = 'button';
        chip.className = 'screen-chip';
        chip.style.cursor = 'pointer';
        chip.textContent = t;
        chip.title = 'Bấm để chọn dòng chữ này trên TV';
        chip.addEventListener('click', () => {
          if (state.isRecordingMacro) {
            appendMacroToken(`TEXT:${t}`);
          }
          sendCommandToTv('MACRO_PLAY', `TEXT:${t}`, 'phone_son');
        });
        box.appendChild(chip);
      });
    }
  }

  window.addEventListener('DOMContentLoaded', init);
})();
