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

    const upColor = isDark ? "#f0605b" : "#df4843";
    const downColor = isDark ? "#24b982" : "#169a6b";
    const gridLine = isDark ? "#222c3c" : "#edf2f7";
    const labelColor = isDark ? "#9fb0c5" : "#66768a";
    const ma30Color = isDark ? "#f5a44d" : "#e58a2b";
    const ma60Color = isDark ? "#4aa3f5" : "#1b78d0";
    const ma250Color = isDark ? "#9d92eb" : "#7c6fd6";

    const periods = candles.map((c) => c.period);
    const klineValues = candles.map((c) => [c.open ?? c.close, c.close, c.low ?? c.close, c.high ?? c.close]);
    const defaultCount = freq === "D" ? 90 : freq === "W" ? 78 : 60;
    const startPct =
      candles.length > defaultCount
        ? Math.max(0, ((candles.length - defaultCount) / candles.length) * 100)
        : 0;

    const option: echarts.EChartsOption = {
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
          const idx = list[0].dataIndex as number;
          const c = candles[idx];
          if (!c) return "";
          const pctStr = c.pct_chg !== null ? `${c.pct_chg > 0 ? "+" : ""}${c.pct_chg.toFixed(2)}%` : "--";
          const pctCls = (c.pct_chg ?? 0) >= 0 ? upColor : downColor;
          const flowCls = c.net_flow_yi >= 0 ? upColor : downColor;
          return `
            <div style="font-variant-numeric: tabular-nums; line-height:1.55;">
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
          fillerColor: isDark ? "rgba(74,163,245,0.16)" : "rgba(27,120,208,0.10)",
          handleStyle: { color: isDark ? "#4aa3f5" : "#1b78d0" },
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
          lineStyle: { width: 1.4, color: ma30Color, opacity: showMa30 ? 0.92 : 0 },
          data: showMa30 ? candles.map((c) => c.ma30) : [],
        },
        {
          name: "MA60",
          type: "line",
          smooth: false,
          symbol: "none",
          lineStyle: { width: 1.4, color: ma60Color, opacity: showMa60 ? 0.92 : 0 },
          data: showMa60 ? candles.map((c) => c.ma60) : [],
        },
        {
          name: "MA250",
          type: "line",
          smooth: false,
          symbol: "none",
          lineStyle: { width: 1.4, color: ma250Color, opacity: showMa250 ? 0.92 : 0 },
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
      const opt = chart.getOption() as {
        dataZoom?: Array<{ startValue?: number; endValue?: number; start?: number; end?: number }>;
      };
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
    <div className="sheet p-5 sm:p-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <div className="flex flex-wrap items-baseline gap-2.5">
            <h2 className="text-base font-semibold text-[var(--text-primary)] sm:text-lg">
              {series.basket_name}资金流向
            </h2>
            <span className="text-xs text-[var(--text-muted)]">
              {series.benchmark_name} ({series.benchmark_code})
            </span>
          </div>

          {visibleSummary && (
            <div className="mt-2 flex flex-wrap items-baseline gap-x-6 gap-y-1">
              <div className="flex items-baseline gap-2">
                <span
                  className={`num text-3xl font-semibold tracking-tight ${
                    visibleSummary.latestFlow >= 0 ? "text-[var(--up)]" : "text-[var(--down)]"
                  }`}
                >
                  {formatYi(visibleSummary.latestFlow)} 亿
                </span>
                <span className="text-xs text-[var(--text-muted)]">
                  {freq === "D" ? "当期" : "本期"} ({visibleSummary.latestPeriod})
                  {visibleSummary.latestIsEst ? (
                    <em className="ml-1 not-italic text-[var(--accent)]">含估算</em>
                  ) : null}
                </span>
              </div>

              <div className="num flex items-baseline gap-1.5 text-sm">
                <span className="text-xs text-[var(--text-muted)]">可见区间累计</span>
                <span
                  className={`font-semibold ${
                    visibleSummary.visibleSum >= 0 ? "text-[var(--up)]" : "text-[var(--down)]"
                  }`}
                >
                  {formatYi(visibleSummary.visibleSum)} 亿
                </span>
                <span className="text-xs text-[var(--text-muted)]">
                  ({visibleSummary.startPeriod} ~ {visibleSummary.endPeriod})
                </span>
              </div>
            </div>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <div className="flex items-center gap-3 text-xs">
            <button
              onClick={() => setShowMa30((v) => !v)}
              className={`inline-flex items-center gap-1.5 font-medium transition-opacity cursor-pointer ${
                showMa30 ? "text-[var(--text-primary)]" : "text-[var(--text-muted)] opacity-50"
              }`}
            >
              <span className="h-2 w-2 rounded-full bg-[var(--ma30)]" />
              MA30
            </button>
            <button
              onClick={() => setShowMa60((v) => !v)}
              className={`inline-flex items-center gap-1.5 font-medium transition-opacity cursor-pointer ${
                showMa60 ? "text-[var(--text-primary)]" : "text-[var(--text-muted)] opacity-50"
              }`}
            >
              <span className="h-2 w-2 rounded-full bg-[var(--ma60)]" />
              MA60
            </button>
            <button
              onClick={() => setShowMa250((v) => !v)}
              className={`inline-flex items-center gap-1.5 font-medium transition-opacity cursor-pointer ${
                showMa250 ? "text-[var(--text-primary)]" : "text-[var(--text-muted)] opacity-50"
              }`}
            >
              <span className="h-2 w-2 rounded-full bg-[var(--ma250)]" />
              MA250
            </button>
          </div>

          <div className="inline-flex rounded-lg bg-[var(--bg-subtle)] p-1">
            {FREQ_OPTIONS.map((opt) => (
              <button
                key={opt.value}
                onClick={() => setFreq(opt.value)}
                className={`rounded-md px-2.5 py-1 text-xs transition-all cursor-pointer ${
                  freq === opt.value
                    ? "bg-[var(--bg-card)] font-semibold text-[var(--accent)] shadow-xs"
                    : "font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>
      </div>

      <div ref={chartRef} className="mt-3 h-[380px] w-full sm:h-[430px]" />

      <p className="mt-2 text-[11px] text-[var(--text-muted)]">
        净流入 = {series.basket_name} 篮子（{series.etf_count} 只 ETF）当期净申赎份额 × 单位净值，拖动滑块可动态重算区间累计。
      </p>
    </div>
  );
}
