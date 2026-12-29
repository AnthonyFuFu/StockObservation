import { $, API, api, courseCard, failed, html, number, render, replayCard, scheduleCard, signedIn } from '../common/site.js';

const id = encodeURIComponent(new URLSearchParams(location.search).get('id') ?? '');

async function load() {
    const [{ mentor: m, courses }, schedules, replays] = await Promise.all([api(`/mentors/${id}`), ...['schedules', 'replays'].map(kind => api(`/${kind}?mentorId=${id}`).catch(() => []))]);
    const section = (title, list, card, css) => list.length > 0 && html`<section class="section wrap"><div class="section-head"><h2>${title}</h2></div><div class="${css}">${list.map(card)}</div></section>`;
    document.title = `${m.name}｜Stock Observation`;
    render('#page', html`
        <section class="intro"><div class="wrap">
            <div class="portrait"><b aria-hidden="true">${m.name.slice(0, 1)}</b>${m.introVideoUrl && html`<video src="${m.introVideoUrl}#t=0.5" controls playsinline preload="metadata" aria-label="${m.name}的介紹影片"></video>`}</div>
            <div><h1>${m.name}</h1><p class="headline">${m.headline}</p>
                <dl class="stats num"><div><dt>年資歷</dt><dd>${m.years}</dd></div><div><dt>人訂閱</dt><dd>${number(m.subscribers, 0)}</dd></div><div><dt>門課程</dt><dd>${m.courses}</dd></div></dl>
                <div class="actions">${m.liveRoomId && html`<a class="button button-gold" href="${API}/live/watch.html?room=${encodeURIComponent(m.liveRoomId)}">觀看直播</a>`}
                    <button type="button" class="button ${m.subscribed || m.liveRoomId ? '' : 'button-gold'}" id="subscribe">${m.subscribed ? '取消訂閱' : '訂閱'}</button></div>
                <p class="soft" id="note" role="status">${m.subscribed ? '你已訂閱，可以觀看直播與回放。' : '訂閱後可以觀看直播、回放並參與聊天室。'}</p></div>
        </div></section>
        <section class="section wrap about"><div><h2>關於${m.name}</h2><p>${m.bio || '這位專家還沒有填寫介紹。'}</p>${m.specialties.length > 0 && html`<div class="tags">${m.specialties.map(s => html`<span class="tag">${s}</span>`)}</div>`}</div>
            ${m.credentials.length > 0 && html`<div><h2>資歷</h2><ol class="credentials">${m.credentials.map(c => html`<li><span>${c.period}</span>${c.text}</li>`)}</ol></div>`}</section>
        ${section('即將開播', schedules, scheduleCard, 'rooms')}${section(`${m.name}的課程`, courses, courseCard, 'courses')}${section('直播回放', replays, replayCard, 'rooms')}`);
    $('#subscribe').addEventListener('click', async event => {
        event.target.disabled = true;
        try {
            const done = await signedIn(async () => { await api(`/mentors/${id}/subscription`, { method: m.subscribed ? 'DELETE' : 'POST' }); return true; });
            if (done) await load();
        } catch (e) { $('#note').textContent = e.message; event.target.disabled = false; }
    });
}
load().catch(e => { render('#page', html`<div class="wrap page-head" id="error"></div>`); failed('#error', e); });
