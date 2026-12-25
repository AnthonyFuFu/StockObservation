import { $, API, api, failed, html, number, price, render, signedIn } from '../common/site.js';

const id = encodeURIComponent(new URLSearchParams(location.search).get('id') ?? '');
const lesson = (l, i) => html`<li>${l.videoUrl
    ? html`<button type="button" data-video="${l.videoUrl}"><span class="index">${i + 1}</span><span>${l.title}</span><small>${l.preview ? '試看' : '播放'}</small></button>`
    : html`<div class="locked"><span class="index">${i + 1}</span><span>${l.title}</span><small>${l.preview ? '準備中' : '購買後觀看'}</small></div>`}</li>`;

async function load() {
    const { course: c, lessons, status } = await api(`/courses/${id}`);
    const playable = lessons.filter(l => l.videoUrl), owned = status === 'PAID' || (playable.length > 0 && playable.some(l => !l.preview));
    document.title = `${c.title}｜Stock Observation`;
    render('#page', html`<div class="wrap course-grid"><div>
            <span class="tag">${c.level}</span><h1>${c.title}</h1><p class="soft">${c.summary}</p><p class="by">授課：<a href="${API}/mentor/detail.html?id=${c.mentorId}">${c.mentorName}</a></p>
            ${playable.length > 0 && html`<video class="player" id="player" controls playsinline preload="metadata" src="${playable[0].videoUrl}#t=0.5"></video><p class="soft" id="playing">${playable[0].preview && !owned ? '試看：' : ''}${playable[0].title}</p>`}
            <h2>課程單元</h2>${lessons.length ? html`<ol class="lessons">${lessons.map(lesson)}</ol>` : html`<p class="empty">單元準備中</p>`}
            ${c.description && html`<h2>課程介紹</h2><p class="description">${c.description}</p>`}</div>
        <aside class="buy"><p class="price">${price(c.price)}</p><p class="soft">${c.lessons} 個單元，${number(c.students, 0)} 位學員</p>
            ${owned ? html`<p class="message is-ok">課程已開通，選擇左側單元開始觀看。</p>`
            : status === 'PENDING' ? html`<p class="message is-ok">訂單已建立，確認付款後就會開通。</p><p><a class="more" href="${API}/account/index.html">查看我的訂單</a></p>`
            : html`<button type="button" class="button button-gold" id="buy">${c.price === 0 ? '免費加入' : '購買課程'}</button><p class="soft">${c.price > 0 && '目前由客服確認付款後開通，還沒有線上刷卡。'}</p>`}
            <p id="error" role="alert"></p></aside></div>`);
    $('#buy')?.addEventListener('click', async event => {
        event.target.disabled = true;
        try { if (await signedIn(() => api(`/courses/${id}/order`, { method: 'POST' }))) await load(); }
        catch (e) { $('#error').textContent = e.message; event.target.disabled = false; }
    });
    $('.lessons')?.addEventListener('click', event => {
        const button = event.target.closest('[data-video]');
        if (!button) return;
        for (const b of document.querySelectorAll('[data-video]')) b.toggleAttribute('aria-current', b === button);
        const player = $('#player');
        player.src = button.dataset.video;
        $('#playing').textContent = button.children[1].textContent;
        player.scrollIntoView({ block: 'center', behavior: 'smooth' });
        player.play().catch(() => {});
    });
}
load().catch(e => { render('#page', html`<div class="wrap page-head" id="error"></div>`); failed('#error', e); });
