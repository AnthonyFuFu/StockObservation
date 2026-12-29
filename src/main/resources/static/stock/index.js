import { $, API, api, day, html, lots, me, number, render, signed, signedIn, tone } from '../common/site.js';
import { favorites, star } from '../common/favorites.js';
import { AVERAGES, draw } from '../common/chart.js';

const desk = $('.desk');
const wide = matchMedia('(min-width: 1001px)');
const US = [['SPY', '標普 500'], ['QQQ', '那斯達克 100'], ['DIA', '道瓊工業']];
const state = { tab: favorites().length ? 'favorites' : 'volume', keyword: '', filter: '', symbol: null, months: 3, type: 'candle' };
const params = () => new URLSearchParams(location.search);
const billions = value => `${number(value / 1e8, 0)} 億`;
const isTaiwan = symbol => symbol === 'TAIEX' || /^\d/.test(symbol);
const pct = value => html`<span class="pct ${tone(value)}">${signed(value, '%')}</span>`;
const taipei = point => new Date(point.timestamp * 1000).toLocaleDateString('zh-TW', { timeZone: 'Asia/Taipei', year: 'numeric', month: '2-digit', day: '2-digit' });

// ── 市場概況 ──
api('/market/candles/TAIEX?months=2').then(points => {
    const last = points.at(-1), before = points.at(-2);
    if (!before) return;
    const change = last.close - before.close;
    $('#taiex').textContent = number(last.close);
    $('#taiex-change').textContent = `${signed(change)}（${signed(change / before.close * 100, '%')}）`;
    $('#taiex-change').className = `num ${tone(change)}`;
}).catch(() => {});

let sectors = [];
api('/market/overview').then(o => {
    if (!o) throw new Error('目前無法取得行情，請稍後再試');
    render('#breadth', html`<p><span>上漲<b class="up num">${number(o.up, 0)}</b></span><span>平盤<b class="num">${number(o.flat, 0)}</b></span><span>下跌<b class="down num">${number(o.down, 0)}</b></span><span class="soft">成交值約<b class="num">${billions(o.value)}</b></span><span class="soft num">${day(o.date)} 收盤</span></p>
        <div class="bar" aria-hidden="true"><span class="u"></span><span class="f"></span><span class="d"></span></div>`);
    [o.up, o.flat, o.down].forEach((n, i) => { $('.bar').children[i].style.flexGrow = n; });
    sectors = o.sectors;
    $('#filter').insertAdjacentHTML('beforeend', html`<optgroup label="產業">${[...sectors].sort((a, b) => a.name.localeCompare(b.name, 'zh-TW')).map(s => html`<option value="sector:${s.name}">${s.name}</option>`)}</optgroup>`.text);
    paintMap();
}).catch(e => { render('#breadth', html`<p class="soft">${e.message}</p>`); $('.heat').hidden = true; });
api('/concept-categories').then(list => $('#filter').insertAdjacentHTML('beforeend', html`<optgroup label="概念股">${list.map(c => html`<option value="category:${c.code}">${c.name}</option>`)}</optgroup>`.text)).catch(() => {});

Promise.all(US.map(([symbol]) => api(`/finnhub/quote/${symbol}`).catch(() => null))).then(quotes => render('#us', US.map(([symbol, name], i) => quotes[i]?.c
    ? html`<button type="button" data-symbol="${symbol}"><span>${name}</span><b class="num">${number(quotes[i].c)}</b><i class="num ${tone(quotes[i].dp)}">${signed(quotes[i].dp, '%')}</i></button>` : '')));

