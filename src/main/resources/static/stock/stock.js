import { $, api, day, html, lots, number, render, signed, star, tone } from '../common/site.js';
import { draw } from '../common/chart.js';

const symbol = (new URLSearchParams(location.search).get('symbol') || 'TAIEX').toUpperCase();
const isIndex = symbol === 'TAIEX', isTaiwan = isIndex || /^\d/.test(symbol);
const state = { months: 3, type: 'candle' };
const title = (name, note) => { document.title = `${name}｜Stock Observation`; render('#name', html`${name}<small>${isIndex ? '' : symbol}</small>${isTaiwan && !isIndex && star(symbol, name)}`); $('#market').textContent = note; };
const quote = (last, change, percent) => { $('#last').textContent = number(last); $('#change').textContent = `${signed(change)}（${signed(percent, '%')}）`; $('#change').className = tone(change) || 'soft'; };
const facts = rows => render('#facts', rows.filter(r => r[1] != null).map(([k, v]) => html`<div><dt>${k}</dt><dd>${v}</dd></div>`));

async function detail() {
    if (isIndex) return title('加權指數', '臺灣證券交易所');
    if (!isTaiwan) {
        const [profile, q] = await Promise.all([api(`/finnhub/profile/${encodeURIComponent(symbol)}`).catch(() => null), api(`/finnhub/quote/${encodeURIComponent(symbol)}`).catch(() => null)]);
        title(profile?.name || symbol, [profile?.exchange, profile?.finnhubIndustry].filter(Boolean).join('，') || '美股');
        if (q?.c) { quote(q.c, q.d, q.dp); facts([['開盤', number(q.o)], ['最高', number(q.h)], ['最低', number(q.l)], ['前一日收盤', number(q.pc)]]); }
        return;
    }
    const [list, stock, concepts] = await Promise.all([api(`/market/stocks?symbols=${symbol}`), api(`/stocks/${symbol}`).catch(() => null), api(`/concept-relations/stocks/${symbol}/categories`).catch(() => [])]);
    const s = list[0];
    if (!s && !stock) return title('找不到這檔股票', '請回到看盤，用代號或名稱搜尋。');
    title(s?.name ?? stock.name, [s?.market === 'TPEx' || stock?.marketType === 'TPEx' ? '上櫃' : '上市', stock?.sector].filter(Boolean).join('，'));
    if (s) quote(s.close, s.change, s.changePercent);
    facts([['日期', s && day(s.date)], ['開盤', s && number(s.open)], ['最高', s && number(s.high)], ['最低', s && number(s.low)], ['前一日收盤', s && number(s.close - s.change)], ['成交張數', s && lots(s.volume)], ['掛牌日期', stock?.listedDate && day(stock.listedDate)]]);
    render('#concepts', (concepts ?? []).map(c => html`<span class="tag">${c.name}</span>`));
}

let remove = () => {}, turn = 0;
async function chart() {
    const current = ++turn;
    remove(); remove = () => {};
    render('#chart', html`<p class="chart-empty">載入圖表中</p>`);
    try {
        const points = await api(isTaiwan ? `/market/candles/${symbol}?months=${state.months}` : `/finnhub/candle/${encodeURIComponent(symbol)}?resolution=D&days=${state.months * 30}`);
        if (current !== turn) return;
        if (!points.length) return render('#chart', html`<p class="chart-empty">${isTaiwan ? '目前沒有這檔股票的 K 線資料' : '免費的美股資料不含歷史 K 線'}</p>`);
        if (isIndex) {
            const last = points.at(-1), before = points.at(-2);
            if (before) quote(last.close, last.close - before.close, (last.close - before.close) / before.close * 100);
            facts([['日期', new Date(last.timestamp * 1000).toLocaleDateString('zh-TW', { timeZone: 'Asia/Taipei' })], ['開盤', number(last.open)], ['最高', number(last.high)], ['最低', number(last.low)], ['前一日收盤', before && number(before.close)]]);
        }
        render('#chart', '');
        const cleanup = await draw($('#chart'), points, { type: state.type });
        if (current === turn) remove = cleanup; else cleanup();
    } catch (e) { if (current === turn) render('#chart', html`<p class="chart-empty">${e.message}</p>`); }
}
$('.chart-tools').addEventListener('click', event => {
    const button = event.target.closest('button');
    if (!button) return;
    if (button.dataset.months) state.months = +button.dataset.months; else state.type = button.dataset.type;
    for (const b of button.parentElement.children) b.setAttribute('aria-pressed', b === button);
    chart();
});
detail().catch(e => title(symbol, e.message));
chart();
