// Cloudflare Pages Function: /api/intraday
// 代理盘中头部 ETF 实时行情并计算时间进度折算量比，15秒边缘缓存

interface IntradayItem {
  code: string;
  name: string;
  basket_id: string;
  featured: boolean;
  price: number;
  prev_close: number;
  pct_chg: number;
  amount_yi: number;
  avg5d_amount_yi: number | null;
  volume_ratio: number | null;
  is_surge: boolean;
}

const DEFAULT_WATCHLIST = [
  { code: "513120", name: "广发港股创新药ETF", basket_id: "hk_biopharma", featured: true },
  { code: "159567", name: "银华港股创新药ETF", basket_id: "hk_biopharma", featured: true },
  { code: "510300", name: "沪深300ETF华泰柏瑞", basket_id: "hs300", featured: false },
  { code: "510310", name: "沪深300ETF易方达", basket_id: "hs300", featured: false },
  { code: "510050", name: "上证50ETF华夏", basket_id: "sz50", featured: false },
  { code: "510500", name: "中证500ETF南方", basket_id: "zz500", featured: false },
  { code: "512100", name: "中证1000ETF南方", basket_id: "zz1000", featured: false },
  { code: "512050", name: "中证A500ETF华夏", basket_id: "zza500", featured: false },
  { code: "588000", name: "科创50ETF华夏", basket_id: "kc50", featured: false },
  { code: "159915", name: "创业板ETF易方达", basket_id: "cyb", featured: false },
];

export function getCnTradingProgress(): { isTrading: boolean; progress: number; timeStr: string } {
  const now = new Date();
  const utcMs = now.getTime() + now.getTimezoneOffset() * 60000;
  const cn = new Date(utcMs + 8 * 3600000);
  const day = cn.getDay();
  const hh = cn.getHours();
  const mm = cn.getMinutes();
  const totalMin = hh * 60 + mm;
  const pad = (n: number) => String(n).padStart(2, "0");
  const timeStr = `${cn.getFullYear()}-${pad(cn.getMonth() + 1)}-${pad(cn.getDate())} ${pad(hh)}:${pad(mm)}:${pad(cn.getSeconds())}`;

  if (day === 0 || day === 6) {
    return { isTrading: false, progress: 1.0, timeStr };
  }
  const morningStart = 9 * 60 + 30;
  const morningEnd = 11 * 60 + 30;
  const afternoonStart = 13 * 60;

  if (totalMin >= 9 * 60 + 25 && totalMin <= morningEnd) {
    const elapsed = Math.max(5, totalMin - morningStart);
    return { isTrading: true, progress: Math.min(0.5, elapsed / 240), timeStr };
  }
  if (totalMin > morningEnd && totalMin < afternoonStart) {
    return { isTrading: true, progress: 0.5, timeStr };
  }
  if (totalMin >= afternoonStart && totalMin <= 15 * 60 + 5) {
    const elapsed = 120 + Math.min(120, totalMin - afternoonStart);
    return { isTrading: true, progress: Math.min(1.0, elapsed / 240), timeStr };
  }
  return { isTrading: false, progress: 1.0, timeStr };
}

function toPrefixed(code: string): string {
  return code.startsWith("5") || code.startsWith("6") ? `sh${code}` : `sz${code}`;
}

async function fetch5DayAvgAmount(code: string): Promise<number | null> {
  const sym = toPrefixed(code);
  const url = `https://money.finance.sina.com.cn/quotes_service/api/json_v2.php/CN_MarketData.getKLineData?symbol=${sym}&scale=240&ma=no&datalen=6`;
  try {
    const res = await fetch(url, { headers: { Referer: "https://finance.sina.com.cn/" } });
    if (!res.ok) return null;
    const rows = (await res.json()) as Array<{ day: string; close: string; volume: string; amount?: string }>;
    if (!Array.isArray(rows) || rows.length < 2) return null;
    // Exclude today's partial bar if >= 2 rows; approximate amount from close * volume if amount absent
    const hist = rows.slice(0, -1).slice(-5);
    const amts = hist
      .map((r) => {
        if (r.amount) return Number(r.amount) / 1e8;
        return (Number(r.close) * Number(r.volume)) / 1e8;
      })
      .filter((x) => Number.isFinite(x) && x > 0);
    if (!amts.length) return null;
    return Number((amts.reduce((a, b) => a + b, 0) / amts.length).toFixed(2));
  } catch {
    return null;
  }
}