// ── 產業熱力圖：面積為成交值，每次切出長寬比最接近正方形的一排 ──
function squarify(items, width, height) {
    const total = items.reduce((sum, i) => sum + i.value, 0), out = [];
    let rest = items.map(i => ({ ...i, area: i.value / total * width * height })), x = 0, y = 0, w = width, h = height;
    while (rest.length) {
        const side = Math.min(w, h);
        const worst = row => { const sum = row.reduce((s, i) => s + i.area, 0), depth = sum / side; return Math.max(...row.map(i => Math.max(depth / (i.area / depth), (i.area / depth) / depth))); };
        let n = 1;
        while (n < rest.length && worst(rest.slice(0, n + 1)) <= worst(rest.slice(0, n))) n++;
        const row = rest.slice(0, n), depth = row.reduce((s, i) => s + i.area, 0) / side;
        let offset = 0;
        for (const i of row) {
            const length = i.area / depth;
            out.push(w >= h ? { ...i, x, y: y + offset, w: depth, h: length } : { ...i, x: x + offset, y, w: length, h: depth });
            offset += length;
        }
        if (w >= h) { x += depth; w -= depth; } else { y += depth; h -= depth; }
        rest = rest.slice(n);
    }
    return out;
}
function heatColor(value) {
    const strength = Math.min(Math.abs(value) / 4, 1), to = value > 0 ? [178, 48, 40] : [24, 116, 80];
    return `rgb(${[58, 52, 42].map((c, i) => Math.round(c + (to[i] - c) * strength)).join(' ')})`;
}
function paintMap() {
    const map = $('#map'), width = map.clientWidth, height = map.clientHeight;
    if (!sectors.length || !width) return;
    render(map, squarify(sectors, width, height).map(s => html`<button type="button" class="cell" data-sector="${s.name}" title="${s.name} ${signed(s.changePercent, '%')}，成交值 ${billions(s.value)}，${s.count} 檔" aria-label="${s.name} ${signed(s.changePercent, '%')}" data-box="${[s.x, s.y, s.w, s.h, s.changePercent].join()}">${s.w > 62 && s.h > 34 && html`<b>${s.name}</b>`}${s.w > 62 && s.h > 56 && html`<span>${signed(s.changePercent, '%')}</span>`}</button>`));
    for (const cell of map.children) {
        const [x, y, w, h, change] = cell.dataset.box.split(',').map(Number);
        Object.assign(cell.style, { left: `${x}px`, top: `${y}px`, width: `${w}px`, height: `${h}px`, background: heatColor(change), fontSize: `${Math.max(13, Math.min(21, Math.sqrt(w * h) / 9))}px` });
    }
}
new ResizeObserver(paintMap).observe($('#map'));
$('#map').addEventListener('click', event => {
    const cell = event.target.closest('[data-sector]');
    if (!cell) return;
    $('#keyword').value = state.keyword = '';
    if (state.tab === 'favorites') state.tab = 'volume';
    setFilter(`sector:${cell.dataset.sector}`);
    $('.board').scrollIntoView({ behavior: 'smooth', block: 'center' });
});

// ── 選股清單 ──
const row = s => html`<div class="row ${s.symbol === state.symbol ? 'is-current' : ''}">${star(s.symbol, s.name)}<button type="button" class="pick num" data-symbol="${s.symbol}"><span><b>${s.name}</b><small>${s.symbol}</small></span><span>${number(s.close)}</span>${pct(s.changePercent)}</button></div>`;
let turn = 0;
async function list() {
    const current = ++turn, mine = state.tab === 'favorites' && !state.keyword, saved = favorites();
    for (const b of document.querySelectorAll('[data-tab]')) b.setAttribute('aria-pressed', b.dataset.tab === state.tab);
    if (mine && !saved.length) return render('#rows', html`<p class="empty">還沒有自選股。在其他清單點星號就能加入，${(await me).username ? '會存在你的帳號' : '登入後換裝置也看得到'}。</p>`);
    const [kind, value] = state.filter.split(':');
    const query = new URLSearchParams({ sort: mine ? 'volume' : state.tab === 'favorites' ? 'volume' : state.tab, keyword: state.keyword, limit: 100 });
    if (value) query.set(kind, value);
    if (mine) query.set('symbols', saved.join());
    try {
        const stocks = await api(`/market/stocks?${query}`);
        if (current !== turn) return;
        const us = /^[A-Za-z.]{1,6}$/.test(state.keyword) && state.keyword.toUpperCase();
        render('#rows', html`${stocks.map(row)}${us && html`<div class="row"><span></span><button type="button" class="pick" data-symbol="${us}"><span><b>查看美股 ${us}</b></span></button></div>`}${!stocks.length && !us && html`<p class="empty">沒有符合條件的股票</p>`}`);
        $('#rows').scrollTop = 0;
    } catch (e) { if (current === turn) render('#rows', html`<p class="empty">${e.message}</p>`); }
}
function setFilter(value) { state.filter = value; $('#filter').value = value; list(); }
let timer;
$('#keyword').addEventListener('input', event => { clearTimeout(timer); timer = setTimeout(() => { state.keyword = event.target.value.trim(); list(); }, 250); });
$('#search').addEventListener('submit', event => { event.preventDefault(); $('#rows [data-symbol]')?.click(); });
$('#filter').addEventListener('change', event => setFilter(event.target.value));
$('.tabs').addEventListener('click', event => { const b = event.target.closest('[data-tab]'); if (b) { state.tab = b.dataset.tab; list(); } });
$('#rows').addEventListener('keydown', event => { // 上下鍵快速換股
    const step = { ArrowDown: 1, ArrowUp: -1 }[event.key], picks = [...document.querySelectorAll('#rows .pick')], next = picks[picks.indexOf(document.activeElement) + step];
    if (step && next) { event.preventDefault(); next.focus(); if (wide.matches) select(next.dataset.symbol, true); }
});
document.addEventListener('favorites', () => { if (state.tab === 'favorites') list(); });

