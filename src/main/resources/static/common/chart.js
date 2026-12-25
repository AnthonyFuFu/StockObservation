// 黑金配色的圖表（TradingView Lightweight Charts）
import { API } from './site.js';

const ready = new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = `${API}/vendor/lightweight-charts.js`;
    script.onload = () => resolve(window.LightweightCharts);
    script.onerror = reject;
    document.head.append(script);
});
const UP = '#ee6a5f', DOWN = '#4cb58c';
const time = point => new Date((point.timestamp + 8 * 3600) * 1000).toISOString().slice(0, 10); // 台北日期

export const AVERAGES = [[5, '#ecd7a4'], [20, '#7fa9d8']];

/** type：candle 日 K 與成交量、area 走勢；averages 加上均線；onHover 收到游標所在的資料。回傳的函式會移除圖表 */
export async function draw(box, points, { type = 'candle', axes = true, averages = false, onHover } = {}) {
    const { createChart, CandlestickSeries, HistogramSeries, AreaSeries, LineSeries } = await ready;
    const chart = createChart(box, {
        autoSize: true,
        layout: { background: { color: 'transparent' }, textColor: '#b8ae9b', fontFamily: 'Manrope, sans-serif', fontSize: 13 },
        grid: { vertLines: { visible: false }, horzLines: { color: '#25211a', visible: axes } },
        rightPriceScale: { borderVisible: false, visible: axes }, timeScale: { borderColor: '#2e2920', visible: axes },
        localization: { locale: 'zh-TW', dateFormat: 'yyyy/MM/dd' },
        handleScroll: { vertTouchDrag: false, mouseWheel: false }, handleScale: { mouseWheel: false },
    });
    if (type === 'area') {
        chart.addSeries(AreaSeries, { lineColor: '#e0c281', lineWidth: 2, topColor: 'rgb(203 171 102 / .34)', bottomColor: 'rgb(203 171 102 / 0)', priceLineVisible: false, lastValueVisible: axes })
            .setData(points.map(p => ({ time: time(p), value: p.close })));
    } else {
        chart.addSeries(CandlestickSeries, { upColor: UP, borderUpColor: UP, wickUpColor: UP, downColor: DOWN, borderDownColor: DOWN, wickDownColor: DOWN })
            .setData(points.filter(p => p.open != null).map(p => ({ time: time(p), open: p.open, high: p.high, low: p.low, close: p.close })));
        if (points.some(p => p.volume)) {
            chart.addSeries(HistogramSeries, { priceScaleId: 'volume', priceFormat: { type: 'volume' }, priceLineVisible: false, lastValueVisible: false })
                .setData(points.map(p => ({ time: time(p), value: p.volume ?? 0, color: p.close >= p.open ? 'rgb(238 106 95 / .4)' : 'rgb(76 181 140 / .4)' })));
            chart.priceScale('volume').applyOptions({ scaleMargins: { top: .8, bottom: 0 } });
            chart.priceScale('right').applyOptions({ scaleMargins: { top: .06, bottom: .26 } });
        }
    }
    if (averages) {
        for (const [days, color] of AVERAGES) {
            chart.addSeries(LineSeries, { color, lineWidth: 1.5, priceLineVisible: false, lastValueVisible: false, crosshairMarkerVisible: false })
                .setData(points.flatMap((p, i) => i < days - 1 ? [] : [{ time: time(p), value: points.slice(i - days + 1, i + 1).reduce((sum, q) => sum + q.close, 0) / days }]));
        }
    }
    if (onHover) {
        const byTime = new Map(points.map(p => [time(p), p]));
        chart.subscribeCrosshairMove(event => onHover(byTime.get(event.time) ?? null));
    }
    chart.timeScale().fitContent();
    return () => chart.remove();
}
