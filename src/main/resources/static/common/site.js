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
export const day = iso => iso ? iso.slice(0, 10).replaceAll('-', '/') : '';

// ── 自選股（存在這台裝置） ──
const KEY = 'stock.favorites';
export const favorites = () => { try { return JSON.parse(localStorage.getItem(KEY)) ?? []; } catch { return []; } };
export const toggleFavorite = symbol => {
    const list = favorites();
    const next = list.includes(symbol) ? list.filter(s => s !== symbol) : [...list, symbol];
    localStorage.setItem(KEY, JSON.stringify(next));
    return next.includes(symbol);
};
export const star = (symbol, name) => html`<button type="button" class="star" data-star="${symbol}" aria-pressed="${favorites().includes(symbol)}" aria-label="把 ${name} 加入自選"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="m12 3.6 2.6 5.3 5.8.8-4.2 4.1 1 5.8-5.2-2.7-5.2 2.7 1-5.8L3.6 9.7l5.8-.8z"/></svg></button>`;
document.addEventListener('click', event => {
    const button = event.target.closest('[data-star]');
    if (!button) return;
    button.setAttribute('aria-pressed', toggleFavorite(button.dataset.star));
    document.dispatchEvent(new Event('favorites'));
});

// ── 卡片 ──
export const mentorCard = m => html`<a class="mentor" href="${API}/mentor/detail.html?id=${m.id}">
    <div class="portrait"><b aria-hidden="true">${m.name.slice(0, 1)}</b>${m.introVideoUrl && html`<video src="${m.introVideoUrl}#t=0.5" muted playsinline preload="metadata" tabindex="-1" aria-hidden="true"></video>`}${m.liveRoomId && html`<span class="live">直播中</span>`}</div>
    <div class="body"><h3>${m.name}</h3><p class="soft">${m.headline}</p><p class="meta"><span>${m.years} 年資歷</span><span>${number(m.subscribers, 0)} 人訂閱</span>${m.courses > 0 && html`<span>${m.courses} 門課程</span>`}</p></div></a>`;
export const courseCard = c => html`<a class="course" href="${API}/course/detail.html?id=${c.id}">
    <p><span class="tag">${c.level}</span></p><h3>${c.title}</h3><p class="soft">${c.summary}</p>
    <p class="foot"><span>${c.mentorName}，${c.lessons} 個單元</span><span class="price">${price(c.price)}</span></p></a>`;
export const failed = (target, error) => render(target, html`<p class="empty">${error.message}</p>`);

// ── 頁首、頁尾 ──
const LINKS = [['stock', '看盤', '/stock/index.html'], ['mentor', '專家', '/mentor/index.html'], ['live', '直播', '/live/index.html'], ['course', '課程', '/course/index.html'], ['video', '影片', '/video/video.html']];
const here = location.pathname.replace(API, '').split('/')[1];
render('.site-head', html`<div class="wrap"><a class="brand" href="${API}/index.html"><img src="${API}/common/icon.svg" alt="" width="34" height="34"><span>Stock Observation</span></a>
    <nav id="site-nav" aria-label="主要功能">${LINKS.map(([key, name, url]) => html`<a href="${API}${url}" ${here === key ? html`aria-current="page"` : ''}>${name}</a>`)}</nav>
    <div class="member"></div><button type="button" class="button menu" aria-expanded="false" aria-controls="site-nav">選單</button></div>`);
$('.menu').addEventListener('click', event => event.currentTarget.setAttribute('aria-expanded', $('#site-nav').classList.toggle('is-open')));
render('.site-foot', html`<div class="wrap"><p>行情來源：臺灣證券交易所、證券櫃檯買賣中心（每日收盤後更新），美股為 Finnhub。</p><p>本站內容僅供學習，不構成投資建議；投資前請自行評估風險。</p></div>`);
me.then(user => {
    if (['MENTOR', 'ADMIN'].includes(user.role)) $('#site-nav').insertAdjacentHTML('beforeend', `<a href="${API}/live/broadcast.html">開直播</a>`);
    render('.member', user.username
        ? html`<a class="button button-small" href="${API}/account/index.html">${user.displayName}</a>`
        : here === 'account' ? '' : html`<a class="button button-small" href="${loginUrl()}">登入</a>`);
});
