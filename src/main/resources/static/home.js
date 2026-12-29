import { $, API, api, courseCard, failed, html, mentorCard, number, render, roomCard, scheduleCard, signed, tone } from './common/site.js';
import { draw } from './common/chart.js';

api('/market/candles/TAIEX?months=2').then(async points => {
    if (points.length < 2) return render('#index-chart', html`<span class="chart-empty">目前無法取得大盤資料</span>`);
    const last = points.at(-1), change = last.close - points.at(-2).close;
    $('#index-date').textContent = new Date(last.timestamp * 1000).toLocaleDateString('zh-TW', { timeZone: 'Asia/Taipei' });
    $('#index-value').textContent = number(last.close);
    $('#index-change').textContent = `${signed(change)}（${signed(change / points.at(-2).close * 100, '%')}）`;
    $('#index-change').classList.add(tone(change) || 'soft');
    await draw($('#index-chart'), points, { type: 'area', axes: false });
}).catch(() => render('#index-chart', html`<span class="chart-empty">目前無法取得大盤資料</span>`));

// 有人開播才出現
api('/rooms').then(rooms => { render('#rooms', rooms.map(roomCard)); $('#live').hidden = !rooms.length; }).catch(() => {});

api('/schedules').then(list => { render('#schedules', list.slice(0, 3).map(scheduleCard)); $('#upcoming').hidden = !list.length; }).catch(() => {});

const LISTS = [['volume', '成交量最大'], ['up', '漲幅最大'], ['down', '跌幅最大']];
Promise.all(LISTS.map(([sort]) => api(`/market/stocks?sort=${sort}&limit=5`))).then(lists => render('#movers', lists.map((list, i) => html`
    <div><h3>${LISTS[i][1]}</h3><ul>${list.map(s => html`<li><a class="num" href="${API}/stock/index.html?symbol=${s.symbol}"><span class="name">${s.name}</span><span>${number(s.close)}</span><span class="${tone(s.changePercent)}">${signed(s.changePercent, '%')}</span></a></li>`)}</ul></div>`)))
    .catch(e => failed('#movers', e));

api('/mentors').then(list => render('#mentors', list.length ? html`<div class="mentors">${list.slice(0, 3).map(mentorCard)}</div>` : html`<p class="empty">專家資料準備中</p>`)).catch(e => failed('#mentors', e));
api('/courses').then(list => render('#courses', list.length ? html`<div class="courses">${list.slice(0, 3).map(courseCard)}</div>` : html`<p class="empty">課程準備中</p>`)).catch(e => failed('#courses', e));