// ── 個股 ──
const facts = (target, rows) => render(target, rows.filter(r => r[1] != null).map(([name, value, css]) => html`<div><dt>${name}</dt><dd class="${css}">${value}</dd></div>`));
function show({ name, note, last, change, percent, open, high, low, volume, extra = [] }) {
    document.title = `${name}｜看盤`;
    render('#name', html`${name}${state.symbol !== 'TAIEX' && html`<small>${state.symbol}</small>`}${/^\d/.test(state.symbol) && star(state.symbol, name)}`);
    $('#note').textContent = note;
    $('#last').textContent = number(last);
    $('#change').textContent = last == null ? '' : `${signed(change)}（${signed(percent, '%')}）`;
    $('#change').className = tone(change) || 'soft';
    render('#range', high > low ? html`<div class="track"><i></i></div><p class="num"><span>低 ${number(low)}</span><span>高 ${number(high)}</span></p>` : '');
    if (high > low) $('.track i').style.left = `${(last - low) / (high - low) * 100}%`;
    facts('#facts', [['開盤', open == null ? null : number(open)], ['昨收', last == null ? null : number(last - change)], ['成交張數', volume == null ? null : lots(volume)], ['成交值', volume == null ? null : `約 ${number(last * volume / 1e8, 1)} 億`], ...extra]);
}

async function detail(symbol) {
    render('#concepts', ''); render('#peers', '');
    analysis(symbol);
    if (symbol === 'TAIEX') return; // 由 K 線資料填入
    if (!isTaiwan(symbol)) {
        const [profile, q] = await Promise.all([`profile`, `quote`].map(kind => api(`/finnhub/${kind}/${encodeURIComponent(symbol)}`).catch(() => null)));
        if (symbol !== state.symbol) return;
        const known = US.find(([s]) => s === symbol);
        return show(q?.c ? { name: profile?.name || known?.[1] || symbol, note: [profile?.exchange, profile?.finnhubIndustry].filter(Boolean).join('，') || '美股', last: q.c, change: q.d, percent: q.dp, open: q.o, high: q.h, low: q.l } : { name: symbol, note: '找不到這檔美股' });
    }
    const [[s], stock, concepts] = await Promise.all([api(`/market/stocks?symbols=${symbol}`), api(`/stocks/${symbol}`).catch(() => null), api(`/concept-relations/stocks/${symbol}/categories`).catch(() => null)]);
    if (symbol !== state.symbol) return;
    if (!s && !stock) return show({ name: '找不到這檔股票', note: '請用代號或名稱搜尋。' });
    const market = (s?.market ?? stock?.marketType) === 'TPEx' ? '上櫃' : '上市';
    show({ name: s?.name ?? stock.name, note: [market, s?.sector ?? stock?.sector, s ? `${day(s.date)} 收盤` : '今天沒有成交'].filter(Boolean).join('，'),
        last: s?.close, change: s?.change, percent: s?.changePercent, open: s?.open, high: s?.high, low: s?.low, volume: s?.volume });
    render('#concepts', (concepts ?? []).map(c => html`<button type="button" class="tag" data-filter="category:${c.code}">${c.name}</button>`));
    if (!s?.sector) return;
    const peers = (await api(`/market/stocks?${new URLSearchParams({ sector: s.sector, limit: 7 })}`)).filter(p => p.symbol !== symbol).slice(0, 6);
    if (symbol === state.symbol && peers.length) render('#peers', html`<h3>同產業熱門</h3>${peers.map(p => html`<button type="button" class="peer num" data-symbol="${p.symbol}"><span>${p.name}</span><span>${number(p.close)}</span><span class="${tone(p.changePercent)}">${signed(p.changePercent, '%')}</span></button>`)}`);
}

