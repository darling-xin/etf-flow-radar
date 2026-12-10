import { useEffect, useMemo, useRef, useState } from "react";
import * as echarts from "echarts";
import type { BasketSeriesData, PeriodFreq } from "../types/data";
import { aggregateSeries, formatYi } from "../utils/series";

interface Props {
  series: BasketSeriesData;
  isDark: boolean;
}

const FREQ_OPTIONS: Array<{ value: PeriodFreq; label: string }> = [
  { value: "D", label: "日K" },
  { value: "W", label: "周K" },
  { value: "M", label: "月K" },
  { value: "Q", label: "季K" },
  { value: "Y", label: "年K" },
];

export function IndexFlowChart({ series, isDark }: Props) {
  const [freq, setFreq] = useState<PeriodFreq>("D");
  const [showMa30, setShowMa30] = useState(true);
  const [showMa60, setShowMa60] = useState(true);
  const [showMa250, setShowMa250] = useState(true);
  const [zoomRange, setZoomRange] = useState<{ startIdx: number; endIdx: number } | null>(null);

  const chartRef = useRef<HTMLDivElement | null>(null);
  const instanceRef = useRef<echarts.ECharts | null>(null);

  const candles = useMemo(() => aggregateSeries(series.records, freq), [series.records, freq]);

  // Reset default zoom window when basket or freq changes
  useEffect(() => {
    if (!candles.length) {
      setZoomRange(null);
      return;
    }
    const defaultCount = freq === "D" ? 90 : freq === "W" ? 78 : 60;
    const startIdx = Math.max(0, candles.length - defaultCount);
    setZoomRange({ startIdx, endIdx: candles.length - 1 });
  }, [candles.length, series.basket_id, freq]);

  const visibleSummary = useMemo(() => {
    if (!candles.length) return null;
    const sIdx = zoomRange ? Math.max(0, zoomRange.startIdx) : 0;
    const eIdx = zoomRange ? Math.min(candles.length - 1, zoomRange.endIdx) : candles.length - 1;
    const slice = candles.slice(sIdx, eIdx + 1);
    const sumFlow = slice.reduce((acc, c) => acc + c.net_flow_yi, 0);
    const latest = candles[candles.length - 1];
    return {
      latestPeriod: latest.period,
      latestFlow: latest.net_flow_yi,
      latestIsEst: latest.is_estimated,
      visibleSum: Number(sumFlow.toFixed(2)),
      startPeriod: slice[0]?.period ?? latest.period,
      endPeriod: slice[slice.length - 1]?.period ?? latest.period,
      count: slice.length,
    };
  }, [candles, zoomRange]);

  useEffect(() => {
    if (!chartRef.current) return;
    if (!instanceRef.current) {
      instanceRef.current = echarts.init(chartRef.current);
    }
    const chart = instanceRef.current;

    const upColor = isDark ? "#ef4d4f" : "#d9383a";
    const downColor = isDark ? "#24b472" : "#169c5e";
    const gridLine = isDark ? "#242934" : "#ebe8e0";
    const labelColor = isDark ? "#a1a9b8" : "#5c6370";
    const ma30Color = isDark ? "#ff5c5c" : "#e03e3e";
    const ma60Color = isDark ? "#2bd47d" : "#18a058";
    const ma250Color = isDark ? "#d1d5db" : "#2b303b";

    const periods = candles.map((c) => c.period);
    const klineValues = candles.map((c) => [c.open ?? c.close, c.close, c.low ?? c.close, c.high ?? c.close]);
    const defaultCount = freq === "D" ? 90 : freq === "W" ? 78 : 60;
    const startPct = candles.length > defaultCount ? Math.max(0, ((candles.length - defaultCount) / candles.length) * 100) : 0;

    const option: echarts.EChartsOption = {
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
          const idx = list[0].dataIndex as number;
          const c = candles[idx];
          if (!c) return "";
          const pctStr = c.pct_chg !== null ? `${c.pct_chg > 0 ? "+" : ""}${c.pct_chg.toFixed(2)}%` : "--";
          const pctCls = (c.pct_chg ?? 0) >= 0 ? upColor : downColor;
          const flowCls = c.net_flow_yi >= 0 ? upColor : downColor;
          return `
            <div style="font-variant-numeric: tabular-nums; line-height:1.5;">
              <div style="font-weight:700; margin-bottom:2px;">${c.period}${c.is_estimated ? " (含估算)" : ""}</div>
              <div>收盘: <b>${c.close?.toFixed(2) ?? "--"}</b> <span style="color:${pctCls}; font-weight:600;">${pctStr}</span></div>
              <div>${series.basket_name}净流入: <span style="color:${flowCls}; font-weight:700;">${formatYi(c.net_flow_yi)} 亿</span></div>
              <div style="color:${labelColor}; font-size:11px;">篮子总规模: ${c.total_aum_yi.toFixed(1)} 亿</div>
            </div>
          `;
        },
      },
      axisPointer: { link: [{ xAxisIndex: "all" }] },
      grid: [
        { left: 54, right: 16, top: 14, height: "52%" },
        { left: 54, right: 16, top: "71%", height: "17%" },
      ],
      xAxis: [
        {
          type: "category",
          data: periods,
          boundaryGap: true,
          axisLine: { lineStyle: { color: gridLine } },
          axisLabel: { show: false },
          min: "dataMin",
          max: "dataMax",
        },
        {
          type: "category",
          gridIndex: 1,
          data: periods,
          boundaryGap: true,
          axisLine: { lineStyle: { color: gridLine } },
          axisLabel: { color: labelColor, fontSize: 11 },
          min: "dataMin",
          max: "dataMax",
        },
      ],
      yAxis: [
        {
          scale: true,
          splitLine: { lineStyle: { color: gridLine } },
          axisLabel: { color: labelColor, fontSize: 11 },
        },
        {
          scale: true,
          gridIndex: 1,
          splitNumber: 2,
          splitLine: { lineStyle: { color: gridLine } },
          axisLabel: {
            color: labelColor,
            fontSize: 10,
            formatter: (v: number) => `${v}亿`,
          },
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
          fillerColor: isDark ? "rgba(232,155,60,0.16)" : "rgba(184,110,20,0.12)",
          handleStyle: { color: isDark ? "#e89b3c" : "#b86e14" },
          textStyle: { color: labelColor, fontSize: 10 },
        },
      ],
      series: [
        {
          name: series.benchmark_name,
          type: "candlestick",
          data: klineValues,
          itemStyle: {
            color: upColor,
            color0: downColor,
            borderColor: upColor,
            borderColor0: downColor,
          },
        },
        {
          name: "MA30",
          type: "line",
          smooth: false,
          symbol: "none",
          lineStyle: { width: 1.2, color: ma30Color, opacity: showMa30 ? 0.9 : 0 },
          data: showMa30 ? candles.map((c) => c.ma30) : [],
        },
        {
          name: "MA60",
          type: "line",
          smooth: false,
          symbol: "none",
          lineStyle: { width: 1.2, color: ma60Color, opacity: showMa60 ? 0.9 : 0 },
          data: showMa60 ? candles.map((c) => c.ma60) : [],
        },
        {
          name: "MA250",
          type: "line",
          smooth: false,
          symbol: "none",
          lineStyle: { width: 1.3, color: ma250Color, opacity: showMa250 ? 0.9 : 0 },
          data: showMa250 ? candles.map((c) => c.ma250) : [],
        },
        {
          name: "净流入(亿)",
          type: "bar",
          xAxisIndex: 1,
          yAxisIndex: 1,
          data: candles.map((c) => ({
            value: c.net_flow_yi,
            itemStyle: { color: c.net_flow_yi >= 0 ? upColor : downColor },
          })),
        },
      ],
    };

    chart.setOption(option, true);

    const handleZoom = () => {
      const opt = chart.getOption() as { dataZoom?: Array<{ startValue?: number; endValue?: number; start?: number; end?: number }> };
      const dz = opt.dataZoom?.[0];
      if (!dz || !candles.length) return;
      let sIdx = dz.startValue;
      let eIdx = dz.endValue;
      if (typeof sIdx !== "number" || typeof eIdx !== "number") {
        const sPct = (dz.start ?? 0) / 100;
        const ePct = (dz.end ?? 100) / 100;
        sIdx = Math.floor(sPct * (candles.length - 1));
        eIdx = Math.ceil(ePct * (candles.length - 1));
      }
      setZoomRange({ startIdx: Math.max(0, sIdx), endIdx: Math.min(candles.length - 1, eIdx) });
    };

    chart.off("datazoom");
    chart.on("datazoom", handleZoom);

    const onResize = () => chart.resize();
    window.addEventListener("resize", onResize);
    return () => {
      window.removeEventListener("resize", onResize);
    };
  }, [candles, isDark, showMa30, showMa60, showMa250, series.basket_id, series.benchmark_name, series.basket_name, freq]);

  useEffect(() => {
    return () => {
      instanceRef.current?.dispose();
      instanceRef.current = null;
    };
  }, []);

  return (
    <div className="rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <div className="flex items-center gap-2">
            <h2 className="text-base font-bold text-[var(--text-primary)]">
              {series.basket_name} 资金流入流出图
            </h2>
            <span className="rounded bg-[var(--bg-subtle)] px-2 py-0.5 text-xs text-[var(--text-secondary)]">
              基准：{series.benchmark_name} ({series.benchmark_code})
            </span>
          </div>
          {visibleSummary && (
            <div className="num mt-1.5 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs">
              <span>
                {freq === "D" ? "当天" : "本期"} ({visibleSummary.latestPeriod})：
                <strong className={visibleSummary.latestFlow >= 0 ? "text-[var(--up)]" : "text-[var(--down)]"}>
                  {formatYi(visibleSummary.latestFlow)} 亿
                </strong>
                {visibleSummary.latestIsEst ? <em className="ml-1 text-[var(--accent)]">(含估算)</em> : null}
              </span>
              <span>
                可见区间累计：
                <strong className={visibleSummary.visibleSum >= 0 ? "text-[var(--up)]" : "text-[var(--down)]"}>
                  {formatYi(visibleSummary.visibleSum)} 亿
                </strong>
              </span>
              <span className="text-[var(--text-muted)]">
                {visibleSummary.startPeriod} ~ {visibleSummary.endPeriod} ({visibleSummary.count} 根)
              </span>
            </div>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="inline-flex rounded-lg border border-[var(--border)] bg-[var(--bg-subtle)] p-0.5">
            {FREQ_OPTIONS.map((opt) => (
              <button
                key={opt.value}
                onClick={() => setFreq(opt.value)}
                className={`rounded-md px-2.5 py-1 text-xs font-medium transition-colors cursor-pointer ${
                  freq === opt.value
                    ? "bg-[var(--bg-card)] text-[var(--text-primary)] shadow-xs"
                    : "text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>

          <div className="flex items-center gap-1.5 text-xs">
            <button
              onClick={() => setShowMa30((v) => !v)}
              className={`rounded-md border px-2 py-1 font-medium cursor-pointer ${
                showMa30 ? "border-[var(--ma30)] text-[var(--ma30)]" : "border-[var(--border)] text-[var(--text-muted)]"
              }`}
            >
              ● MA30
            </button>
            <button
              onClick={() => setShowMa60((v) => !v)}
              className={`rounded-md border px-2 py-1 font-medium cursor-pointer ${
                showMa60 ? "border-[var(--ma60)] text-[var(--ma60)]" : "border-[var(--border)] text-[var(--text-muted)]"
              }`}
            >
              ● MA60
            </button>
            <button
              onClick={() => setShowMa250((v) => !v)}
              className={`rounded-md border px-2 py-1 font-medium cursor-pointer ${
                showMa250 ? "border-[var(--ma250)] text-[var(--ma250)]" : "border-[var(--border)] text-[var(--text-muted)]"
              }`}
            >
              ● MA250
            </button>
          </div>
        </div>
      </div>

      <div ref={chartRef} className="mt-2 h-[380px] w-full sm:h-[430px]" />

      <p className="mt-2 text-[11px] text-[var(--text-muted)]">
        柱子 = {series.basket_name} 篮子（{series.etf_count} 只 ETF）当期净流入合计（单只净申赎份额 × 当日单位净值）。拖动底部滑块或滚轮缩放可动态重算可见区间累计。
      </p>
    </div>
  );
}
