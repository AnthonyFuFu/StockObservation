import { api, failed, html, mentorCard, render } from '../common/site.js';

api('/mentors').then(list => render('#list', list.length ? html`<div class="mentors">${list.map(mentorCard)}</div>` : html`<p class="empty">專家資料準備中</p>`)).catch(e => failed('#list', e));
