import { useState } from "react";
import { ChevronDown, ChevronUp, Download, Star } from "lucide-react";
import type { CrossBasketData, PeriodFreq } from "../types/data";
import { exportCrossBasketExcel } from "../utils/excel";
import { formatYi } from "../utils/series";

interface Props {
  data: CrossBasketData;
}

const FREQS: Array<{ value: PeriodFreq; label: string }> = [
  { value: "D", label: "日" },
  { value: "W", label: "周" },
  { value: "M", label: "月" },
  { value: "Q", label: "季" },
  { value: "Y", label: "年" },
];

export function CrossBasketTable({ data }: Props) {
  const [freq, setFreq] = useState<PeriodFreq>("D");
  const [expanded, setExpanded] = useState(false);

  const rows = data.periods[freq] || [];
  const visibleRows = expanded ? rows.slice(0, 60) : rows.slice(0, 12);

  return (
    <div className="rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-4">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <div>
          <h3 className="text-base font-bold text-[var(--text-primary)]">
            跨篮子资金净流入汇总表（亿元）
          </h3>
          <p className="text-xs text-[var(--text-muted)]">
            港股创新药置顶对照，右侧「7宽基合计」严格对应 7 大宽基，不混入行业/跨境。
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
              onClick={() => setExpanded((v) => !v)}
              className="inline-flex items-center gap-1 rounded-lg border border-[var(--border)] px-2.5 py-1 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-hover)] cursor-pointer"
            >
              {expanded ? <ChevronUp className="h-3.5 w-3.5" /> : <ChevronDown className="h-3.5 w-3.5" />}
              {expanded ? "收起" : "展开"}
            </button>
          )}

          <button
            onClick={() => exportCrossBasketExcel(data, freq)}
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
              <th className="sticky left-0 z-10 bg-[var(--bg-subtle)] px-3 py-2.5 text-left font-semibold whitespace-nowrap">
                日期
              </th>
              {data.columns.map((col) => (
                <th
                  key={col.id}
                  className={`px-3 py-2.5 text-right font-semibold whitespace-nowrap ${
                    col.featured ? "bg-[var(--accent-soft)] text-[var(--accent)]" : ""
                  }`}
                >
                  <span className="inline-flex items-center gap-1">
                    {col.featured && <Star className="h-3 w-3 fill-[var(--accent)]" />}
                    {col.name}
                  </span>
                </th>
              ))}
              <th className="sticky right-0 z-10 border-l border-[var(--border)] bg-[var(--bg-subtle)] px-3 py-2.5 text-right font-bold whitespace-nowrap">
                7宽基合计
              </th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[var(--border)]/60">
            {visibleRows.map((row) => (
              <tr key={row.period} className="hover:bg-[var(--bg-subtle)]/50">
                <td className="num sticky left-0 z-10 bg-[var(--bg-card)] px-3 py-2 font-medium text-[var(--text-secondary)] whitespace-nowrap">
                  {row.period}
                  {freq === "W" ? " 周" : ""}
                </td>
                {data.columns.map((col) => {
                  const val = row.values[col.id] ?? 0;
                  const cls = val > 0 ? "text-[var(--up)]" : val < 0 ? "text-[var(--down)]" : "text-[var(--text-muted)]";
                  return (
                    <td
                      key={col.id}
                      className={`num px-3 py-2 text-right font-medium whitespace-nowrap ${cls} ${
                        col.featured ? "bg-[var(--accent-soft)]/30" : ""
                      }`}
                    >
                      {formatYi(val)}
                    </td>
                  );
                })}
                <td
                  className={`num sticky right-0 z-10 border-l border-[var(--border)] px-3 py-2 text-right font-bold whitespace-nowrap ${
                    row.broad_total > 0
                      ? "bg-[var(--up-soft)] text-[var(--up)]"
                      : row.broad_total < 0
                        ? "bg-[var(--down-soft)] text-[var(--down)]"
                        : "bg-[var(--bg-card)] text-[var(--text-muted)]"
                  }`}
                >
                  {formatYi(row.broad_total)}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