export async function fetchIntradaySnapshot(codesParam?: string) {
  const requestedCodes = codesParam
    ? codesParam.split(",").map((c) => c.trim()).filter(Boolean)
    : DEFAULT_WATCHLIST.map((w) => w.code);

  const metaMap = new Map(DEFAULT_WATCHLIST.map((w) => [w.code, w]));
  const qtCodes = requestedCodes.map(toPrefixed).join(",");
  const { isTrading, progress, timeStr } = getCnTradingProgress();

  // Tencent qt interface (utf8=1) returns reliable quotes without push2 rate limits
  const qtUrl = `https://qt.gtimg.cn/q=${qtCodes}`;
  const qtResp = await fetch(qtUrl, { headers: { Referer: "https://gu.qq.com/" } });
  const rawBuffer = await qtResp.arrayBuffer();
  // Tencent qt uses GBK by default; decode safely with fallback
  let text = "";
  try {
    text = new TextDecoder("gbk").decode(rawBuffer);
  } catch {
    text = new TextDecoder("utf-8").decode(rawBuffer);
  }

  const avgResults = await Promise.all(requestedCodes.map((c) => fetch5DayAvgAmount(c)));
  const avgMap = new Map(requestedCodes.map((c, idx) => [c, avgResults[idx]]));

  const items: IntradayItem[] = [];
  for (const line of text.split(";")) {
    const m = line.match(/v_(sh|sz)(\d{6})="([^"]+)"/);
    if (!m) continue;
    const code = m[2];
    const parts = m[3].split("~");
    if (parts.length < 38) continue;
    const name = metaMap.get(code)?.name || parts[1] || code;
    const price = Number(parts[3]) || 0;
    const prevClose = Number(parts[4]) || 0;
    const pctChg = Number(parts[32]) || (prevClose > 0 ? ((price - prevClose) / prevClose) * 100 : 0);
    // Tencent parts[37] is turnover in 万元 -> / 10000 = 亿元
    const amountYi = Number(((Number(parts[37]) || 0) / 10000).toFixed(2));
    const avg5d = avgMap.get(code) ?? null;
    const expectedAtProgress = avg5d !== null ? avg5d * Math.max(0.05, progress) : null;
    const volumeRatio =
      expectedAtProgress !== null && expectedAtProgress > 0
        ? Number((amountYi / expectedAtProgress).toFixed(2))
        : null;

    items.push({
      code,
      name,
      basket_id: metaMap.get(code)?.basket_id ?? "other",
      featured: metaMap.get(code)?.featured ?? false,
      price: Number(price.toFixed(3)),
      prev_close: Number(prevClose.toFixed(3)),
      pct_chg: Number(pctChg.toFixed(2)),
      amount_yi: amountYi,
      avg5d_amount_yi: avg5d,
      volume_ratio: volumeRatio,
      is_surge: volumeRatio !== null && volumeRatio >= 1.8,
    });
  }

  return {
    is_trading: isTrading,
    trading_progress: Number(progress.toFixed(2)),
    updated_at: timeStr,
    items,
  };
}

export const onRequestGet = async (context: { request: Request }) => {
  try {
    const url = new URL(context.request.url);
    const codes = url.searchParams.get("codes") ?? undefined;
    const payload = await fetchIntradaySnapshot(codes);
    return new Response(JSON.stringify(payload), {
      headers: {
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": "public, max-age=15",
      },
    });
  } catch (err) {
    return new Response(JSON.stringify({ error: String(err), items: [] }), {
      status: 500,
      headers: { "Content-Type": "application/json; charset=utf-8" },
    });
  }
};
