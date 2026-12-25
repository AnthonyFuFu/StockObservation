import { API, api, failed, html, render } from '../common/site.js';

const since = start => { const m = Math.max(0, Math.floor((Date.now() - new Date(start)) / 60000)); return m < 60 ? `${m} 分鐘前開播` : `${Math.floor(m / 60)} 小時 ${m % 60} 分鐘前開播`; };
const load = () => api('/rooms').then(rooms => render('#list', rooms.length
    ? html`<div class="rooms">${rooms.map(r => html`<a class="room" href="${API}/live/watch.html?room=${encodeURIComponent(r.roomId)}"><span class="top"><span class="live">直播中</span><span>${r.viewerCount} 人觀看</span></span><h3>${r.title}</h3><p class="soft">${r.streamerName}，${since(r.startedAt)}</p></a>`)}</div>`
    : html`<div class="empty"><p>目前沒有直播。先訂閱喜歡的專家，開播時就能直接觀看。</p><a class="button" href="${API}/mentor/index.html">認識專家</a></div>`)).catch(e => failed('#list', e));
load();
setInterval(load, 10000);