// ── 技術指標、基本面與到價提醒 ──
const level = (value, high, low) => value >= high ? '（偏高）' : value <= low ? '（偏低）' : '';
const pair = (a, b, digits = 1) => a == null ? null : `${number(a, digits)}／${number(b, digits)}`;
const optional = (value, format = number) => value == null ? null : format(value);
async function analysis(symbol) {
    const stock = /^\d/.test(symbol);
    $('#analysis').hidden = !isTaiwan(symbol);
    $('#basics').hidden = $('#alert').hidden = !stock;
    if (!isTaiwan(symbol)) return;
    for (const id of ['#indicators', '#valuation', '#dividends', '#alert-note']) render(id, '');
    $('#alert').reset();
    const [t, f] = await Promise.all([api(`/market/indicators/${symbol}`).catch(() => null), stock ? api(`/market/fundamentals/${symbol}`).catch(() => null) : null]);
    if (symbol !== state.symbol) return;
    if (t?.ma5 == null) render('#indicators', html`<p class="soft">目前沒有足夠的資料</p>`);
    else facts('#indicators', [['5 日均線', number(t.ma5)], ['20 日均線', optional(t.ma20)], ['60 日均線', optional(t.ma60)],
        ['RSI（14 日）', optional(t.rsi, v => number(v, 1) + level(v, 70, 30))], ['K／D（9 日）', pair(t.k, t.d)], ['MACD／訊號線', pair(t.macd, t.macdSignal, 2)],
        ['布林通道', t.bollingerLower == null ? null : `${number(t.bollingerLower)} – ${number(t.bollingerUpper)}`], ['20 日乖離率', optional(t.bias20, v => signed(v, '%'))]]);
    if (!stock) return;
    const { valuation: v, earnings: e, revenue: r, dividends = [] } = f ?? {};
    if (!v && !e && !r) render('#valuation', html`<p class="soft">這檔股票沒有公開的基本面資料</p>`);
    else facts('#valuation', [['本益比', v && (optional(v.peRatio) ?? '–')], ['股價淨值比', optional(v?.pbRatio)], ['殖利率', optional(v?.dividendYield, y => `${number(y)}%`)],
        [`每股盈餘（${e?.year} 年累計至第 ${e?.quarter} 季）`, optional(e?.eps, x => `${number(x)} 元`)],
        [`${r?.year} 年 ${r?.month} 月營收`, optional(r?.amount, x => `${number(x / 1e5, 1)} 億`)], ['營收年增率', optional(r?.yearOverYear, x => signed(x, '%')), tone(r?.yearOverYear)]]);
    if (dividends.length) render('#dividends', html`<h4>股利分派</h4><dl class="facts num">${dividends.slice(0, 4).map(d => html`<div><dt>${d.period}</dt><dd>現金 ${number(d.cash)} 元${d.stock > 0 && `、股票 ${number(d.stock)} 元`}</dd></div>`)}</dl>`);
}
$('#alert').addEventListener('submit', async event => {
    event.preventDefault();
    const form = event.target, { symbol } = state, button = $('button', form);
    button.disabled = true;
    try {
        const done = await signedIn(async () => { await api('/me/alerts', { method: 'POST', body: { symbol, direction: form.direction.value, price: +form.price.value } }); return true; });
        if (done) { form.reset(); render('#alert-note', html`<span class="soft">已設定。達到價格時會通知你，可以到<a href="${API}/account/index.html#alerts">我的帳號</a>查看或刪除。</span>`); }
    } catch (e) { render('#alert-note', html`<span class="up">${e.message}</span>`); }
    button.disabled = false;
});

