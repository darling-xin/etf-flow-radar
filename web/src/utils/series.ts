import type { PeriodFreq, SeriesTuple } from "../types/data";

export interface AggregatedCandle {
  period: string;
  open: number | null;
  high: number | null;
  low: number | null;
  close: number | null;
  pct_chg: number | null;
  net_flow_yi: number;
  total_aum_yi: number;
  is_estimated: boolean;
  ma30: number | null;
  ma60: number | null;
  ma250: number | null;
}

export function getPeriodKey(dateStr: string, freq: PeriodFreq): string {
  if (freq === "D") return dateStr;
  if (freq === "M") return dateStr.slice(0, 7);
  if (freq === "Y") return dateStr.slice(0, 4);
  const [y, m, d] = dateStr.split("-").map(Number);
  if (freq === "Q") {
    const q = Math.floor((m - 1) / 3) + 1;
    return `${y}-Q${q}`;
  }
  // Week key: Monday date
  const dt = new Date(Date.UTC(y, m - 1, d));
  const day = dt.getUTCDay();
  const diffToMon = day === 0 ? -6 : 1 - day;
  dt.setUTCDate(dt.getUTCDate() + diffToMon);
  return dt.toISOString().slice(0, 10);
}

export function aggregateSeries(records: SeriesTuple[], freq: PeriodFreq): AggregatedCandle[] {
  if (!records.length) return [];

  const buckets = new Map<string, SeriesTuple[]>();
  for (const rec of records) {
    const k = getPeriodKey(rec[0], freq);
    const arr = buckets.get(k);
    if (arr) arr.push(rec);
    else buckets.set(k, [rec]);
  }

  const candles: AggregatedCandle[] = [];
  let prevClose: number | null = null;

  for (const [period, rows] of buckets.entries()) {
    let open: number | null = null;
    let high: number | null = null;
    let low: number | null = null;
    let close: number | null = null;
    let netFlow = 0;
    let totalAum = 0;
    let est = false;

    for (const r of rows) {
      const o = r[1];
      const h = r[2];
      const l = r[3];
      const c = r[4];
      if (open === null && o !== null) open = o;
      if (h !== null) high = high === null ? h : Math.max(high, h);
      if (l !== null) low = low === null ? l : Math.min(low, l);
      if (c !== null) close = c;
      netFlow += Number(r[6] || 0);
      totalAum = Number(r[7] || totalAum);
      if (r[8] === 1) est = true;
    }

    let pctChg: number | null = null;
    if (freq === "D" && rows.length === 1 && rows[0][5] !== null) {
      pctChg = rows[0][5];
    } else if (close !== null && prevClose !== null && prevClose !== 0) {
      pctChg = Number((((close - prevClose) / prevClose) * 100).toFixed(2));
    } else if (close !== null && open !== null && open !== 0) {
      pctChg = Number((((close - open) / open) * 100).toFixed(2));
    }

    if (close !== null) prevClose = close;

    candles.push({
      period,
      open,
      high,
      low,
      close,
      pct_chg: pctChg,
      net_flow_yi: Number(netFlow.toFixed(2)),
      total_aum_yi: Number(totalAum.toFixed(2)),
      is_estimated: est,
      ma30: null,
      ma60: null,
      ma250: null,
    });
  }

  // Compute MA30, MA60, MA250 on closes
  const computeMa = (periodLen: number, setter: (c: AggregatedCandle, v: number) => void) => {
    let sum = 0;
    const window: number[] = [];
    for (const c of candles) {
      if (c.close === null) continue;
      window.push(c.close);
      sum += c.close;
      if (window.length > periodLen) {
        sum -= window.shift()!;
      }
      if (window.length === periodLen) {
        setter(c, Number((sum / periodLen).toFixed(2)));
      }
    }
  };

  computeMa(30, (c, v) => (c.ma30 = v));
  computeMa(60, (c, v) => (c.ma60 = v));
  computeMa(250, (c, v) => (c.ma250 = v));

  return candles;
}

export function formatYi(val: number | null | undefined, showPlus = true): string {
  if (val === null || val === undefined || Number.isNaN(val)) return "--";
  const sign = showPlus && val > 0 ? "+" : "";
  return `${sign}${val.toFixed(2)}`;
}
