import { $, api, courseCard, failed, html, render } from '../common/site.js';

api('/courses').then(list => {
    const levels = ['入門', '進階', '專業'].filter(l => list.some(c => c.level === l));
    let level = '';
    const show = () => {
        render('#levels', ['', ...levels].map(l => html`<button type="button" data-level="${l}" aria-pressed="${l === level}">${l || '全部'}</button>`));
        render('#list', list.length ? html`<div class="courses">${list.filter(c => !level || c.level === level).map(courseCard)}</div>` : html`<p class="empty">課程準備中</p>`);
    };
    $('#levels').hidden = levels.length < 2;
    $('#levels').addEventListener('click', event => { const button = event.target.closest('button'); if (button) { level = button.dataset.level; show(); } });
    show();
}).catch(e => failed('#list', e));
