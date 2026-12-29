// 開直播：瀏覽器以 WebRTC（WHIP）推流，並在同一頁看聊天室
const $ = selector => document.querySelector(selector);
const root = $('.studio').dataset.api.replace(/\/$/, '');
const status = $('#status'), start = $('#start'), stop = $('#stop'), preview = $('#preview'), form = $('#broadcast'), messages = $('.messages');
let publisher, stream, socket, roomId, keepReplay, timers = [];

const csrf = () => document.cookie.split('; ').find(c => c.startsWith('XSRF-TOKEN='))?.slice(11) ?? '';
async function call(path, method = 'GET') {
    const response = await fetch(root + path, { method, headers: { 'X-XSRF-TOKEN': csrf() } });
    const text = await response.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch { /* 不是 JSON 的錯誤頁 */ }
    if (!response.ok) throw new Error(data?.message || '目前無法完成，請稍後再試');
    return data;
}

async function capture(source, mic) {
    if (source === 'camera') return navigator.mediaDevices.getUserMedia({ video: true, audio: mic });
    const screen = await navigator.mediaDevices.getDisplayMedia({ video: true, audio: false });
    if (mic) (await navigator.mediaDevices.getUserMedia({ audio: true })).getAudioTracks().forEach(track => screen.addTrack(track));
    return screen;
}

const publish = id => new Promise((resolve, reject) => {
    let connected = false;
    publisher = new window.MediaMTXWebRTCPublisher({
        // 由後端轉送給 MediaMTX，沿用網站的 https 與登入身分
        url: `${location.origin}${root}/admin/broadcast/${id}/whip`, stream, headers: () => ({ 'X-XSRF-TOKEN': csrf() }),
        // MediaMTX 的 HLS 只支援 H264、H265、AV1，VP8 沒有畫面
        videoCodec: 'h264', videoBitrate: 2500, audioCodec: 'opus', audioBitrate: 64, audioVoice: false,
        onConnected: () => { connected = true; resolve(); },
        onError: message => { if (connected) status.textContent = `推流中斷：${message}`; else reject(new Error('無法連線到直播伺服器，請確認伺服器已經啟用')); },
    });
});

function say(user, text) {
    const line = document.createElement('p');
    if (user) line.append(Object.assign(document.createElement('b'), { textContent: user }));
    line.append(text);
    const bottom = messages.scrollHeight - messages.scrollTop - messages.clientHeight < 60;
    messages.append(line);
    while (messages.children.length > 300) messages.firstChild.remove();
    if (bottom) messages.scrollTop = messages.scrollHeight;
}
function chat(id) {
    socket = new WebSocket(`${location.origin.replace('http', 'ws')}${root}/ws/chat?roomId=${encodeURIComponent(id)}`);
    socket.onmessage = event => { const m = JSON.parse(event.data); say(m.user, m.message); };
    socket.onclose = () => { if (roomId === id) setTimeout(() => roomId === id && chat(id), 3000); };
}
$('#chat').addEventListener('submit', event => {
    event.preventDefault();
    const input = $('#text');
    if (input.value.trim() && socket?.readyState === WebSocket.OPEN) { socket.send(input.value); input.value = ''; }
});

function onAir(live) {
    start.hidden = live; stop.hidden = !live; stop.disabled = false; start.disabled = false;
    $('.stage .live-dot').hidden = !live;
    $('#watch').hidden = !live;
    for (const field of form.querySelectorAll('input')) field.disabled = live;
    for (const field of $('#chat').elements) field.disabled = !live;
    timers.forEach(clearInterval); timers = [];
    $('#clock').textContent = $('#viewers').textContent = '';
    if (!live) return;
    $('#watch').href = `${root}/live/watch.html?room=${encodeURIComponent(roomId)}`;
    const began = Date.now(), two = n => String(n).padStart(2, '0');
    const tick = () => { const s = Math.floor((Date.now() - began) / 1000); $('#clock').textContent = `${two(Math.floor(s / 3600))}:${two(Math.floor(s / 60) % 60)}:${two(s % 60)}`; };
    const count = () => call(`/rooms/${encodeURIComponent(roomId)}`).then(room => { $('#viewers').textContent = `${room.viewerCount} 人在聊天室`; }).catch(() => {});
    tick(); count();
    timers = [setInterval(tick, 1000), setInterval(count, 5000)];
}
function release() {
    publisher?.close(); publisher = null;
    stream?.getTracks().forEach(track => track.stop()); stream = null;
    preview.srcObject = null;
}
async function end() {
    const id = roomId;
    if (!id) return release();
    roomId = null;
    stop.disabled = true;
    socket?.close();
    release();
    await call(`/rooms/${encodeURIComponent(id)}`, 'DELETE').catch(() => {});
    onAir(false);
    status.textContent = keepReplay ? '直播已結束，回放處理中，稍後會出現在「直播回放」' : '直播已結束';
}

form.addEventListener('submit', async event => {
    event.preventDefault();
    const data = new FormData(form), id = `live-${Date.now().toString(36)}`;
    start.disabled = true;
    try {
        status.textContent = '正在取得畫面';
        if (!navigator.mediaDevices) throw new Error('瀏覽器不允許擷取畫面，請改用 https 網址');
        stream = await capture(data.get('source'), data.has('mic'));
        preview.srcObject = stream;
        stream.getVideoTracks()[0].addEventListener('ended', end); // 在瀏覽器按下停止分享
        status.textContent = '正在連線';
        await publish(id);
        await call(`/rooms?${new URLSearchParams({ roomId: id, title: data.get('title'), keepReplay: data.has('replay') })}`, 'POST');
        roomId = id;
        keepReplay = data.has('replay');
        messages.replaceChildren();
        onAir(true);
        chat(id);
        status.textContent = '直播中';
    } catch (e) { release(); start.disabled = false; status.textContent = e.name === 'NotAllowedError' ? '沒有取得畫面權限，請允許後再試一次' : e.message; }
});
stop.addEventListener('click', end);
// 直接關掉分頁時也要結束直播，否則觀眾會一直看到這個房間；keepalive 讓請求在分頁關閉後仍會送出
addEventListener('pagehide', () => { if (roomId) fetch(`${root}/rooms/${encodeURIComponent(roomId)}`, { method: 'DELETE', headers: { 'X-XSRF-TOKEN': csrf() }, keepalive: true }); });
addEventListener('beforeunload', event => { if (roomId) event.preventDefault(); });
