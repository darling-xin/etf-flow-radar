import { useEffect, useMemo, useRef, useState } from "react";
import * as echarts from "echarts";
import { Download, Info } from "lucide-react";
import type { PeriodFreq, StockConnectData } from "../types/data";
import { exportSouthboundExcel } from "../utils/excel";
import { formatYi, getPeriodKey } from "../utils/series";

interface Props {
  data: StockConnectData;
  isDark: boolean;
}

const FREQS: Array<{ value: PeriodFreq; label: string }> = [
  { value: "D", label: "日" },
  { value: "W", label: "周" },
  { value: "M", label: "月" },
  { value: "Q", label: "季" },
  { value: "Y", label: "年" },
];

type HkBenchKey = "hsi" | "hstech" | "hk_biopharma";

export function StockConnectPanel({ data, isDark }: Props) {
  const [subTab, setSubTab] = useState<"southbound" | "northbound">("southbound");
  const [freq, setFreq] = useState<PeriodFreq>("D");
  const [benchKey, setBenchKey] = useState<HkBenchKey>("hk_biopharma");
  const [visibleSum, setVisibleSum] = useState<{ sum: number; start: string; end: string; count: number } | null>(null);

  const sbChartRef = useRef<HTMLDivElement | null>(null);
  const sbInstanceRef = useRef<echarts.ECharts | null>(null);
  const nbChartRef = useRef<HTMLDivElement | null>(null);
  const nbInstanceRef = useRef<echarts.ECharts | null>(null);

  // Aggregate Southbound by freq + merge benchmark close
  const sbAgg = useMemo(() => {
    const benchMap = new Map<string, number>();
    for (const [d, close] of data.hk_benchmarks[benchKey] || []) {
      if (close !== null) benchMap.set(d, close);
    }

    const buckets = new Map<
      string,
      { period: string; netBuy: number; shNet: number; szNet: number; totalAmt: number; cumNet: number | null; benchClose: number | null }
    >();
    for (const [date, netBuy, shNet, szNet, totalAmt, cumNet] of data.southbound) {
      const k = getPeriodKey(date, freq);
      const b = buckets.get(k) || {
        period: k,
        netBuy: 0,
        shNet: 0,
        szNet: 0,
        totalAmt: 0,
        cumNet: null,
        benchClose: null,
      };
      b.netBuy += Number(netBuy || 0);
      b.shNet += Number(shNet || 0);
      b.szNet += Number(szNet || 0);
      b.totalAmt += Number(totalAmt || 0);
      if (cumNet !== null) b.cumNet = cumNet;
      const bc = benchMap.get(date);
      if (bc !== undefined) b.benchClose = bc;
      buckets.set(k, b);
    }
    return Array.from(buckets.values()).map((x) => ({
      ...x,
      netBuy: Number(x.netBuy.toFixed(2)),
      shNet: Number(x.shNet.toFixed(2)),
      szNet: Number(x.szNet.toFixed(2)),
      totalAmt: Number(x.totalAmt.toFixed(2)),
    }));
  }, [data.southbound, data.hk_benchmarks, freq, benchKey]);

  // Render Southbound chart
  useEffect(() => {
    if (subTab !== "southbound" || !sbChartRef.current) return;
    if (!sbInstanceRef.current) {
      sbInstanceRef.current = echarts.init(sbChartRef.current);
    }
    const chart = sbInstanceRef.current;

    const upColor = isDark ? "#ef4d4f" : "#d9383a";
    const downColor = isDark ? "#24b472" : "#169c5e";
    const gridLine = isDark ? "#242934" : "#ebe8e0";
    const labelColor = isDark ? "#a1a9b8" : "#5c6370";
    const accentColor = isDark ? "#e89b3c" : "#b86e14";

    const defaultCount = freq === "D" ? 120 : freq === "W" ? 78 : 60;
    const startIdx = Math.max(0, sbAgg.length - defaultCount);
    const startPct = sbAgg.length > defaultCount ? (startIdx / sbAgg.length) * 100 : 0;

    if (sbAgg.length) {
      const slice = sbAgg.slice(startIdx);
      setVisibleSum({
        sum: Number(slice.reduce((a, b) => a + b.netBuy, 0).toFixed(2)),
        start: slice[0].period,
        end: slice[slice.length - 1].period,
        count: slice.length,
      });
    }

    const benchTitle =
      benchKey === "hk_biopharma" ? "广发港股创新药ETF(513120)" : benchKey === "hstech" ? "恒生科技" : "恒生指数";

    chart.setOption(
      {
        animation: false,
        tooltip: {
          trigger: "axis",
          axisPointer: { type: "cross" },
          backgroundColor: isDark ? "rgba(25,28,34,0.95)" : "rgba(255,255,255,0.96)",
          borderColor: isDark ? "#2c313d" : "#e4dfd3",
          textStyle: { color: isDark ? "#edf0f5" : "#1a1d24", fontSize: 12 },
          formatter: (params: unknown) => {
            const list = Array.isArray(params) ? params : [];
            if (!list.length) return "";
            const r = sbAgg[list[0].dataIndex as number];
            if (!r) return "";
            const cls = r.netBuy >= 0 ? upColor : downColor;
            return `
              <div style="font-variant-numeric: tabular-nums; line-height:1.5;">
                <div style="font-weight:700;">${r.period}</div>
                <div>南向净买入: <b style="color:${cls};">${formatYi(r.netBuy)} 亿港元</b></div>
                <div>沪市港股通: ${formatYi(r.shNet)} 亿 · 深市港股通: ${formatYi(r.szNet)} 亿</div>
                <div>${benchTitle}: <b>${r.benchClose ?? "--"}</b></div>
                <div style="color:${labelColor}; font-size:11px;">历史累计净买入: ${r.cumNet?.toFixed(1) ?? "--"} 亿</div>
              </div>
            `;
          },
        },
        grid: [
          { left: 56, right: 56, top: 20, height: "46%" },
          { left: 56, right: 56, top: "71%", height: "16%" },
        ],
        xAxis: [
          { type: "category", data: sbAgg.map((r) => r.period), axisLabel: { show: false }, axisLine: { lineStyle: { color: gridLine } } },
          { type: "category", gridIndex: 1, data: sbAgg.map((r) => r.period), axisLabel: { color: labelColor, fontSize: 11 }, axisLine: { lineStyle: { color: gridLine } } },
        ],
        yAxis: [
          {
            name: "基准点位",
            nameTextStyle: { color: labelColor, fontSize: 10 },
            scale: true,
            splitLine: { lineStyle: { color: gridLine } },
            axisLabel: { color: labelColor, fontSize: 11 },
          },
          {
            name: "累计净买(亿)",
            nameTextStyle: { color: accentColor, fontSize: 10 },
            scale: true,
            splitLine: { show: false },
            axisLabel: { color: accentColor, fontSize: 10 },
          },
          {
            gridIndex: 1,
            scale: true,
            splitNumber: 2,
            splitLine: { lineStyle: { color: gridLine } },
            axisLabel: { color: labelColor, fontSize: 10, formatter: (v: number) => `${v}亿` },
          },
        ],
        dataZoom: [
          { type: "inside", xAxisIndex: [0, 1], start: startPct, end: 100 },
          {
            type: "slider",
            xAxisIndex: [0, 1],
            top: "91%",
            height: 20,
            start: startPct,
            end: 100,
            borderColor: gridLine,
          },
        ],
        series: [
          {
            name: benchTitle,
            type: "line",
            yAxisIndex: 0,
            symbol: "none",
            lineStyle: { width: 1.8, color: isDark ? "#60a5fa" : "#2563eb" },
            data: sbAgg.map((r) => r.benchClose),
          },
          {
            name: "累计净买入",
            type: "line",
            yAxisIndex: 1,
            symbol: "none",
            lineStyle: { width: 1.6, type: "dashed", color: accentColor },
            data: sbAgg.map((r) => r.cumNet),
          },
          {
            name: "南向净买入",
            type: "bar",
            xAxisIndex: 1,
            yAxisIndex: 2,
            data: sbAgg.map((r) => ({
              value: r.netBuy,
              itemStyle: { color: r.netBuy >= 0 ? upColor : downColor },
            })),
          },
        ],
      },
      true
    );

    chart.off("datazoom");
    chart.on("datazoom", () => {
      const opt = chart.getOption() as { dataZoom?: Array<{ startValue?: number; endValue?: number; start?: number; end?: number }> };
      const dz = opt.dataZoom?.[0];
      if (!dz || !sbAgg.length) return;
      let s = dz.startValue;
      let e = dz.endValue;
      if (typeof s !== "number" || typeof e !== "number") {
        s = Math.floor(((dz.start ?? 0) / 100) * (sbAgg.length - 1));
        e = Math.ceil(((dz.end ?? 100) / 100) * (sbAgg.length - 1));
      }
      const sl = sbAgg.slice(Math.max(0, s), Math.min(sbAgg.length - 1, e) + 1);
      if (sl.length) {
        setVisibleSum({
          sum: Number(sl.reduce((a, b) => a + b.netBuy, 0).toFixed(2)),
          start: sl[0].period,
          end: sl[sl.length - 1].period,
          count: sl.length,
        });
      }
    });

    const onResize = () => chart.resize();
    window.addEventListener("resize", onResize);
    return () => window.removeEventListener("resize", onResize);
  }, [subTab, sbAgg, isDark, benchKey, freq]);

  // Render Northbound chart (with 2024-08-19 cutoff line)
  useEffect(() => {
    if (subTab !== "northbound" || !nbChartRef.current) return;
    if (!nbInstanceRef.current) {
      nbInstanceRef.current = echarts.init(nbChartRef.current);
    }
    const chart = nbInstanceRef.current;

    const upColor = isDark ? "#ef4d4f" : "#d9383a";
    const downColor = isDark ? "#24b472" : "#169c5e";
    const gridLine = isDark ? "#242934" : "#ebe8e0";
    const labelColor = isDark ? "#a1a9b8" : "#5c6370";
    const accentColor = isDark ? "#e89b3c" : "#b86e14";

    const recs = data.northbound;
    const dates = recs.map((r) => r[0]);
    const cutoffIdx = dates.findIndex((d) => d >= data.northbound_cutoff_date);
    const startPct = recs.length > 160 ? ((recs.length - 160) / recs.length) * 100 : 0;

    chart.setOption(
      {
        animation: false,
        tooltip: {
          trigger: "axis",
          axisPointer: { type: "cross" },
          backgroundColor: isDark ? "rgba(25,28,34,0.95)" : "rgba(255,255,255,0.96)",
          borderColor: isDark ? "#2c313d" : "#e4dfd3",
          textStyle: { color: isDark ? "#edf0f5" : "#1a1d24", fontSize: 12 },
          formatter: (params: unknown) => {
            const list = Array.isArray(params) ? params : [];
            if (!list.length) return "";
            const r = recs[list[0].dataIndex as number];
            if (!r) return "";
            const [d, netBuy, totalAmt, shAmt, szAmt, ratio] = r;
            const isPost = d >= data.northbound_cutoff_date;
            return `
              <div style="font-variant-numeric: tabular-nums; line-height:1.5;">
                <div style="font-weight:700;">${d} ${isPost ? "(现行成交额口径)" : "(历史净买入口径)"}</div>
                <div>北向总成交额: <b>${totalAmt?.toFixed(2) ?? "--"} 亿元</b></div>
                <div>沪股通: ${shAmt?.toFixed(1) ?? "--"} 亿 · 深股通: ${szAmt?.toFixed(1) ?? "--"} 亿</div>
                <div>20日均额活跃度: <b style="color:${accentColor};">${ratio?.toFixed(2) ?? "--"}x</b></div>
                ${
                  !isPost && netBuy !== null
                    ? `<div>历史当日净买入: <b style="color:${netBuy >= 0 ? upColor : downColor};">${formatYi(netBuy)} 亿</b></div>`
                    : `<div style="color:${labelColor}; font-size:11px;">2024-08-19起交易所不再日频披露净买入</div>`
                }
              </div>
            `;
          },
        },
        grid: [
          { left: 56, right: 56, top: 26, height: "45%" },
          { left: 56, right: 56, top: "74%", height: "14%" },
        ],
        xAxis: [
          { type: "category", data: dates, axisLabel: { show: false }, axisLine: { lineStyle: { color: gridLine } } },
          { type: "category", gridIndex: 1, data: dates, axisLabel: { color: labelColor, fontSize: 11 }, axisLine: { lineStyle: { color: gridLine } } },
        ],
        yAxis: [
          {
            name: "总成交额(亿)",
            nameTextStyle: { color: labelColor, fontSize: 10 },
            scale: true,
            splitLine: { lineStyle: { color: gridLine } },
            axisLabel: { color: labelColor, fontSize: 11 },
          },
          {
            name: "20日活跃度(x)",
            nameTextStyle: { color: accentColor, fontSize: 10 },
            scale: true,
            splitLine: { show: false },
            axisLabel: { color: accentColor, fontSize: 10, formatter: (v: number) => `${v}x` },
          },
          {
            gridIndex: 1,
            name: "历史净买(亿)",
            nameTextStyle: { color: labelColor, fontSize: 10 },
            scale: true,
            splitNumber: 2,
            splitLine: { lineStyle: { color: gridLine } },
            axisLabel: { color: labelColor, fontSize: 10 },
          },
        ],
        dataZoom: [
          { type: "inside", xAxisIndex: [0, 1], start: startPct, end: 100 },
          { type: "slider", xAxisIndex: [0, 1], top: "91%", height: 20, start: startPct, end: 100, borderColor: gridLine },
        ],
        series: [
          {
            name: "北向总成交额",
            type: "bar",
            yAxisIndex: 0,
            itemStyle: { color: isDark ? "rgba(96, 165, 250, 0.72)" : "rgba(37, 99, 235, 0.68)" },
            data: recs.map((r) => r[2]),
            markLine:
              cutoffIdx >= 0
                ? {
                    symbol: "none",
                    label: { formatter: "2024-08-19 停披日频净买入", color: accentColor, fontSize: 10 },
                    lineStyle: { color: accentColor, type: "dashed", width: 1.5 },
                    data: [{ xAxis: cutoffIdx }],
                  }
                : undefined,
          },
          {
            name: "20日活跃度",
            type: "line",
            yAxisIndex: 1,
            symbol: "none",
            lineStyle: { width: 1.5, color: accentColor },
            data: recs.map((r) => r[5]),
          },
          {
            name: "历史日频净买入(2024-08-18前)",
            type: "bar",
            xAxisIndex: 1,
            yAxisIndex: 2,
            data: recs.map((r) =>
              r[1] === null
                ? null
                : { value: r[1], itemStyle: { color: r[1] >= 0 ? upColor : downColor } }
            ),
          },
        ],
      },
      true
    );

    const onResize = () => chart.resize();
    window.addEventListener("resize", onResize);
    return () => window.removeEventListener("resize", onResize);
  }, [subTab, data, isDark]);

  useEffect(() => {
    return () => {
      sbInstanceRef.current?.dispose();
      nbInstanceRef.current?.dispose();
      sbInstanceRef.current = null;
      nbInstanceRef.current = null;
    };
  }, []);

  const sbLatest = data.latest_southbound;
  const nbLatest = data.latest_northbound;

  return (
    <div className="flex flex-col gap-4">
      {/* Top KPI summary cards */}
      <div className="grid grid-cols-1 gap-3 md:grid-cols-2">
        <div
          onClick={() => setSubTab("southbound")}
          className={`rounded-xl border p-4 cursor-pointer transition-all ${
            subTab === "southbound"
              ? "border-[var(--accent)] bg-[var(--bg-card)] shadow-sm"
              : "border-[var(--border)] bg-[var(--bg-card)] opacity-85 hover:opacity-100"
          }`}
        >
          <div className="flex items-center justify-between">
            <span className="text-sm font-bold text-[var(--text-primary)]">南向资金（港股通）</span>
            <span className="num text-xs text-[var(--text-muted)]">{sbLatest?.date ?? "--"}</span>
          </div>
          <div className="num mt-2 flex items-baseline gap-4">
            <span
              className={`text-2xl font-bold ${
                (sbLatest?.net_buy_yi ?? 0) >= 0 ? "text-[var(--up)]" : "text-[var(--down)]"
              }`}
            >
              {formatYi(sbLatest?.net_buy_yi)} 亿港元
            </span>
            <span className="text-xs text-[var(--text-secondary)]">
              沪 {formatYi(sbLatest?.sh_net_yi)} · 深 {formatYi(sbLatest?.sz_net_yi)}
            </span>
          </div>
          <div className="num mt-1 text-xs text-[var(--text-muted)]">
            成交额 {sbLatest?.total_amt_yi?.toFixed(1) ?? "--"} 亿 · 历史累计 {sbLatest?.cum_net_yi?.toFixed(0) ?? "--"} 亿
          </div>
        </div>

        <div
          onClick={() => setSubTab("northbound")}
          className={`rounded-xl border p-4 cursor-pointer transition-all ${
            subTab === "northbound"
              ? "border-[var(--accent)] bg-[var(--bg-card)] shadow-sm"
              : "border-[var(--border)] bg-[var(--bg-card)] opacity-85 hover:opacity-100"
          }`}
        >
          <div className="flex items-center justify-between">
            <span className="text-sm font-bold text-[var(--text-primary)]">北向资金（陆股通 · 成交口径）</span>
            <span className="num text-xs text-[var(--text-muted)]">{nbLatest?.date ?? "--"}</span>
          </div>
          <div className="num mt-2 flex items-baseline gap-4">
            <span className="text-2xl font-bold text-[var(--text-primary)]">
              {nbLatest?.total_amt_yi?.toFixed(2) ?? "--"} 亿元
            </span>
            <span className="text-xs font-semibold text-[var(--accent)]">
              20日均额 {nbLatest?.activity_ratio_20d?.toFixed(2) ?? "--"}x
            </span>
          </div>
          <div className="num mt-1 text-xs text-[var(--text-muted)]">
            沪股通 {nbLatest?.sh_amt_yi?.toFixed(1) ?? "--"} 亿 · 深股通 {nbLatest?.sz_amt_yi?.toFixed(1) ?? "--"} 亿（2024-08-19起仅披成交额）
          </div>
        </div>
      </div>

      {/* Sub-view content */}
      {subTab === "southbound" ? (
        <div className="flex flex-col gap-4">
          <div className="rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h3 className="text-base font-bold text-[var(--text-primary)]">
                  南向资金净买入与港股基准联动图
                </h3>
                {visibleSum && (
                  <div className="num mt-1 flex flex-wrap gap-4 text-xs">
                    <span>
                      可见区间累计净买入：
                      <strong className={visibleSum.sum >= 0 ? "text-[var(--up)]" : "text-[var(--down)]"}>
                        {formatYi(visibleSum.sum)} 亿港元
                      </strong>
                    </span>
                    <span className="text-[var(--text-muted)]">
                      {visibleSum.start} ~ {visibleSum.end} ({visibleSum.count} 根)
                    </span>
                  </div>
                )}
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <div className="inline-flex rounded-lg border border-[var(--border)] bg-[var(--bg-subtle)] p-0.5">
                  {(
                    [
                      { k: "hk_biopharma", l: "港股创新药(513120)" },
                      { k: "hstech", l: "恒生科技" },
                      { k: "hsi", l: "恒生指数" },
                    ] as const
                  ).map((b) => (
                    <button
                      key={b.k}
                      onClick={() => setBenchKey(b.k)}
                      className={`rounded-md px-2 py-1 text-xs font-medium cursor-pointer ${
                        benchKey === b.k
                          ? "bg-[var(--bg-card)] text-[var(--text-primary)] shadow-xs"
                          : "text-[var(--text-secondary)]"
                      }`}
                    >
                      {b.l}
                    </button>
                  ))}
                </div>

                <div className="inline-flex rounded-lg border border-[var(--border)] bg-[var(--bg-subtle)] p-0.5">
                  {FREQS.map((f) => (
                    <button
                      key={f.value}
                      onClick={() => setFreq(f.value)}
                      className={`rounded-md px-2 py-1 text-xs font-medium cursor-pointer ${
                        freq === f.value
                          ? "bg-[var(--bg-card)] text-[var(--text-primary)] shadow-xs"
                          : "text-[var(--text-secondary)]"
                      }`}
                    >
                      {f.label}
                    </button>
                  ))}
                </div>

                <button
                  onClick={() => exportSouthboundExcel(data.southbound)}
                  className="inline-flex items-center gap-1 rounded-lg border border-[var(--border)] bg-[var(--bg-subtle)] px-2.5 py-1 text-xs font-medium hover:bg-[var(--bg-hover)] cursor-pointer"
                >
                  <Download className="h-3.5 w-3.5" /> Excel
                </button>
              </div>
            </div>

            <div ref={sbChartRef} className="mt-2 h-[380px] w-full" />
          </div>

          <div className="rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-4">
            <h4 className="mb-2 text-sm font-bold text-[var(--text-primary)]">近期南向资金明细（近 15 日）</h4>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead>
                  <tr className="border-b border-[var(--border)] text-[var(--text-muted)]">
                    <th className="py-2 pr-2">日期</th>
                    <th className="py-2 px-2 text-right">净买入(亿港元)</th>
                    <th className="py-2 px-2 text-right">沪市港股通</th>
                    <th className="py-2 px-2 text-right">深市港股通</th>
                    <th className="py-2 pl-2 text-right">总成交额</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[var(--border)]/50">
                  {[...data.southbound].reverse().slice(0, 15).map((r) => {
                    const cls = (r[1] ?? 0) >= 0 ? "text-[var(--up)]" : "text-[var(--down)]";
                    return (
                      <tr key={r[0]}>
                        <td className="num py-2 pr-2 text-[var(--text-secondary)]">{r[0]}</td>
                        <td className={`num py-2 px-2 text-right font-bold ${cls}`}>{formatYi(r[1])}</td>
                        <td className="num py-2 px-2 text-right text-[var(--text-primary)]">{formatYi(r[2])}</td>
                        <td className="num py-2 px-2 text-right text-[var(--text-primary)]">{formatYi(r[3])}</td>
                        <td className="num py-2 pl-2 text-right text-[var(--text-secondary)]">{r[4]?.toFixed(1) ?? "--"}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      ) : (
        <div className="flex flex-col gap-4">
          <div className="flex items-start gap-2.5 rounded-xl border border-[var(--accent)]/40 bg-[var(--accent-soft)] p-3.5 text-xs text-[var(--text-primary)]">
            <Info className="mt-0.5 h-4 w-4 shrink-0 text-[var(--accent)]" />
            <div>
              <div className="font-bold">北向资金监管披露口径切换说明（2024-08-19）</div>
              <p className="mt-0.5 text-[var(--text-secondary)]">{data.northbound_note}</p>
            </div>
          </div>

          <div className="rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-4">
            <h3 className="text-base font-bold text-[var(--text-primary)]">
              北向资金每日总成交额 & 20日活跃度（叠加 2024-08-19 前历史净买入）
            </h3>
            <div ref={nbChartRef} className="mt-2 h-[380px] w-full" />
          </div>
        </div>
      )}
    </div>
  );
}
