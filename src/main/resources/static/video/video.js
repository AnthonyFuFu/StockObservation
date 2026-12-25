import { $, API, api, failed, html, render } from '../common/site.js';

api('/video/list').then(videos => {
    const show = () => {
        const text = $('#keyword').value.trim().toLowerCase();
        const groups = Object.entries(Object.groupBy(videos.filter(v => [v.title, v.description, v.category].join(' ').toLowerCase().includes(text)), v => v.category || '未分類'));
        render('#list', groups.length ? groups.map(([name, list]) => html`<section class="group"><h2>${name}</h2><div class="videos">${list.map(v => html`<a class="video" href="${API}/video/video-detail.html?file=${encodeURIComponent(v.filename)}"><video src="${v.videoUrl}#t=0.5" muted playsinline preload="metadata" tabindex="-1" aria-hidden="true"></video><b>${v.title}</b><span class="soft">${v.releaseDate?.replaceAll('-', '/')}</span></a>`)}</div></section>`) : html`<p class="empty">${videos.length ? '沒有符合的影片' : '還沒有公開影片'}</p>`);
    };
    $('#keyword').addEventListener('input', show);
    show();
}).catch(e => failed('#list', e));
