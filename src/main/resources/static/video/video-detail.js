import { API, api, failed, html, render } from '../common/site.js';

const file = new URLSearchParams(location.search).get('file') ?? '';
api(`/video/info/${encodeURIComponent(file)}`).then(v => {
    document.title = `${v.title}｜Stock Observation`;
    render('#page', html`<div class="watch"><video src="${v.videoUrl}" controls playsinline preload="metadata"></video><h1>${v.title}</h1><p class="soft">${v.category}${v.releaseDate && `，${v.releaseDate.replaceAll('-', '/')}`}</p>${v.description && html`<p>${v.description}</p>`}<div class="tags">${v.tags.map(t => html`<span class="tag">${t}</span>`)}</div><p><br><a class="more" href="${API}/video/video.html">所有影片</a></p></div>`);
}).catch(e => failed('#page', e.status === 404 ? new Error('找不到這部影片，或是需要購買課程才能觀看') : e));
