import { $, API, api, day, failed, html, loginUrl, me, mentorCard, price, render } from '../common/site.js';

const STATUS = { PAID: '已開通', PENDING: '等待確認付款', CANCELLED: '已取消' };
const user = await me;
if (!user.username) location.replace(loginUrl());
else {
    $('#name').textContent = user.displayName;
    $('#logout').addEventListener('click', async () => { await api('/auth/logout', { method: 'POST' }); location.href = `${API}/index.html`; });
    api('/me').then(({ mentors, orders }) => {
        render('#mentors', mentors.length ? html`<div class="mentors">${mentors.map(mentorCard)}</div>` : html`<div class="empty"><p>還沒有訂閱任何專家</p><a class="button" href="${API}/mentor/index.html">認識專家</a></div>`);
        render('#orders', orders.length ? html`<ul class="orders">${orders.map(o => html`<li><div><a href="${API}/course/detail.html?id=${o.courseId}">${o.courseTitle}</a><small>${o.mentorName}，${day(o.createdAt)} 下單</small></div><span class="num">${price(o.price)}</span><span class="tag">${STATUS[o.status]}</span></li>`)}</ul>` : html`<div class="empty"><p>還沒有購買課程</p><a class="button" href="${API}/course/index.html">瀏覽課程</a></div>`);
    }).catch(e => { failed('#mentors', e); render('#orders', ''); });
}
