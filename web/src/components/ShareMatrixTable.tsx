import { useState } from "react";
import { Download } from "lucide-react";
import type { BasketMatrixData, PeriodFreq } from "../types/data";
import { exportShareMatrixExcel } from "../utils/excel";
import { formatYi } from "../utils/series";

interface Props {
  matrix: BasketMatrixData;
}

const FREQS: Array<{ value: PeriodFreq; label: string }> = [
  { value: "D", label: "日" },
  { value: "W", label: "周" },
  { value: "M", label: "月" },
  { value: "Q", label: "季" },
  { value: "Y", label: "年" },
];

export function ShareMatrixTable({ matrix }: Props) {
  const [freq, setFreq] = useState<PeriodFreq>("D");
  const [showAllRows, setShowAllRows] = useState(false);

  const rows = matrix.periods[freq] || [];
  const visibleRows = showAllRows ? rows.slice(0, 60) : rows.slice(0, 12);

  return (
    <div className="rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-4">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <div>
          <h3 className="text-base font-bold text-[var(--text-primary)]">
            {matrix.basket_name} ETF 份额追踪
          </h3>
          <p className="mt-0.5 text-xs text-[var(--text-muted)]">
            每格上排是期末份额（亿份），下排是期内净申赎（亿份）：
            <span className="font-semibold text-[var(--up)]">红=申购</span> /{" "}
            <span className="font-semibold text-[var(--down)]">绿=赎回</span>
            。悬停格子可看「申赎 / 期初份额」变化率。
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="inline-flex rounded-lg border border-[var(--border)] bg-[var(--bg-subtle)] p-0.5">
            {FREQS.map((f) => (
              <button
                key={f.value}
                onClick={() => setFreq(f.value)}
                className={`rounded-md px-2.5 py-1 text-xs font-medium cursor-pointer ${
                  freq === f.value
                    ? "bg-[var(--bg-card)] text-[var(--text-primary)] shadow-xs"
                    : "text-[var(--text-secondary)]"
                }`}
              >
                {f.label}
              </button>
            ))}
          </div>

          {rows.length > 12 && (
            <button
              onClick={() => setShowAllRows((v) => !v)}
              className="rounded-lg border border-[var(--border)] px-2.5 py-1 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-hover)] cursor-pointer"
            >
              {showAllRows ? "仅看近12期" : `展开近60期`}
            </button>
          )}

          <button
            onClick={() => exportShareMatrixExcel(matrix, freq)}
            className="inline-flex items-center gap-1 rounded-lg border border-[var(--border)] bg-[var(--bg-subtle)] px-2.5 py-1 text-xs font-medium text-[var(--text-primary)] hover:bg-[var(--bg-hover)] cursor-pointer"
          >
            <Download className="h-3.5 w-3.5" />
            下载 Excel
          </button>
        </div>
      </div>

      <div className="overflow-x-auto rounded-lg border border-[var(--border)]">
        <table className="w-full border-collapse text-xs">
          <thead>
            <tr className="border-b border-[var(--border)] bg-[var(--bg-subtle)] text-[var(--text-secondary)]">
              <th className="sticky left-0 z-10 bg-[var(--bg-subtle)] px-3 py-2 text-left font-semibold whitespace-nowrap">
                日期
              </th>
              {matrix.etfs.map((e) => (
                <th key={e.code} className="min-w-[88px] px-2.5 py-2 text-center font-medium leading-tight">
                  <div className="truncate max-w-[96px]" title={e.name}>
                    {e.name}
                  </div>
                  <div className="num text-[10px] text-[var(--text-muted)]">{e.code}</div>
                </th>
              ))}
              <th className="sticky right-0 z-10 border-l border-[var(--border)] bg-[var(--bg-subtle)] px-3 py-2 text-right font-bold whitespace-nowrap">
                合计 {matrix.etf_count} 只
                <div className="text-[10px] font-normal text-[var(--text-muted)]">亿份</div>
              </th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[var(--border)]/60">
            {visibleRows.map((row) => (
              <tr key={row.period} className="hover:bg-[var(--bg-subtle)]/40">
                <td className="num sticky left-0 z-10 bg-[var(--bg-card)] px-3 py-2 font-medium text-[var(--text-secondary)] whitespace-nowrap">
                  {row.period}
                </td>
                {matrix.etfs.map((e) => {
                  const cell = row.cells[e.code];
                  if (!cell) {
                    return (
                      <td key={e.code} className="px-2.5 py-2 text-center text-[var(--text-muted)]">
                        --
                      </td>
                    );
                  }
                  const [endShares, chg, pct] = cell;
                  const chgVal = chg ?? 0;
                  const chgCls =
                    chgVal > 0 ? "text-[var(--up)]" : chgVal < 0 ? "text-[var(--down)]" : "text-[var(--text-muted)]";
                  const tip =
                    pct !== null
                      ? `${e.name}(${e.code}) ${row.period}\n期末份额: ${endShares?.toFixed(2) ?? "--"} 亿份\n净申赎: ${formatYi(chg)} 亿份\n申赎/期初变化率: ${pct > 0 ? "+" : ""}${pct.toFixed(2)}%`
                      : `${e.name}(${e.code})`;

                  return (
                    <td key={e.code} title={tip} className="num px-2.5 py-1.5 text-center leading-tight whitespace-nowrap">
                      <div className="text-[var(--text-primary)]">{endShares !== null ? endShares.toFixed(1) : "--"}</div>
                      <div className={`text-[11px] font-semibold ${chgCls}`}>
                        {chg === null ? "--" : Math.abs(chg) < 0.05 ? "不变" : formatYi(chg)}
                      </div>
                    </td>
                  );
                })}
                <td
                  className={`num sticky right-0 z-10 border-l border-[var(--border)] px-3 py-2 text-right font-bold whitespace-nowrap ${
                    row.total_change_yi > 0
                      ? "bg-[var(--up-soft)] text-[var(--up)]"
                      : row.total_change_yi < 0
                        ? "bg-[var(--down-soft)] text-[var(--down)]"
                        : "bg-[var(--bg-card)] text-[var(--text-muted)]"
                  }`}
                >
                  {formatYi(row.total_change_yi)}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <p className="mt-2 text-[11px] leading-relaxed text-[var(--text-muted)]">
        口径：份额来自上交所/深交所官网每日披露，单位为亿份；正数为净申购，负数为净赎回（已自动清洗 1拆2/合并 份额折算）。周/月/季/年 = 期内每日净份额变化合计（单只 ETF 份额可跨时间累加），期末份额取期末那天；最右列是全部 {matrix.etf_count} 只 ETF 的净申赎份额合计（亿份），不代表折算后的净流入金额。
      </p>
    </div>
  );
}
