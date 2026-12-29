// 前台共用：頁首頁尾、API、登入狀態與卡片。所有頁面以 <script type="module"> 載入。
export const API = '/api';
export const $ = (selector, root = document) => root.querySelector(selector);

// ── HTML 樣板：插入的值會自動跳脫，巢狀的 html`` 與陣列維持原樣 ──
class Html { constructor(text) { this.text = text; } toString() { return this.text; } }
const escape = value => value instanceof Html ? value.text : Array.isArray(value) ? value.map(escape).join('')
    : value == null || value === false ? '' : String(value).replace(/[&<>"']/g, c => `&#${c.charCodeAt(0)};`);
export const html = (parts, ...values) => new Html(parts.reduce((out, part, i) => out + escape(values[i - 1]) + part));
export const render = (target, content) => { (typeof target === 'string' ? $(target) : target).innerHTML = escape(content); };

// ── API ──
const cookie = name => document.cookie.split('; ').find(c => c.startsWith(name + '='))?.slice(name.length + 1) ?? '';
export class ApiError extends Error { constructor(status, message) { super(message); this.status = status; } }
export async function api(path, { method = 'GET', body } = {}) {
    const headers = method === 'GET' ? {} : { 'X-XSRF-TOKEN': cookie('XSRF-TOKEN') };
    if (body) headers['Content-Type'] = 'application/json';
    const response = await fetch(API + path, { method, headers, body: body && JSON.stringify(body) });
    const text = await response.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch { /* 不是 JSON 的錯誤頁 */ }
    if (!response.ok) throw new ApiError(response.status, response.status === 429 ? '嘗試次數太多，請五分鐘後再試' : data?.message || '目前無法完成，請稍後再試');
    return data;
}

// ── 登入狀態 ──
export const me = api('/auth/me').catch(() => ({}));
export const loginUrl = () => `${API}/account/login.html?next=${encodeURIComponent(location.pathname + location.search)}`;
/** 執行需要登入的動作；沒有登入時前往登入頁，登入後回到這一頁 */
export async function signedIn(action) {
    if (!(await me).username) { location.href = loginUrl(); return null; }
    try { return await action(); } catch (e) { if (e.status === 401) { location.href = loginUrl(); return null; } throw e; }
}

// ── 格式 ──
export const number = (value, digits = 2) => value == null ? '–' : Number(value).toLocaleString('zh-TW', { minimumFractionDigits: digits, maximumFractionDigits: digits });
export const price = value => value === 0 ? '免費' : `NT$ ${number(value, 0)}`;
export const signed = (value, suffix = '') => value == null ? '–' : `${value > 0 ? '+' : ''}${number(value)}${suffix}`;
export const tone = value => value > 0 ? 'up' : value < 0 ? 'down' : '';
export const lots = shares => shares == null ? '–' : number(Math.round(shares / 1000), 0);
/** 台北時間，例如 12/31（週四）20:00 */
export const when = iso => new Date(iso).toLocaleString('zh-TW', { timeZone: 'Asia/Taipei', month: 'numeric', day: 'numeric', weekday: 'short', hour: '2-digit', minute: '2-digit', hour12: false }).replaceAll(' ', '');
export const day = iso => iso ? iso.slice(0, 10).replaceAll('-', '/') : '';

// ── 卡片 ──
export const mentorCard = m => html`<a class="mentor" href="${API}/mentor/detail.html?id=${m.id}">
    <div class="portrait"><b aria-hidden="true">${m.name.slice(0, 1)}</b>${m.introVideoUrl && html`<video src="${m.introVideoUrl}#t=0.5" muted playsinline preload="metadata" tabindex="-1" aria-hidden="true"></video>`}${m.liveRoomId && html`<span class="live">直播中</span>`}</div>
    <div class="body"><h3>${m.name}</h3><p class="soft">${m.headline}</p><p class="meta"><span>${m.years} 年資歷</span><span>${number(m.subscribers, 0)} 人訂閱</span>${m.courses > 0 && html`<span>${m.courses} 門課程</span>`}</p></div></a>`;
export const courseCard = c => html`<a class="course" href="${API}/course/detail.html?id=${c.id}">
    <p class="top"><span class="tag">${c.level}</span>${c.reviews > 0 && html`<span class="rating num">${number(c.rating, 1)} 分<small>${c.reviews} 則評價</small></span>`}</p><h3>${c.title}</h3><p class="soft">${c.summary}</p>
    <p class="foot"><span>${c.mentorName}，${c.lessons} 個單元</span><span class="price">${price(c.price)}</span></p></a>`;
const since = start => { const m = Math.max(0, Math.floor((Date.now() - new Date(start)) / 60000)); return m < 1 ? '剛剛開播' : m < 60 ? `${m} 分鐘前開播` : `${Math.floor(m / 60)} 小時 ${m % 60} 分鐘前開播`; };
export const roomCard = r => html`<a class="room" href="${API}/live/watch.html?room=${encodeURIComponent(r.roomId)}">
    <span class="top"><span class="live">直播中</span><span>${r.viewerCount} 人觀看</span></span><h3>${r.title}</h3><p class="soft">${r.streamerName}，${since(r.startedAt)}</p></a>`;
export const scheduleCard = s => html`<a class="schedule" href="${API}/mentor/detail.html?id=${s.mentorId}"><time class="num" datetime="${s.startsAt}">${when(s.startsAt)}</time><h3>${s.title}</h3>${s.description && html`<p class="soft">${s.description}</p>`}<p class="by">${s.mentorName}</p></a>`;
export const replayCard = r => html`<a class="schedule" href="${API}/live/replay.html?id=${r.id}"><span class="soft num">${day(r.startedAt)}，${Math.max(1, Math.round(r.durationSeconds / 60))} 分鐘</span><h3>${r.title}</h3><p class="by">${r.mentorName}</p></a>`;
/** 不能觀看時，整頁換成說明與下一步 */
export const gate = (title, text, url, label) => render('#page', html`<div class="wrap"><div class="gate"><h1>${title}</h1><p class="soft">${text}</p><a class="button button-gold" href="${url}">${label}</a></div></div>`);
export const failed = (target, error) => render(target, html`<p class="empty">${error.message}</p>`);

// ── 頁首、頁尾 ──
const LINKS = [['stock', '看盤', '/stock/index.html'], ['mentor', '專家', '/mentor/index.html'], ['live', '直播', '/live/index.html'], ['course', '課程', '/course/index.html']];
const here = location.pathname.replace(API, '').split('/')[1];
render('.site-head', html`<div class="wrap"><a class="brand" href="${API}/index.html"><img src="${API}/common/icon.svg" alt="" width="34" height="34"><span>Stock Observation</span></a>
    <nav id="site-nav" aria-label="主要功能">${LINKS.map(([key, name, url]) => html`<a href="${API}${url}" ${here === key ? html`aria-current="page"` : ''}>${name}</a>`)}</nav>
    <div class="member"></div><button type="button" class="button menu" aria-expanded="false" aria-controls="site-nav">選單</button></div>`);
$('.menu').addEventListener('click', event => event.currentTarget.setAttribute('aria-expanded', $('#site-nav').classList.toggle('is-open')));
render('.site-foot', html`<div class="wrap"><div class="foot-main"><p class="brand"><img src="${API}/common/icon.svg" alt="" width="28" height="28"><span>Stock Observation</span></p>
    <nav aria-label="頁尾">${LINKS.map(([, name, url]) => html`<a href="${API}${url}">${name}</a>`)}<a href="${API}/account/index.html">我的帳號</a></nav></div>
    <p>行情來源：臺灣證券交易所、證券櫃檯買賣中心（每日收盤後更新），美股為 Finnhub。</p><p>本站內容僅供學習，不構成投資建議；投資前請自行評估風險。</p></div>`);
me.then(user => {
    render('.member', user.username
        ? html`<a class="button button-small" href="${API}/account/index.html">${user.displayName}</a>`
        : here === 'account' ? '' : html`<a class="button button-small" href="${loginUrl()}">登入</a>`);
    if (!user.username) return;
    api('/me/alerts').then(alerts => {
        const unread = alerts.filter(a => a.triggeredAt && !a.isRead).length;
        if (unread) $('.member').insertAdjacentHTML('beforeend', html`<a class="badge num" href="${API}/account/index.html#alerts" title="到價通知" aria-label="${unread} 個到價通知">${unread}</a>`.text);
    }).catch(() => {});
});
