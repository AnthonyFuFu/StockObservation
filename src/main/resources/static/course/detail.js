import { $, API, api, day, failed, html, number, price, render, signedIn } from '../common/site.js';

const id = encodeURIComponent(new URLSearchParams(location.search).get('id') ?? '');
const RATINGS = [[5, '非常滿意'], [4, '滿意'], [3, '普通'], [2, '不滿意'], [1, '很不滿意']];
let lessons, owned, current;

// ── 單元與進度 ──
const lesson = (l, i) => html`<li>${l.videoUrl
    ? html`<button type="button" data-lesson="${l.id}" ${l.id === current?.id ? html`aria-current="true"` : ''}><span class="index">${i + 1}</span><span>${l.title}</span><small>${l.preview && !owned ? '試看' : '播放'}</small></button>${owned && html`<button type="button" class="done" data-done="${l.id}" aria-pressed="${l.completed}" aria-label="${l.title}，${l.completed ? '已完成，取消標記' : '標記為完成'}">${l.completed ? '已完成' : '標記完成'}</button>`}`
    : html`<div class="locked"><span class="index">${i + 1}</span><span>${l.title}</span><small>${l.preview || owned ? '準備中' : '購買後觀看'}</small></div>`}</li>`;
function paintLessons() {
    render('#lessons', lessons.map(lesson));
    if (!owned) return;
    const done = lessons.filter(l => l.completed).length;
    render('#progress', html`<p class="num">已完成 ${done}／${lessons.length} 個單元</p><span class="progress" aria-hidden="true"><i></i></span>`);
    $('#progress i').style.width = `${done / lessons.length * 100}%`;
}
async function mark(l, completed) {
    await api(`/courses/${id}/lessons/${l.id}/completion`, { method: completed ? 'PUT' : 'DELETE' });
    l.completed = completed;
    paintLessons();
}
function play(l) {
    current = l;
    const player = $('#player');
    player.src = l.videoUrl;
    $('#playing').textContent = l.title;
    paintLessons();
    player.scrollIntoView({ block: 'center', behavior: 'smooth' });
    player.play().catch(() => {});
}

// ── 評價 ──
async function reviews(canReview) {
    const list = await api(`/courses/${id}/reviews`), mine = list.find(r => r.mine);
    render('#reviews', html`<h2>學員評價</h2>
        ${canReview && html`<form id="review" class="review-form"><label for="rating">${mine ? '修改我的評價' : '你覺得這門課如何？'}</label><select id="rating" name="rating">${RATINGS.map(([value, name]) => html`<option value="${value}" ${mine?.rating === value ? 'selected' : ''}>${value} 分，${name}</option>`)}</select>
            <label class="sr" for="comment">心得</label><textarea id="comment" name="comment" rows="3" maxlength="500" placeholder="分享你的心得（可以不填）">${mine?.comment}</textarea>
            <div><button type="submit" class="button button-small">${mine ? '更新評價' : '送出評價'}</button>${mine && html`<button type="button" class="button button-small" id="remove-review">刪除</button>`}</div><p id="review-error" class="up" role="alert"></p></form>`}
        ${list.length ? html`<ul class="reviews">${list.map(r => html`<li><p><b>${r.author}</b><span class="rating num">${r.rating} 分</span><small class="soft num">${day(r.updatedAt)}</small></p>${r.comment && html`<p>${r.comment}</p>`}</li>`)}</ul>` : html`<p class="empty">還沒有評價</p>`}`);
    const send = async options => { try { await api(`/courses/${id}/review`, options); await reviews(canReview); } catch (e) { $('#review-error').textContent = e.message; } };
    $('#review')?.addEventListener('submit', event => { event.preventDefault(); send({ method: 'PUT', body: { rating: +event.target.rating.value, comment: event.target.comment.value } }); });
    $('#remove-review')?.addEventListener('click', () => send({ method: 'DELETE' }));
}

async function load() {
    const detail = await api(`/courses/${id}`), { course: c, status } = detail;
    lessons = detail.lessons;
    const playable = lessons.filter(l => l.videoUrl);
    owned = status === 'PAID' || playable.some(l => !l.preview);
    current = (owned && playable.find(l => !l.completed)) || playable[0]; // 接著上次的進度
    document.title = `${c.title}｜Stock Observation`;
    render('#page', html`<div class="wrap course-grid"><div>
            <span class="tag">${c.level}</span><h1>${c.title}</h1><p class="soft">${c.summary}</p><p class="by">授課：<a href="${API}/mentor/detail.html?id=${c.mentorId}">${c.mentorName}</a></p>
            ${current && html`<video class="player" id="player" controls playsinline preload="metadata" src="${current.videoUrl}#t=0.5"></video><p class="soft" id="playing">${current.preview && !owned ? '試看：' : ''}${current.title}</p>`}
            <h2>課程單元</h2>${lessons.length ? html`<ol class="lessons" id="lessons"></ol>` : html`<p class="empty">單元準備中</p>`}
            ${c.description && html`<h2>課程介紹</h2><p class="description">${c.description}</p>`}</div>
        <aside class="buy"><p class="price">${price(c.price)}</p><p class="soft">${c.lessons} 個單元，${number(c.students, 0)} 位學員</p>
            ${c.reviews > 0 && html`<p class="rating num">${number(c.rating, 1)} 分<small>${c.reviews} 則評價</small></p>`}
            ${owned ? html`<div id="progress"></div><p class="message is-ok">課程已開通，選擇單元開始觀看。</p>`
            : status === 'PENDING' ? html`<p class="message is-ok">訂單已建立，確認付款後就會開通。</p><p><a class="more" href="${API}/account/index.html">查看我的訂單</a></p>`
            : html`<button type="button" class="button button-gold" id="buy">${c.price === 0 ? '免費加入' : '購買課程'}</button><p class="soft">${c.price > 0 && '目前由客服確認付款後開通，還沒有線上刷卡。'}</p>`}
            <p id="error" role="alert"></p></aside>
        <section id="reviews"></section></div>`);
    if (lessons.length) paintLessons();
    $('#buy')?.addEventListener('click', async event => {
        event.target.disabled = true;
        try { if (await signedIn(() => api(`/courses/${id}/order`, { method: 'POST' }))) await load(); }
        catch (e) { $('#error').textContent = e.message; event.target.disabled = false; }
    });
    $('#lessons')?.addEventListener('click', event => {
        const button = event.target.closest('[data-lesson], [data-done]');
        if (!button) return;
        const chosen = lessons.find(l => l.id === +(button.dataset.lesson ?? button.dataset.done));
        if (button.dataset.lesson) play(chosen);
        else mark(chosen, !chosen.completed).catch(e => { $('#error').textContent = e.message; });
    });
    $('#player')?.addEventListener('ended', () => { if (owned && !current.completed) mark(current, true).catch(() => {}); });
    reviews(status === 'PAID').catch(() => {});
}
load().catch(e => { render('#page', html`<div class="wrap page-head" id="error"></div>`); failed('#error', e); });
