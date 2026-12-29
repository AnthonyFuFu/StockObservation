import { $, API, api, day, failed, html, loginUrl, me, mentorCard, number, price, render, signed, tone } from '../common/site.js';
import { favorites, ready, star } from '../common/favorites.js';

const STATUS = { PAID: '已開通', PENDING: '等待確認付款', CANCELLED: '已取消' };
const DIRECTION = { ABOVE: '漲到', BELOW: '跌到' };
const stockUrl = symbol => `${API}/stock/index.html?symbol=${symbol}`;

/** 進頁面時載入一次；取消星號後保留在畫面上，按錯可以再加回來 */
async function watchlist() {
    await ready;
    const symbols = favorites();
    if (!symbols.length) return render('#watchlist', html`<div class="empty"><p>還沒有自選股，在看盤頁點星號就能加入</p><a class="button" href="${API}/stock/index.html">前往看盤</a></div>`);
    const quotes = new Map((await api(`/market/stocks?${new URLSearchParams({ symbols: symbols.join(), limit: 200 })}`)).map(s => [s.symbol, s]));
    render('#watchlist', html`<ul class="watchlist">${symbols.map(symbol => { const s = quotes.get(symbol); return html`<li>${star(symbol, s?.name ?? symbol)}<a class="num" href="${stockUrl(symbol)}"><span><b>${s?.name ?? symbol}</b><small>${s ? symbol : '今天沒有成交'}</small></span><span>${number(s?.close)}</span><span class="${tone(s?.changePercent)}">${signed(s?.changePercent, '%')}</span></a></li>`; })}</ul>`);
}

async function alerts() {
    const list = await api('/me/alerts');
    render('#alert-list', list.length ? html`<ul class="orders">${list.map(a => html`<li><div><a href="${stockUrl(a.symbol)}">${a.name}</a><small>${a.symbol}，${DIRECTION[a.direction]} ${number(a.price)} 元</small></div>
        <span class="tag ${a.triggeredAt ? 'is-reached' : ''}">${a.triggeredAt ? `${day(a.triggeredAt)} 收盤 ${number(a.triggeredPrice)}` : '等待中'}</span><button type="button" class="button button-small" data-alert="${a.id}" aria-label="刪除${a.name}的提醒">刪除</button></li>`)}</ul>`
        : html`<p class="empty">還沒有提醒。在看盤頁打開一檔股票，就能設定到價提醒。</p>`);
    if (list.some(a => a.triggeredAt && !a.isRead)) await api('/me/alerts/read', { method: 'POST' });
}
$('#alert-list').addEventListener('click', async event => {
    const button = event.target.closest('[data-alert]');
    if (!button) return;
    button.disabled = true;
    try { await api(`/me/alerts/${button.dataset.alert}`, { method: 'DELETE' }); await alerts(); } catch { button.disabled = false; }
});

const user = await me;
if (!user.username) location.replace(loginUrl());
else {
    $('#name').textContent = user.displayName;
    $('#logout').addEventListener('click', async () => { await api('/auth/logout', { method: 'POST' }); location.href = `${API}/index.html`; });
    watchlist().catch(e => failed('#watchlist', e));
    alerts().catch(e => failed('#alert-list', e));
    api('/me').then(({ mentors, orders, progress }) => {
        const done = new Map(progress.map(p => [p.courseId, p]));
        const learned = p => p?.lessons > 0 && html`<small class="num">已完成 ${p.completed}／${p.lessons} 個單元</small><span class="progress" aria-hidden="true"><i data-ratio="${p.completed / p.lessons}"></i></span>`;
        render('#mentors', mentors.length ? html`<div class="mentors">${mentors.map(mentorCard)}</div>` : html`<div class="empty"><p>還沒有訂閱任何專家</p><a class="button" href="${API}/mentor/index.html">認識專家</a></div>`);
        render('#orders', orders.length ? html`<ul class="orders">${orders.map(o => html`<li><div><a href="${API}/course/detail.html?id=${o.courseId}">${o.courseTitle}</a><small>${o.mentorName}，${day(o.createdAt)} 下單</small>${learned(done.get(o.courseId))}</div><span class="num">${price(o.price)}</span><span class="tag">${STATUS[o.status]}</span></li>`)}</ul>` : html`<div class="empty"><p>還沒有購買課程</p><a class="button" href="${API}/course/index.html">瀏覽課程</a></div>`);
        for (const bar of document.querySelectorAll('[data-ratio]')) bar.style.width = `${bar.dataset.ratio * 100}%`;
    }).catch(e => { failed('#mentors', e); render('#orders', ''); });
}
