import { $, API, api, courseCard, failed, html, render } from '../common/site.js';

const videoCard = v => html`<a class="video" href="${API}/course/video.html?file=${encodeURIComponent(v.filename)}"><video src="${v.videoUrl}#t=0.5" muted playsinline preload="metadata" tabindex="-1" aria-hidden="true"></video><b>${v.title}</b><span class="soft">${v.releaseDate?.replaceAll('-', '/')}</span></a>`;
const load = { courses: () => api('/courses'), videos: () => api('/video/list') }, loaded = {};
const kind = () => location.hash === '#videos' ? 'videos' : 'courses';

async function show() {
    const current = kind(), text = $('#keyword').value.trim().toLowerCase(), level = $('#level').value;
    for (const b of document.querySelectorAll('[data-kind]')) b.setAttribute('aria-pressed', b.dataset.kind === current);
    $('#level').hidden = current === 'videos';
    try {
        const items = await (loaded[current] ??= load[current]());
        if (current !== kind()) return;
        const found = items.filter(i => [i.title, i.summary, i.description, i.category, i.mentorName].join(' ').toLowerCase().includes(text) && (current === 'videos' || !level || i.level === level));
        if (!found.length) return render('#list', html`<p class="empty">${items.length ? '沒有符合的內容' : current === 'videos' ? '還沒有免費影片' : '課程準備中'}</p>`);
        render('#list', current === 'courses' ? html`<div class="courses">${found.map(courseCard)}</div>`
            : Object.entries(Object.groupBy(found, v => v.category || '未分類')).map(([name, list]) => html`<section class="group"><h2>${name}</h2><div class="videos">${list.map(videoCard)}</div></section>`));
    } catch (e) { delete loaded[current]; failed('#list', e); }
}
$('.segments').addEventListener('click', event => { const b = event.target.closest('[data-kind]'); if (b) { history.replaceState(null, '', b.dataset.kind === 'videos' ? '#videos' : location.pathname); show(); } });
$('#keyword').addEventListener('input', show);
$('#level').addEventListener('change', show);
addEventListener('hashchange', show);
show();
