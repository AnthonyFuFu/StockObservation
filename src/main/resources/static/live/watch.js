import { $, API, api, gate, html, loginUrl, render } from '../common/site.js';

const roomId = new URLSearchParams(location.search).get('room') ?? '';
const path = encodeURIComponent(roomId);

/** 直播已經結束；之後不再重試畫面與聊天室 */
let over = false;
function finish() {
    over = true;
    clearInterval(timer);
    hls?.destroy();
    socket?.close();
    gate('直播已經結束', '謝謝觀看。你可以看看其他直播，或複習專家的課程。', `${API}/live/index.html`, '查看其他直播');
}
let timer;
/** 更新人數，並確認專家是否已經結束直播 */
async function refresh() {
    if (over) return;
    try { const { viewerCount } = await api(`/rooms/${path}`); if (!over) $('#viewers').textContent = `${viewerCount} 人在聊天室`; }
    catch (e) { if (e.status === 404 && !over) finish(); }
}

async function open() {
    let room, access;
    try { [room, access] = await Promise.all([api(`/rooms/${path}`), api(`/rooms/${path}/access`)]); }
    catch (e) { return gate('直播已經結束', '這個直播間不存在，或是已經收播。', `${API}/live/index.html`, '查看其他直播'); }
    document.title = `${room.title}｜Stock Observation`;
    if (!access.signedIn) return gate(room.title, `這是${room.streamerName}的直播，登入並訂閱後就能觀看。`, loginUrl(), '登入');
    if (!access.allowed) return gate(room.title, `訂閱${room.streamerName}後就能觀看直播並參與聊天室。`, room.mentorId ? `${API}/mentor/detail.html?id=${room.mentorId}` : `${API}/mentor/index.html`, '前往訂閱');
    render('#page', html`<div class="theater"><section class="stage"><video id="video" controls autoplay muted playsinline></video><div class="info"><span class="live">直播中</span><h1>${room.title}</h1><p class="soft">${room.streamerName}<span id="viewers"></span></p><p class="soft" id="status" role="status">正在連線</p></div></section>
        <aside class="chat"><h2>聊天室</h2><div class="messages" id="messages" role="log"></div><form id="chat"><label class="sr" for="text">訊息</label><input id="text" maxlength="300" placeholder="輸入訊息" autocomplete="off" required><button type="submit" class="button">送出</button></form></aside></div>`);
    play();
    chat();
    refresh();
    timer = setInterval(refresh, 10000);
}

/** 畫面由後端代理，每次請求都會檢查訂閱 */
let hls;
async function play() {
    if (over) return;
    const video = $('#video'), status = $('#status'), source = `${API}/live/${path}/index.m3u8`;
    const waiting = '等待畫面，會自動重試';
    // 要用完整版：精簡版（light）不支援影像與聲音分開的直播，開麥克風就沒有畫面
    if (!window.Hls) await new Promise((resolve, reject) => { const s = document.createElement('script'); s.src = `${API}/vendor/hls.min.js`; s.onload = resolve; s.onerror = reject; document.head.append(s); });
    if (!Hls.isSupported()) { video.src = source; status.textContent = ''; return; } // Safari 直接播放
    if (over) return;
    hls = new Hls();
    hls.on(Hls.Events.MANIFEST_PARSED, () => { status.textContent = '目前為靜音，可以在播放器開啟聲音'; video.play().catch(() => {}); });
    hls.on(Hls.Events.ERROR, (event, data) => { if (data.fatal) { status.textContent = waiting; hls.destroy(); setTimeout(play, 5000); refresh(); } });
    hls.loadSource(source);
    hls.attachMedia(video);
}

let socket;
const say = content => { const box = $('#messages'), bottom = box.scrollHeight - box.scrollTop - box.clientHeight < 60; box.insertAdjacentHTML('beforeend', content.text); while (box.children.length > 300) box.firstChild.remove(); if (bottom) box.scrollTop = box.scrollHeight; };
function chat() {
    if (over) return;
    socket = new WebSocket(`${location.origin.replace('http', 'ws')}${API}/ws/chat?roomId=${path}`);
    socket.onopen = () => say(html`<p class="note">已進入聊天室</p>`);
    socket.onmessage = event => { const m = JSON.parse(event.data); say(html`<p title="${m.time}"><b>${m.user}</b>${m.message}</p>`); };
    socket.onclose = event => { if (event.code === 1008) say(html`<p class="note">沒有進入聊天室的權限</p>`); else if (!over) setTimeout(chat, 3000); };
}
document.addEventListener('submit', event => {
    if (event.target.id !== 'chat') return;
    event.preventDefault();
    const input = $('#text');
    if (input.value.trim() && socket?.readyState === WebSocket.OPEN) { socket.send(input.value); input.value = ''; }
});
open();
