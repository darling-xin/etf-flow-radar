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

  useEffect(() => {
    if (subTab !== "southbound" || !sbChartRef.current) return;
    if (!sbInstanceRef.current) {
      sbInstanceRef.current = echarts.init(sbChartRef.current);
    }
    const chart = sbInstanceRef.current;

    const upColor = isDark ? "#f0605b" : "#df4843";
    const downColor = isDark ? "#24b982" : "#169a6b";
    const gridLine = isDark ? "#222c3c" : "#edf2f7";
    const labelColor = isDark ? "#9fb0c5" : "#66768a";
    const accentColor = isDark ? "#4aa3f5" : "#1b78d0";
    const cumColor = isDark ? "#f5a44d" : "#e58a2b";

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
          backgroundColor: isDark ? "rgba(22,29,39,0.96)" : "rgba(255,255,255,0.98)",
          borderColor: isDark ? "#253042" : "#e9eff6",
          textStyle: { color: isDark ? "#edf2f8" : "#141e2b", fontSize: 12 },
          formatter: (params: unknown) => {
            const list = Array.isArray(params) ? params : [];
            if (!list.length) return "";
            const r = sbAgg[list[0].dataIndex as number];
            if (!r) return "";
            const cls = r.netBuy >= 0 ? upColor : downColor;
            return `
              <div style="font-variant-numeric: tabular-nums; line-height:1.55;">
                <div style="font-weight:700;">${r.period}</div>
                <div>南向净买入: <b style="color:${cls};">${formatYi(r.netBuy)} 亿港元</b></div>
                <div>沪 ${formatYi(r.shNet)} 亿 &nbsp; 深 ${formatYi(r.szNet)} 亿</div>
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
            nameTextStyle: { color: cumColor, fontSize: 10 },
            scale: true,
            splitLine: { show: false },
            axisLabel: { color: cumColor, fontSize: 10 },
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
            fillerColor: isDark ? "rgba(74,163,245,0.16)" : "rgba(27,120,208,0.10)",
            handleStyle: { color: accentColor },
          },
        ],
        series: [
          {
            name: benchTitle,
            type: "line",
            yAxisIndex: 0,
            symbol: "none",
            lineStyle: { width: 1.8, color: accentColor },
            data: sbAgg.map((r) => r.benchClose),
          },
          {
            name: "累计净买入",
            type: "line",
            yAxisIndex: 1,
            symbol: "none",
            lineStyle: { width: 1.5, type: "dashed", color: cumColor },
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

  useEffect(() => {
    if (subTab !== "northbound" || !nbChartRef.current) return;
    if (!nbInstanceRef.current) {
      nbInstanceRef.current = echarts.init(nbChartRef.current);
    }
    const chart = nbInstanceRef.current;

    const upColor = isDark ? "#f0605b" : "#df4843";
    const downColor = isDark ? "#24b982" : "#169a6b";
    const gridLine = isDark ? "#222c3c" : "#edf2f7";
    const labelColor = isDark ? "#9fb0c5" : "#66768a";
    const accentColor = isDark ? "#4aa3f5" : "#1b78d0";
    const lineColor = isDark ? "#f5a44d" : "#e58a2b";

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
          backgroundColor: isDark ? "rgba(22,29,39,0.96)" : "rgba(255,255,255,0.98)",
          borderColor: isDark ? "#253042" : "#e9eff6",
          textStyle: { color: isDark ? "#edf2f8" : "#141e2b", fontSize: 12 },
          formatter: (params: unknown) => {
            const list = Array.isArray(params) ? params : [];
            if (!list.length) return "";
            const r = recs[list[0].dataIndex as number];
            if (!r) return "";
            const [d, netBuy, totalAmt, shAmt, szAmt, ratio] = r;
            const isPost = d >= data.northbound_cutoff_date;
            return `
              <div style="font-variant-numeric: tabular-nums; line-height:1.55;">
                <div style="font-weight:700;">${d} ${isPost ? "(现行成交额口径)" : "(历史净买入口径)"}</div>
                <div>北向总成交额: <b>${totalAmt?.toFixed(2) ?? "--"} 亿元</b></div>
                <div>沪股通 ${shAmt?.toFixed(1) ?? "--"} 亿 &nbsp; 深股通 ${szAmt?.toFixed(1) ?? "--"} 亿</div>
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
            nameTextStyle: { color: lineColor, fontSize: 10 },
            scale: true,
            splitLine: { show: false },
            axisLabel: { color: lineColor, fontSize: 10, formatter: (v: number) => `${v}x` },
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
          {
            type: "slider",
            xAxisIndex: [0, 1],
            top: "91%",
            height: 20,
            start: startPct,
            end: 100,
            borderColor: gridLine,
            fillerColor: isDark ? "rgba(74,163,245,0.16)" : "rgba(27,120,208,0.10)",
            handleStyle: { color: accentColor },
          },
        ],
        series: [
          {
            name: "北向总成交额",
            type: "bar",
            yAxisIndex: 0,
            itemStyle: { color: isDark ? "rgba(74, 163, 245, 0.65)" : "rgba(27, 120, 208, 0.68)" },
            data: recs.map((r) => r[2]),
            markLine:
              cutoffIdx >= 0
                ? {
                    symbol: "none",
                    label: { formatter: "2024-08-19 停披日频净买入", color: lineColor, fontSize: 10 },
                    lineStyle: { color: lineColor, type: "dashed", width: 1.5 },
                    data: [{ xAxis: cutoffIdx }],
                  }
                : undefined,
          },
          {
            name: "20日活跃度",
            type: "line",
            yAxisIndex: 1,
            symbol: "none",
            lineStyle: { width: 1.5, color: lineColor },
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
    <div className="flex flex-col gap-5">
      {/* Top KPI summary switch cards */}
      <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
        <div
          onClick={() => setSubTab("southbound")}
          className={`sheet cursor-pointer overflow-hidden transition-all ${
            subTab === "southbound"
              ? "border-t-[3px] border-t-[var(--accent)]"
              : "opacity-80 hover:opacity-100"
          } p-5`}
        >
          <div className="flex items-center justify-between">
            <span className="text-sm font-semibold text-[var(--text-primary)]">南向资金（港股通）</span>
            <span className="num text-xs text-[var(--text-muted)]">{sbLatest?.date ?? "--"}</span>
          </div>
          <div className="num mt-2 flex items-baseline gap-4">
            <span
              className={`text-2xl font-semibold tracking-tight ${
                (sbLatest?.net_buy_yi ?? 0) >= 0 ? "text-[var(--up)]" : "text-[var(--down)]"
              }`}
            >
              {formatYi(sbLatest?.net_buy_yi)} 亿港元
            </span>
            <span className="text-xs text-[var(--text-secondary)]">
              沪 {formatYi(sbLatest?.sh_net_yi)}&nbsp;&nbsp;深 {formatYi(sbLatest?.sz_net_yi)}
            </span>
          </div>
          <div className="num mt-1.5 text-xs text-[var(--text-muted)]">
            成交额 {sbLatest?.total_amt_yi?.toFixed(1) ?? "--"} 亿&nbsp;&nbsp;历史累计{" "}
            {sbLatest?.cum_net_yi?.toFixed(0) ?? "--"} 亿
          </div>
        </div>

        <div
          onClick={() => setSubTab("northbound")}
          className={`sheet cursor-pointer overflow-hidden transition-all ${
            subTab === "northbound"
              ? "border-t-[3px] border-t-[var(--accent)]"
              : "opacity-80 hover:opacity-100"
          } p-5`}
        >
          <div className="flex items-center justify-between">
            <span className="text-sm font-semibold text-[var(--text-primary)]">北向资金（陆股通成交口径）</span>
            <span className="num text-xs text-[var(--text-muted)]">{nbLatest?.date ?? "--"}</span>
          </div>
          <div className="num mt-2 flex items-baseline gap-4">
            <span className="text-2xl font-semibold tracking-tight text-[var(--text-primary)]">
              {nbLatest?.total_amt_yi?.toFixed(2) ?? "--"} 亿元
            </span>
            <span className="text-xs font-semibold text-[var(--accent)]">
              20日均额 {nbLatest?.activity_ratio_20d?.toFixed(2) ?? "--"}x
            </span>
          </div>
          <div className="num mt-1.5 text-xs text-[var(--text-muted)]">
            沪股通 {nbLatest?.sh_amt_yi?.toFixed(1) ?? "--"} 亿&nbsp;&nbsp;深股通{" "}
            {nbLatest?.sz_amt_yi?.toFixed(1) ?? "--"} 亿（2024-08-19起仅披成交额）
          </div>
        </div>
      </div>

      {/* Sub-view content */}
      {subTab === "southbound" ? (
        <div className="flex flex-col gap-5">
          <div className="sheet p-5">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <h3 className="text-base font-semibold text-[var(--text-primary)]">
                  南向净买入与港股基准联动
                </h3>
                {visibleSum && (
                  <div className="num mt-1 flex flex-wrap gap-4 text-xs">
                    <span>
                      区间累计净买入：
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
                <div className="inline-flex rounded-lg bg-[var(--bg-subtle)] p-1">
                  {(
                    [
                      { k: "hk_biopharma", l: "港股创新药" },
                      { k: "hstech", l: "恒生科技" },
                      { k: "hsi", l: "恒生指数" },
                    ] as const
                  ).map((b) => (
                    <button
                      key={b.k}
                      onClick={() => setBenchKey(b.k)}
                      className={`rounded-md px-2.5 py-1 text-xs font-medium transition-all cursor-pointer ${
                        benchKey === b.k
                          ? "bg-[var(--accent)] text-white shadow-xs"
                          : "text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                      }`}
                    >
                      {b.l}
                    </button>
                  ))}
                </div>

                <div className="inline-flex rounded-lg bg-[var(--bg-subtle)] p-1">
                  {FREQS.map((f) => (
                    <button
                      key={f.value}
                      onClick={() => setFreq(f.value)}
                      className={`rounded-md px-2.5 py-1 text-xs transition-all cursor-pointer ${
                        freq === f.value
                          ? "bg-[var(--bg-card)] font-semibold text-[var(--accent)] shadow-xs"
                          : "font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                      }`}
                    >
                      {f.label}
                    </button>
                  ))}
                </div>

                <button
                  onClick={() => exportSouthboundExcel(data.southbound)}
                  className="inline-flex items-center gap-1.5 rounded-full bg-[var(--bg-subtle)] px-3 py-1.5 text-xs font-medium text-[var(--text-primary)] transition-colors hover:bg-[var(--bg-hover)] cursor-pointer"
                >
                  <Download className="h-3.5 w-3.5" /> 导出 Excel
                </button>
              </div>
            </div>

            <div ref={sbChartRef} className="mt-3 h-[380px] w-full" />
          </div>

          <div className="sheet p-5">
            <h4 className="mb-3 text-[15px] font-semibold text-[var(--text-primary)]">
              近期交易日明细（近 15 日）
            </h4>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-[13px]">
                <thead>
                  <tr className="border-b border-[var(--border)] text-xs text-[var(--text-muted)]">
                    <th className="py-2.5 pr-3 font-medium">日期</th>
                    <th className="py-2.5 px-3 text-right font-medium">净买入(亿港元)</th>
                    <th className="py-2.5 px-3 text-right font-medium">沪市港股通</th>
                    <th className="py-2.5 px-3 text-right font-medium">深市港股通</th>
                    <th className="py-2.5 pl-3 text-right font-medium">总成交额</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[var(--border)]">
                  {[...data.southbound].reverse().slice(0, 15).map((r) => {
                    const cls = (r[1] ?? 0) >= 0 ? "text-[var(--up)]" : "text-[var(--down)]";
                    return (
                      <tr key={r[0]} className="hover:bg-[var(--bg-subtle)]/40">
                        <td className="num py-2.5 pr-3 text-[var(--text-secondary)]">{r[0]}</td>
                        <td className={`num py-2.5 px-3 text-right font-semibold ${cls}`}>{formatYi(r[1])}</td>
                        <td className="num py-2.5 px-3 text-right text-[var(--text-primary)]">{formatYi(r[2])}</td>
                        <td className="num py-2.5 px-3 text-right text-[var(--text-primary)]">{formatYi(r[3])}</td>
                        <td className="num py-2.5 pl-3 text-right text-[var(--text-secondary)]">
                          {r[4]?.toFixed(1) ?? "--"}
                        </td>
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
          <div className="flex items-start gap-2.5 rounded-2xl bg-[var(--accent-soft)] p-4 text-xs text-[var(--text-primary)]">
            <Info className="mt-0.5 h-4 w-4 shrink-0 text-[var(--accent)]" />
            <div>
              <div className="font-semibold text-[var(--accent)]">
                北向资金披露口径说明（2024-08-19 起切换）
              </div>
              <p className="mt-0.5 text-[var(--text-secondary)]">{data.northbound_note}</p>
            </div>
          </div>

          <div className="sheet p-5">
            <h3 className="text-base font-semibold text-[var(--text-primary)]">
              北向每日总成交额与 20 日活跃度（叠加 2024-08-19 前历史净买入）
            </h3>
            <div ref={nbChartRef} className="mt-3 h-[380px] w-full" />
          </div>
        </div>
      )}
    </div>
  );
}
