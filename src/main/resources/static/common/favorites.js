// 自選股：登入後存在帳號，未登入時存在這台裝置。瀏覽器裡的清單只是快取，畫面可以立刻顯示
import { api, html, me } from './site.js';

const KEY = 'stock.favorites', OWNER = 'stock.favorites.owner';
export const favorites = () => { try { return JSON.parse(localStorage.getItem(KEY)) ?? []; } catch { return []; } };
export const star = (symbol, name) => html`<button type="button" class="star" data-star="${symbol}" aria-pressed="${favorites().includes(symbol)}" aria-label="把 ${name} 加入自選"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="m12 3.6 2.6 5.3 5.8.8-4.2 4.1 1 5.8-5.2-2.7-5.2 2.7 1-5.8L3.6 9.7l5.8-.8z"/></svg></button>`;

function save(list) {
    localStorage.setItem(KEY, JSON.stringify(list));
    for (const button of document.querySelectorAll('[data-star]')) button.setAttribute('aria-pressed', list.includes(button.dataset.star));
    document.dispatchEvent(new Event('favorites'));
}

/** 與帳號同步；清單有記錄屬於誰，換人登入時不會把前一位的自選股併進來 */
export const ready = me.then(async ({ username }) => {
    const owner = localStorage.getItem(OWNER);
    if (!username) {
        if (owner) { localStorage.removeItem(OWNER); save([]); }
        return;
    }
    const saved = await api('/me/watchlist');
    const extra = owner ? [] : favorites().filter(symbol => !saved.includes(symbol));
    await Promise.allSettled(extra.map(symbol => api(`/me/watchlist/${symbol}`, { method: 'PUT' })));
    localStorage.setItem(OWNER, username);
    save([...saved, ...extra]);
}).catch(() => {});

export async function toggleFavorite(symbol) {
    await ready;
    const before = favorites(), add = !before.includes(symbol);
    save(add ? [...before, symbol] : before.filter(s => s !== symbol));
    if (!(await me).username) return;
    try { await api(`/me/watchlist/${symbol}`, { method: add ? 'PUT' : 'DELETE' }); } catch { save(before); }
}
document.addEventListener('click', event => {
    const button = event.target.closest('[data-star]');
    if (button) toggleFavorite(button.dataset.star);
});
