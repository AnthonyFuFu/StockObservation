import { API, api, day, gate, html, loginUrl, me, render } from '../common/site.js';

const id = encodeURIComponent(new URLSearchParams(location.search).get('id') ?? '');
async function open() {
    let replay;
    try { replay = await api(`/replays/${id}`); }
    catch { return gate('找不到這部回放', '回放可能已經下架。', `${API}/live/index.html`, '查看其他直播'); }
    const mentor = `${API}/mentor/detail.html?id=${replay.mentorId}`;
    document.title = `${replay.title}｜Stock Observation`;
    if (!replay.videoUrl) return (await me).username
        ? gate(replay.title, `訂閱${replay.mentorName}後就能觀看回放。`, mentor, '前往訂閱')
        : gate(replay.title, `這是${replay.mentorName}的直播回放，登入並訂閱後就能觀看。`, loginUrl(), '登入');
    render('#page', html`<div class="wrap replay"><a class="more" href="${API}/live/index.html">← 直播與回放</a><video src="${replay.videoUrl}" controls playsinline preload="metadata"></video><h1>${replay.title}</h1><p class="soft"><a href="${mentor}">${replay.mentorName}</a>，${day(replay.startedAt)} 直播</p></div>`);
}
open();
