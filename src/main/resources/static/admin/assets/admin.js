const $ = (selector, root = document) => root.querySelector(selector);
const csrf = () => document.cookie.split('; ').find(c => c.startsWith('XSRF-TOKEN='))?.slice(11) ?? '';

// 手機選單
const menuButton = $('.menu-button');
menuButton?.addEventListener('click', () => {
    const open = $('.side').classList.toggle('is-open');
    menuButton.setAttribute('aria-expanded', open);
});

// 有 data-confirm 的按鈕先詢問再送出
const dialog = $('dialog.confirm');
const ask = message => new Promise(resolve => {
    $('p', dialog).textContent = message;
    dialog.returnValue = 'no';
    dialog.addEventListener('close', () => resolve(dialog.returnValue === 'yes'), { once: true });
    dialog.showModal();
});
document.addEventListener('click', async event => {
    const button = event.target.closest('[data-confirm]');
    if (!button || button.dataset.confirmed) return;
    event.preventDefault();
    if (!await ask(button.dataset.confirm)) return;
    if (button.dataset.closeRoom) {
        const form = $('#close-room');
        form.action = form.action.replace('ROOM', encodeURIComponent(button.dataset.closeRoom));
        form.submit();
        return;
    }
    button.dataset.confirmed = 'yes';
    button.form.requestSubmit(button);
    if (button.dataset.busy) {
        button.textContent = button.dataset.busy;
        setTimeout(() => { button.disabled = true; });
    }
});

// 直播清單：後端以 SSE 送來重新產生的 HTML，直接換上
for (const box of document.querySelectorAll('[data-live-stream]')) {
    const swap = event => { box.innerHTML = event.data; };
    const source = new EventSource(box.dataset.liveStream);
    source.addEventListener('message', swap);
    addEventListener('pagehide', () => source.close());
}

// 影片上傳（顯示進度）
const upload = $('#upload');
upload?.addEventListener('submit', event => {
    event.preventDefault();
    const status = $('.upload-status'), text = $('span', status), bar = $('progress', status), button = $('button', upload);
    const request = new XMLHttpRequest();
    const failed = message => { text.textContent = message; button.disabled = false; };
    request.open('POST', upload.dataset.url);
    request.setRequestHeader('X-XSRF-TOKEN', csrf());
    request.upload.onprogress = e => { bar.value = e.loaded / e.total * 100; text.textContent = e.loaded === e.total ? '處理中' : `已上傳 ${Math.round(bar.value)}%`; };
    request.onload = () => {
        if (request.status < 300) return location.reload();
        let message = '上傳失敗，請重新整理後再試';
        try { message = JSON.parse(request.responseText).message || message; } catch { /* 不是 JSON 時使用預設訊息 */ }
        failed(message);
    };
    request.onerror = () => failed('連線中斷，請再試一次');
    status.hidden = false;
    button.disabled = true;
    request.send(new FormData(upload));
});
