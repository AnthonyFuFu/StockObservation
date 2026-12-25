import { $, API, api, day, failed, favorites, html, lots, number, render, signed, star, tone } from '../common/site.js';

const state = { sort: 'volume', keyword: '', category: '' };
const row = s => html`<tr data-symbol="${s.symbol}"><td class="left">${star(s.symbol, s.name)}</td>
    <td class="left stock-name"><a href="${API}/stock/stock.html?symbol=${s.symbol}">${s.name}</a><small>${s.symbol}</small></td>
    <td>${number(s.close)}</td><td class="${tone(s.change)} optional">${signed(s.change)}</td><td class="${tone(s.change)}">${signed(s.changePercent, '%')}</td>
    <td>${lots(s.volume)}</td><td class="optional">${number(s.high)}</td><td class="optional">${number(s.low)}</td><td class="left optional soft">${s.sector}</td></tr>`;

let latest = 0;
async function load() {
    const turn = ++latest, mine = state.sort === 'favorites', symbols = favorites();
    if (mine && !symbols.length) return render('#list', html`<p class="empty">還沒有自選股。點股票左邊的星號就能加入，會記在這台裝置。</p>`);
    const query = new URLSearchParams({ sort: mine ? 'volume' : state.sort, keyword: state.keyword, category: state.category, limit: 100 });
    if (mine) query.set('symbols', symbols.join());
    try {
        const list = await api(`/market/stocks?${query}`);
        if (turn !== latest) return;
        if (list.length) $('#updated').textContent = `${day(list[0].date)} 收盤行情。點選股票可以查看 K 線與詳情。`;
        render('#list', list.length ? html`<div class="scroll"><table class="quotes"><thead><tr><th class="left"><span class="sr">自選</span></th><th class="left">股票</th><th>收盤</th><th class="optional">漲跌</th><th>漲跌幅</th><th>張數</th><th class="optional">最高</th><th class="optional">最低</th><th class="left optional">產業</th></tr></thead><tbody>${list.map(row)}</tbody></table></div>` : html`<p class="empty">沒有符合條件的股票</p>`);
    } catch (e) { if (turn === latest) failed('#list', e); }
}

let timer;
$('#keyword').addEventListener('input', event => { clearTimeout(timer); timer = setTimeout(() => { state.keyword = event.target.value.trim(); load(); }, 250); });
$('#search').addEventListener('submit', event => event.preventDefault());
$('#category').addEventListener('change', event => { state.category = event.target.value; load(); });
$('.segments').addEventListener('click', event => {
    const button = event.target.closest('[data-sort]');
    if (!button) return;
    state.sort = button.dataset.sort;
    for (const b of document.querySelectorAll('[data-sort]')) b.setAttribute('aria-pressed', b === button);
    load();
});
$('#list').addEventListener('click', event => {
    const line = event.target.closest('tr[data-symbol]');
    if (line && !event.target.closest('button, a')) location.href = `${API}/stock/stock.html?symbol=${line.dataset.symbol}`;
});
document.addEventListener('favorites', () => { if (state.sort === 'favorites') load(); });
api('/concept-categories').then(list => $('#category').insertAdjacentHTML('beforeend', html`${list.map(c => html`<option value="${c.code}">${c.name}</option>`)}`.text)).catch(() => {});
load();
