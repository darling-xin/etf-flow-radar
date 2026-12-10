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

  return (
    <div className="rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-4">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[var(--border)] pb-3">
        <div className="flex flex-wrap items-baseline gap-2.5">
          <h3 className="text-sm font-bold text-[var(--text-primary)]">
            {series.basket_name} 篮子成分拆解
          </h3>
          <span className="text-xs text-[var(--text-muted)]">{series.latest_date ?? "--"}</span>
        </div>
        <div className="num flex flex-wrap items-center gap-3 text-xs">
          <span className="rounded bg-[var(--bg-subtle)] px-2 py-0.5 text-[var(--text-secondary)]">
            {series.etf_count} 只
          </span>
          <span className={`font-bold ${totalFlow >= 0 ? "text-[var(--up)]" : "text-[var(--down)]"}`}>
            {formatYi(totalFlow)} 亿
          </span>
          {pctChg !== null && (
            <span className={`font-semibold ${pctChg >= 0 ? "text-[var(--up)]" : "text-[var(--down)]"}`}>
              {pctChg > 0 ? "+" : ""}{pctChg.toFixed(2)}%
            </span>
          )}
          <span className="text-[var(--text-secondary)]">规模 {totalAum.toFixed(0)} 亿</span>
        </div>
      </div>

      <div className="mt-2 overflow-x-auto">
        <table className="w-full text-left text-xs">
          <thead>
            <tr className="border-b border-[var(--border)] text-[var(--text-muted)]">
              <th className="py-2 pr-2 font-medium">代码</th>
              <th className="py-2 pr-2 font-medium">名称</th>
              <th className="py-2 px-2 text-right font-medium">净流入(亿元)</th>
              <th className="py-2 px-2 text-right font-medium">净申赎(亿份)</th>
              <th className="py-2 pl-2 text-right font-medium">规模(亿元)</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[var(--border)]/50">
            {list.map((item) => {
              const cls = item.net_flow_yi > 0 ? "text-[var(--up)]" : item.net_flow_yi < 0 ? "text-[var(--down)]" : "text-[var(--text-muted)]";
              return (
                <tr key={item.code} className="hover:bg-[var(--bg-subtle)]/60">
                  <td className="num py-2 pr-2 font-mono text-[var(--text-secondary)]">{item.code}</td>
                  <td className="py-2 pr-2 font-medium text-[var(--text-primary)]">
                    {item.name}
                    {item.is_estimated === 1 && (
                      <span className="ml-1.5 rounded bg-[var(--accent-soft)] px-1 py-0.5 text-[10px] text-[var(--accent)]">
                        估
                      </span>
                    )}
                  </td>
                  <td className={`num py-2 px-2 text-right font-semibold ${cls}`}>
                    {formatYi(item.net_flow_yi)}
                  </td>
                  <td className={`num py-2 px-2 text-right ${cls}`}>
                    {formatYi(item.share_change_yi)}
                  </td>
                  <td className="num py-2 pl-2 text-right text-[var(--text-secondary)]">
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
          className="mt-2 inline-flex items-center gap-1 rounded-md border border-[var(--border)] px-3 py-1 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-hover)] cursor-pointer"
        >
          {expanded ? (
            <>
              <ChevronUp className="h-3.5 w-3.5" /> 收起列表
            </>
          ) : (
            <>
              <ChevronDown className="h-3.5 w-3.5" /> 显示全部 {series.breakdown.length} 只
            </>
          )}
        </button>
      )}
    </div>
  );
}
