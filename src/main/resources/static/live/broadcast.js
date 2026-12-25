import { $, api, loginUrl, me } from '../common/site.js';

const status = $('#status'), start = $('#start'), stop = $('#stop'), preview = $('#preview');
let publisher, stream, roomId;

const user = await me;
if (!user.username) location.replace(loginUrl());
else if (!['MENTOR', 'ADMIN'].includes(user.role)) status.textContent = '只有專家可以開直播。想成為專家，請聯絡管理員。';
else { $('.studio').hidden = false; $('#room').value = `room${Date.now().toString().slice(-6)}`; }

async function capture(source, mic) {
    if (source === 'camera') return navigator.mediaDevices.getUserMedia({ video: true, audio: mic });
    const screen = await navigator.mediaDevices.getDisplayMedia({ video: true, audio: false });
    if (mic) (await navigator.mediaDevices.getUserMedia({ audio: true })).getAudioTracks().forEach(track => screen.addTrack(track));
    return screen;
}

/** 直接以 WebRTC（WHIP）推流到 MediaMTX，不經過 WebFlux */
const publish = id => new Promise((resolve, reject) => {
    let connected = false;
    publisher = new window.MediaMTXWebRTCPublisher({
        url: `http://${location.hostname}:8889/${id}/whip`, stream,
        // MediaMTX 的 HLS 只支援 H264、H265、AV1，VP8 沒有畫面
        videoCodec: 'h264', videoBitrate: 2500, audioCodec: 'opus', audioBitrate: 64, audioVoice: false,
        onConnected: () => { connected = true; resolve(); },
        onError: message => { if (connected) status.textContent = `推流中斷：${message}`; else reject(new Error(`無法連線到直播伺服器：${message}`)); },
    });
});

function release() {
    publisher?.close(); publisher = null;
    stream?.getTracks().forEach(track => track.stop()); stream = null;
    preview.srcObject = null;
}
async function end() {
    stop.disabled = true;
    release();
    if (roomId) await api(`/rooms/${encodeURIComponent(roomId)}`, { method: 'DELETE' }).catch(() => {});
    roomId = null;
    status.textContent = '直播已結束';
    start.disabled = false;
}
$('#form').addEventListener('submit', async event => {
    event.preventDefault();
    const data = new FormData(event.target), id = data.get('room');
    start.disabled = true;
    try {
        status.textContent = '正在取得畫面';
        stream = await capture(data.get('source'), data.has('mic'));
        preview.srcObject = stream;
        stream.getVideoTracks()[0].addEventListener('ended', end); // 在瀏覽器按下停止分享
        status.textContent = '正在連線';
        await publish(id);
        await api(`/rooms?${new URLSearchParams({ roomId: id, title: data.get('title') })}`, { method: 'POST' });
        roomId = id;
        status.textContent = '直播中';
        stop.disabled = false;
    } catch (e) { release(); status.textContent = e.name === 'NotAllowedError' ? '沒有取得畫面權限，請允許後再試一次' : e.message; start.disabled = false; }
});
stop.addEventListener('click', end);
