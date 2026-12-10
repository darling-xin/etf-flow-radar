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
    <div className="sheet p-5">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="text-base font-semibold text-[var(--text-primary)]">
            {matrix.basket_name} ETF 份额追踪矩阵
          </h3>
          <p className="mt-0.5 text-xs text-[var(--text-muted)]">
            上排期末份额（亿份），下排期内净申赎（亿份）：
            <span className="font-semibold text-[var(--up)]">红=净申购</span> /{" "}
            <span className="font-semibold text-[var(--down)]">绿=净赎回</span>
            ，悬停格子可看变化率。
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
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

          {rows.length > 12 && (
            <button
              onClick={() => setShowAllRows((v) => !v)}
              className="rounded-full bg-[var(--bg-subtle)] px-3 py-1.5 text-xs font-medium text-[var(--text-secondary)] transition-colors hover:bg-[var(--bg-hover)] cursor-pointer"
            >
              {showAllRows ? "仅看近12期" : "展开近60期"}
            </button>
          )}

          <button
            onClick={() => exportShareMatrixExcel(matrix, freq)}
            className="inline-flex items-center gap-1.5 rounded-full bg-[var(--bg-subtle)] px-3 py-1.5 text-xs font-medium text-[var(--text-primary)] transition-colors hover:bg-[var(--bg-hover)] cursor-pointer"
          >
            <Download className="h-3.5 w-3.5" />
            导出 Excel
          </button>
        </div>
      </div>

      <div className="overflow-x-auto rounded-xl border border-[var(--border)]">
        <table className="w-full border-collapse text-xs">
          <thead>
            <tr className="border-b border-[var(--border)] bg-[var(--bg-subtle)] text-[var(--text-secondary)]">
              <th className="sticky left-0 z-10 bg-[var(--bg-subtle)] px-3 py-2.5 text-left font-semibold whitespace-nowrap">
                日期
              </th>
              {matrix.etfs.map((e) => (
                <th key={e.code} className="min-w-[88px] px-2.5 py-2 text-center font-medium leading-tight">
                  <div className="max-w-[96px] truncate" title={e.name}>
                    {e.name}
                  </div>
                  <div className="num text-[10px] text-[var(--text-muted)]">{e.code}</div>
                </th>
              ))}
              <th className="sticky right-0 z-10 border-l border-[var(--border)] bg-[var(--bg-subtle)] px-3 py-2 text-right font-semibold whitespace-nowrap">
                合计 ({matrix.etf_count})
                <div className="text-[10px] font-normal text-[var(--text-muted)]">亿份</div>
              </th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[var(--border)]">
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
                    chgVal > 0
                      ? "text-[var(--up)]"
                      : chgVal < 0
                        ? "text-[var(--down)]"
                        : "text-[var(--text-muted)]";
                  const tip =
                    pct !== null
                      ? `${e.name}(${e.code}) ${row.period}\n期末份额: ${endShares?.toFixed(2) ?? "--"} 亿份\n净申赎: ${formatYi(chg)} 亿份\n申赎/期初变化率: ${pct > 0 ? "+" : ""}${pct.toFixed(2)}%`
                      : `${e.name}(${e.code})`;

                  return (
                    <td key={e.code} title={tip} className="num px-2.5 py-2 text-center leading-tight whitespace-nowrap">
                      <div className="text-[var(--text-primary)]">{endShares !== null ? endShares.toFixed(1) : "--"}</div>
                      <div className={`text-[11px] font-semibold ${chgCls}`}>
                        {chg === null ? "--" : Math.abs(chg) < 0.05 ? "不变" : formatYi(chg)}
                      </div>
                    </td>
                  );
                })}
                <td
                  className={`num sticky right-0 z-10 border-l border-[var(--border)] px-3 py-2 text-right font-semibold whitespace-nowrap ${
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

      <p className="mt-2.5 text-[11px] leading-relaxed text-[var(--text-muted)]">
        口径：份额来自上交所/深交所官网每日披露，单位为亿份（已自动清洗 1拆2/合并 折算）。周/月/季/年为期内每日净份额变化累计，最右列为全部 {matrix.etf_count} 只 ETF 净申赎份额合计。
      </p>
    </div>
  );
}
