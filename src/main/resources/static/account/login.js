import { $, API, api } from '../common/site.js';

// 只允許回到本站的頁面
const next = new URLSearchParams(location.search).get('next') ?? '';
const target = /^\/api\/[\w./?=&%-]*$/.test(next) && !next.includes('//') ? next : `${API}/index.html`;
$('#other').href += location.search;

$('#form').addEventListener('submit', async event => {
    event.preventDefault();
    const form = event.target, error = $('#error'), button = $('button', form);
    button.disabled = true; error.hidden = true;
    try {
        await api('register' in form.dataset ? '/auth/register' : '/auth/login', { method: 'POST', body: Object.fromEntries(new FormData(form)) });
        location.replace(target);
    } catch (e) { error.textContent = e.message; error.hidden = false; button.disabled = false; }
});