function legend(p) {
    render('#legend', p ? html`<span>${taipei(p)}</span>${p.open != null && html`<span>開<b>${number(p.open)}</b></span><span>高<b>${number(p.high)}</b></span><span>低<b>${number(p.low)}</b></span>`}<span>收<b class="${tone(p.close - (p.open ?? p.close))}">${number(p.close)}</b></span>${p.volume && html`<span>量<b>${lots(p.volume)} 張</b></span>`}${state.type === 'candle' && AVERAGES.map(([days]) => html`<span class="key" data-days="${days}">${days} 日均線</span>`)}` : '');
    for (const key of document.querySelectorAll('.key')) key.style.setProperty('--key', AVERAGES.find(([days]) => days === +key.dataset.days)[1]);
}
let remove = () => {}, drawing = 0;
async function chart() {
    const current = ++drawing, { symbol } = state;
    remove(); remove = () => {};
    legend(null); facts('#period', []);
    render('#chart', html`<p class="chart-empty">載入圖表中</p>`);
    try {
        const points = await api(isTaiwan(symbol) ? `/market/candles/${symbol}?months=${state.months}` : `/finnhub/candle/${encodeURIComponent(symbol)}?resolution=D&days=${state.months * 30}`);
        if (current !== drawing) return;
        if (!points.length) return render('#chart', html`<p class="chart-empty">${isTaiwan(symbol) ? '目前沒有這檔股票的 K 線資料' : '目前的美股資料來源沒有提供 K 線'}</p>`);
        const last = points.at(-1), first = points[0], before = points.at(-2) ?? last;
        if (symbol === 'TAIEX') show({ name: '加權指數', note: `臺灣證券交易所，${taipei(last)} 收盤`, last: last.close, change: last.close - before.close, percent: (last.close - before.close) / before.close * 100, open: last.open, high: last.high, low: last.low });
        const change = (last.close - first.close) / first.close * 100;
        const highs = points.map(p => p.high ?? p.close), lows = points.map(p => p.low ?? p.close), volumes = points.map(p => p.volume).filter(Boolean);
        facts('#period', [['漲跌幅', signed(change, '%'), tone(change)], ['最高', number(Math.max(...highs))], ['最低', number(Math.min(...lows))], ['平均每日張數', volumes.length ? lots(volumes.reduce((a, b) => a + b, 0) / volumes.length) : null], ['交易日', `${points.length} 天`]]);
        render('#chart', '');
        legend(last);
        const cleanup = await draw($('#chart'), points, { type: state.type, averages: state.type === 'candle', onHover: p => legend(p ?? last) });
        if (current === drawing) remove = cleanup; else cleanup();
    } catch (e) { if (current === drawing) render('#chart', html`<p class="chart-empty">${e.message}</p>`); }
}
$('.chart-tools').addEventListener('click', event => {
    const button = event.target.closest('button');
    if (!button) return;
    if (button.dataset.months) state.months = +button.dataset.months; else state.type = button.dataset.type;
    for (const b of button.parentElement.children) b.setAttribute('aria-pressed', b === button);
    chart();
});

// ── 換股：網址跟著更新，可以分享或用上一頁返回 ──
function select(symbol, replace = false) {
    if (params().get('symbol') !== symbol) history[replace ? 'replaceState' : 'pushState'](null, '', `?symbol=${encodeURIComponent(symbol)}`);
    open(symbol);
}
function open(symbol) {
    const detailed = Boolean(params().get('symbol'));
    if (desk.classList.toggle('is-detail', detailed) && !wide.matches) scrollTo(0, 0);
    if (!symbol || symbol === state.symbol) return;
    state.symbol = symbol;
    for (const pick of document.querySelectorAll('#rows .pick')) pick.parentElement.classList.toggle('is-current', pick.dataset.symbol === symbol);
    detail(symbol).catch(e => { if (symbol === state.symbol) show({ name: symbol, note: e.message }); });
    chart();
}
const fromUrl = () => { const symbol = params().get('symbol')?.toUpperCase(); open(symbol || (wide.matches ? favorites()[0] ?? 'TAIEX' : null)); };
desk.addEventListener('click', event => {
    const target = event.target.closest('[data-symbol], [data-filter], .back');
    if (!target) return;
    if (target.dataset.symbol) return select(target.dataset.symbol);
    if (target.dataset.filter && state.tab === 'favorites') state.tab = 'volume';
    if (target.dataset.filter) setFilter(target.dataset.filter);
    if (!wide.matches) { history.pushState(null, '', location.pathname); fromUrl(); }
});
addEventListener('popstate', fromUrl);
wide.addEventListener('change', fromUrl);
list();
fromUrl();
