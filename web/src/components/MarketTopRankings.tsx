import { useState } from "react";
import type { Top12Data, Top12Item } from "../types/data";
import { formatYi } from "../utils/series";

interface Props {
  data: Top12Data;
}

const CATEGORIES = ["全部", "港股创新药", "宽基", "行业主题", "债券", "跨境", "商品"];

export function MarketTopRankings({ data }: Props) {
  const [selectedDate, setSelectedDate] = useState<string>(data.dates[0] ?? "");
  const [categoryFilter, setCategoryFilter] = useState<string>("全部");

  const activeDate = data.by_date[selectedDate] ? selectedDate : data.dates[0] ?? "";
  const dayData = data.by_date[activeDate] || { inflow_top12: [], outflow_top12: [] };

  const filterList = (list: Top12Item[]) =>
    categoryFilter === "全部" ? list : list.filter((i) => i.category === categoryFilter);

  const renderCard = (title: string, items: Top12Item[], isInflow: boolean) => (
    <div className="rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-4">
      <div className="mb-3 flex items-center justify-between">
        <h3 className={`text-sm font-bold ${isInflow ? "text-[var(--up)]" : "text-[var(--down)]"}`}>
          {title}
        </h3>
        <span className="num text-xs text-[var(--text-muted)]">{activeDate}</span>
      </div>
      <div className="overflow-x-auto">
        <table className="w-full text-left text-xs">
          <thead>
            <tr className="border-b border-[var(--border)] text-[var(--text-muted)]">
              <th className="py-2 pr-2 font-medium">代码</th>
              <th className="py-2 pr-2 font-medium">名称</th>
              <th className="py-2 px-2 text-right font-medium">净流入(亿元)</th>
              <th className="py-2 pl-2 text-right font-medium">规模(亿元)</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[var(--border)]/50">
            {items.length === 0 ? (
              <tr>
                <td colSpan={4} className="py-6 text-center text-[var(--text-muted)]">
                  当前分类在该交易日暂无上榜标的
                </td>
              </tr>
            ) : (
              items.map((item) => (
                <tr key={item.code} className="hover:bg-[var(--bg-subtle)]/50">
                  <td className="num py-2 pr-2 font-mono text-[var(--text-secondary)]">{item.code}</td>
                  <td className="py-2 pr-2">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span className="font-medium text-[var(--text-primary)]">{item.name}</span>
                      <span
                        className={`rounded px-1.5 py-0.5 text-[10px] font-medium ${
                          item.category === "港股创新药"
                            ? "bg-[var(--accent-soft)] text-[var(--accent)]"
                            : "bg-[var(--bg-subtle)] text-[var(--text-secondary)]"
                        }`}
                      >
                        {item.category}
                      </span>
                    </div>
                  </td>
                  <td
                    className={`num py-2 px-2 text-right font-bold ${
                      isInflow ? "text-[var(--up)]" : "text-[var(--down)]"
                    }`}
                  >
                    {formatYi(item.net_flow_yi)}
                  </td>
                  <td className="num py-2 pl-2 text-right text-[var(--text-secondary)]">
                    {item.aum_yi.toFixed(1)}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </div>
  );

  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-3">
        <div className="flex flex-wrap items-center gap-1.5">
          <span className="mr-1 text-xs font-semibold text-[var(--text-muted)]">交易日：</span>
          {data.dates.map((d) => (
            <button
              key={d}
              onClick={() => setSelectedDate(d)}
              className={`num rounded-md px-2.5 py-1 text-xs font-medium cursor-pointer ${
                activeDate === d
                  ? "bg-[var(--text-primary)] text-[var(--bg-card)]"
                  : "bg-[var(--bg-subtle)] text-[var(--text-secondary)] hover:bg-[var(--bg-hover)]"
              }`}
            >
              {d}
            </button>
          ))}
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          {CATEGORIES.map((cat) => (
            <button
              key={cat}
              onClick={() => setCategoryFilter(cat)}
              className={`rounded-md px-2 py-1 text-xs font-medium cursor-pointer ${
                categoryFilter === cat
                  ? "bg-[var(--accent)] text-white"
                  : "border border-[var(--border)] text-[var(--text-secondary)] hover:bg-[var(--bg-hover)]"
              }`}
            >
              {cat}
            </button>
          ))}
        </div>
      </div>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        {renderCard("全市场 ETF 净流入 TOP 12", filterList(dayData.inflow_top12), true)}
        {renderCard("全市场 ETF 净赎回 TOP 12", filterList(dayData.outflow_top12), false)}
      </div>
    </div>
  );
}
