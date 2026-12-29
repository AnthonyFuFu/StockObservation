import { $, api, failed, html, mentorCard, render, replayCard, roomCard, scheduleCard } from '../common/site.js';

/** 沒有直播時推薦專家；只查詢一次，不跟著直播清單重新整理 */
let mentors;
const suggest = async () => { mentors ??= api('/mentors').then(list => render('#mentors', list.slice(0, 3).map(mentorCard))); await mentors; $('#suggest').hidden = !$('#mentors').children.length; };

async function load() {
    try {
        const rooms = await api('/rooms');
        if (rooms.length) { $('#suggest').hidden = true; return render('#list', html`<div class="rooms">${rooms.map(roomCard)}</div>`); }
        render('#list', html`<p class="empty">目前沒有直播。訂閱喜歡的專家，開播時就能直接觀看。</p>`);
        await suggest().catch(() => { mentors = null; });
    } catch (e) { failed('#list', e); }
}
/** 有內容才顯示這一區 */
const section = (path, target, card) => api(path).then(list => { render(`${target} .rooms`, list.map(card)); $(target).hidden = !list.length; }).catch(() => {});
section('/schedules', '#schedules', scheduleCard);
section('/replays', '#replays', replayCard);
load();
setInterval(load, 10000);
