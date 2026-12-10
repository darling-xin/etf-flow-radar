import { useState } from "react";
import { ChevronDown, ChevronUp } from "lucide-react";
import type { BasketSeriesData } from "../types/data";
import { formatYi } from "../utils/series";

interface Props {
  series: BasketSeriesData;
}

export function BasketBreakdownCard({ series }: Props) {
  const [expanded, setExpanded] = useState(false);
  const latestRec = series.records[series.records.length - 1];
  const totalFlow = latestRec ? latestRec[6] : 0;
  const totalAum = latestRec ? latestRec[7] : 0;
  const pctChg = latestRec ? latestRec[5] : null;

  const list = expanded ? series.breakdown : series.breakdown.slice(0, 6);
  const maxAbsFlow = Math.max(0.01, ...series.breakdown.map((b) => Math.abs(b.net_flow_yi)));

  return (
    <div className="sheet p-5">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[var(--border)] pb-3.5">
        <div className="flex flex-wrap items-baseline gap-2.5">
          <h3 className="text-[15px] font-semibold text-[var(--text-primary)]">
            {series.basket_name}成分拆解
          </h3>
          <span className="rounded-full bg-[var(--bg-subtle)] px-2.5 py-0.5 text-xs font-medium text-[var(--text-secondary)]">
            {series.etf_count} 只
          </span>
          <span className="num text-xs text-[var(--text-muted)]">{series.latest_date ?? "--"}</span>
        </div>

        <div className="num flex flex-wrap items-center gap-3 text-xs">
          <span className={`font-semibold ${totalFlow >= 0 ? "text-[var(--up)]" : "text-[var(--down)]"}`}>
            {formatYi(totalFlow)} 亿
          </span>
          {pctChg !== null && (
            <span className={`font-medium ${pctChg >= 0 ? "text-[var(--up)]" : "text-[var(--down)]"}`}>
              {pctChg > 0 ? "+" : ""}
              {pctChg.toFixed(2)}%
            </span>
          )}
          <span className="text-[var(--text-muted)]">总规模 {totalAum.toFixed(0)} 亿</span>
        </div>
      </div>

      <div className="mt-2 overflow-x-auto">
        <table className="w-full text-left text-[13px]">
          <thead>
            <tr className="border-b border-[var(--border)] text-xs text-[var(--text-muted)]">
              <th className="py-2.5 pr-3 font-medium">代码</th>
              <th className="py-2.5 pr-3 font-medium">ETF 名称</th>
              <th className="py-2.5 px-3 text-right font-medium">净流入(亿)</th>
              <th className="py-2.5 px-3 text-right font-medium">净申赎(亿份)</th>
              <th className="py-2.5 pl-3 text-right font-medium">规模(亿)</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[var(--border)]">
            {list.map((item) => {
              const isPos = item.net_flow_yi > 0;
              const isNeg = item.net_flow_yi < 0;
              const cls = isPos
                ? "text-[var(--up)]"
                : isNeg
                  ? "text-[var(--down)]"
                  : "text-[var(--text-muted)]";
              const barPct = Math.min(100, Math.round((Math.abs(item.net_flow_yi) / maxAbsFlow) * 100));
              const barBg = isPos ? "var(--up-soft)" : isNeg ? "var(--down-soft)" : "transparent";

              return (
                <tr key={item.code} className="transition-colors hover:bg-[var(--bg-subtle)]/50">
                  <td className="num py-2.5 pr-3 text-xs text-[var(--text-muted)]">{item.code}</td>
                  <td className="py-2.5 pr-3 font-medium text-[var(--text-primary)]">
                    <span>{item.name}</span>
                    {item.is_estimated === 1 && (
                      <span className="ml-1.5 rounded bg-[var(--accent-soft)] px-1.5 py-0.5 text-[10px] font-medium text-[var(--accent)]">
                        估
                      </span>
                    )}
                  </td>
                  <td className={`num py-2.5 px-3 text-right font-semibold ${cls}`}>
                    <div className="relative inline-flex min-w-[78px] items-center justify-end overflow-hidden rounded-md px-2 py-0.5">
                      <span
                        className="absolute inset-y-0 right-0 rounded-md transition-all"
                        style={{ width: `${barPct}%`, backgroundColor: barBg }}
                      />
                      <span className="relative z-10">{formatYi(item.net_flow_yi)}</span>
                    </div>
                  </td>
                  <td className={`num py-2.5 px-3 text-right ${cls}`}>
                    {formatYi(item.share_change_yi)}
                  </td>
                  <td className="num py-2.5 pl-3 text-right text-[var(--text-secondary)]">
                    {item.aum_yi.toFixed(2)}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      {series.breakdown.length > 6 && (
        <button
          onClick={() => setExpanded((v) => !v)}
          className="mt-3 inline-flex items-center gap-1 rounded-full bg-[var(--bg-subtle)] px-3.5 py-1.5 text-xs font-medium text-[var(--text-secondary)] transition-colors hover:bg-[var(--bg-hover)] cursor-pointer"
        >
          {expanded ? (
            <>
              <ChevronUp className="h-3.5 w-3.5" /> 收起列表
            </>
          ) : (
            <>
              <ChevronDown className="h-3.5 w-3.5" /> 查看全部 {series.breakdown.length} 只
            </>
          )}
        </button>
      )}
    </div>
  );
}
