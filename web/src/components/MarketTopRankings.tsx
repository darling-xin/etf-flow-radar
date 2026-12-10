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

  const renderCard = (title: string, items: Top12Item[], isInflow: boolean) => {
    const maxAbs = Math.max(0.01, ...items.map((i) => Math.abs(i.net_flow_yi)));
    const flowCls = isInflow ? "text-[var(--up)]" : "text-[var(--down)]";
    const softBg = isInflow ? "var(--up-soft)" : "var(--down-soft)";

    return (
      <div className="sheet p-5">
        <div className="mb-3 flex items-center justify-between border-b border-[var(--border)] pb-3">
          <div className="flex items-center gap-2">
            <span
              className="h-2.5 w-2.5 rounded-full"
              style={{ backgroundColor: isInflow ? "var(--up)" : "var(--down)" }}
            />
            <h3 className={`text-[15px] font-semibold ${flowCls}`}>{title}</h3>
          </div>
          <span className="num text-xs text-[var(--text-muted)]">{activeDate}</span>
        </div>

        <div className="divide-y divide-[var(--border)]">
          {items.length === 0 ? (
            <div className="py-8 text-center text-xs text-[var(--text-muted)]">
              当前分类在该交易日暂无上榜标的
            </div>
          ) : (
            items.map((item, idx) => {
              const rank = idx + 1;
              const barPct = Math.min(100, Math.round((Math.abs(item.net_flow_yi) / maxAbs) * 100));
              const isTop3 = rank <= 3;

              return (
                <div
                  key={item.code}
                  className="flex items-center justify-between gap-3 py-3 transition-colors hover:bg-[var(--bg-subtle)]/40"
                >
                  <div className="flex min-w-0 items-center gap-3">
                    <span
                      className={`num flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-xs font-semibold ${
                        isTop3
                          ? flowCls
                          : "text-[var(--text-muted)]"
                      }`}
                      style={isTop3 ? { backgroundColor: softBg } : undefined}
                    >
                      {rank}
                    </span>
                    <div className="min-w-0">
                      <div className="truncate text-[13px] font-semibold text-[var(--text-primary)]">
                        {item.name}
                      </div>
                      <div className="mt-0.5 flex flex-wrap items-center gap-2 text-[11px] text-[var(--text-muted)]">
                        <span className="num">{item.code}</span>
                        <span
                          className={`rounded-md px-1.5 py-0.5 text-[10px] font-medium ${
                            item.category === "港股创新药"
                              ? "bg-[var(--accent-soft)] text-[var(--accent)]"
                              : "bg-[var(--bg-subtle)] text-[var(--text-secondary)]"
                          }`}
                        >
                          {item.category}
                        </span>
                        <span className="num">规模 {item.aum_yi.toFixed(1)}亿</span>
                      </div>
                    </div>
                  </div>

                  <div className="relative flex min-w-[92px] shrink-0 items-center justify-end overflow-hidden rounded-lg px-2.5 py-1">
                    <span
                      className="absolute inset-y-0 right-0 rounded-lg transition-all"
                      style={{ width: `${barPct}%`, backgroundColor: softBg }}
                    />
                    <span className={`num relative z-10 text-sm font-semibold ${flowCls}`}>
                      {formatYi(item.net_flow_yi)} 亿
                    </span>
                  </div>
                </div>
              );
            })
          )}
        </div>
      </div>
    );
  };

  return (
    <div className="flex flex-col gap-4">
      <div className="sheet flex flex-wrap items-center justify-between gap-3 px-4 py-3">
        <div className="flex flex-wrap items-center gap-1.5">
          <span className="mr-1 text-xs font-medium text-[var(--text-muted)]">交易日</span>
          {data.dates.map((d) => (
            <button
              key={d}
              onClick={() => setSelectedDate(d)}
              className={`num rounded-full px-3 py-1 text-xs font-medium transition-colors cursor-pointer ${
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
              className={`rounded-full px-3 py-1 text-xs font-medium transition-colors cursor-pointer ${
                categoryFilter === cat
                  ? "bg-[var(--accent)] text-white"
                  : "bg-[var(--bg-subtle)] text-[var(--text-secondary)] hover:bg-[var(--bg-hover)]"
              }`}
            >
              {cat}
            </button>
          ))}
        </div>
      </div>

      <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
        {renderCard("全市场 ETF 净流入 TOP 12", filterList(dayData.inflow_top12), true)}
        {renderCard("全市场 ETF 净赎回 TOP 12", filterList(dayData.outflow_top12), false)}
      </div>
    </div>
  );
}
