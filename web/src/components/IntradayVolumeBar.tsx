import { useEffect, useState } from "react";
import { RefreshCw } from "lucide-react";
import type { IntradayResponse } from "../types/data";

interface Props {
  onSelectBasket: (basketId: string) => void;
}

export function IntradayVolumeBar({ onSelectBasket }: Props) {
  const [data, setData] = useState<IntradayResponse | null>(null);
  const [loading, setLoading] = useState(false);

  const load = async () => {
    setLoading(true);
    try {
      const resp = await fetch("/api/intraday");
      if (resp.ok) {
        const json = (await resp.json()) as IntradayResponse;
        setData(json);
      }
    } catch {
      // ignore transient network errors
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void load();
    const timer = window.setInterval(() => {
      if (data?.is_trading) {
        void load();
      }
    }, 20000);
    return () => window.clearInterval(timer);
  }, [data?.is_trading]);

  if (!data || !data.items.length) {
    return (
      <div className="sheet flex items-center justify-between px-4 py-3 text-xs text-[var(--text-muted)]">
        <span className="flex items-center gap-2">
          <span className="h-2 w-2 rounded-full bg-[var(--accent)]/60" />
          盘中放量追踪加载中...
        </span>
      </div>
    );
  }

  return (
    <div className="sheet px-4 py-3">
      <div className="mb-2.5 flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2.5 text-xs">
          <span
            className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 font-medium ${
              data.is_trading
                ? "bg-[var(--down-soft)] text-[var(--down)]"
                : "bg-[var(--bg-subtle)] text-[var(--text-secondary)]"
            }`}
          >
            <span
              className={`h-1.5 w-1.5 rounded-full ${
                data.is_trading ? "bg-[var(--down)]" : "bg-[var(--text-muted)]"
              }`}
            />
            {data.is_trading
              ? `盘中交易中 ${Math.round(data.trading_progress * 100)}%`
              : "收盘成交对照"}
          </span>
          <span className="hidden text-[var(--text-muted)] sm:inline">
            盘中放量追踪（量比 ≥ 1.8x 提示异动）
          </span>
        </div>

        <div className="flex items-center gap-2 text-xs text-[var(--text-muted)]">
          <span className="num">{data.updated_at}</span>
          <button
            onClick={() => void load()}
            className="inline-flex items-center gap-1 rounded-full bg-[var(--bg-subtle)] px-2.5 py-1 text-[var(--text-secondary)] transition-colors hover:bg-[var(--bg-hover)] cursor-pointer"
            title="立即刷新"
          >
            <RefreshCw className={`h-3 w-3 ${loading ? "animate-spin" : ""}`} />
            刷新
          </button>
        </div>
      </div>

      <div className="flex gap-2.5 overflow-x-auto pb-0.5">
        {data.items.map((item) => {
          const isUp = item.pct_chg > 0;
          const isDown = item.pct_chg < 0;
          const pctColor = isUp
            ? "text-[var(--up)]"
            : isDown
              ? "text-[var(--down)]"
              : "text-[var(--text-secondary)]";
          return (
            <button
              key={item.code}
              onClick={() => item.basket_id !== "other" && onSelectBasket(item.basket_id)}
              className={`min-w-[172px] shrink-0 rounded-xl px-3 py-2.5 text-left transition-colors cursor-pointer ${
                item.featured
                  ? "bg-[var(--accent-soft)] hover:bg-[var(--accent-soft)]/80"
                  : "bg-[var(--bg-subtle)] hover:bg-[var(--bg-hover)]"
              }`}
            >
              <div className="flex items-center justify-between gap-1.5">
                <span className="truncate text-xs font-semibold text-[var(--text-primary)]">
                  {item.name}
                </span>
                {item.is_surge && (
                  <span className="shrink-0 rounded-md bg-[var(--up-soft)] px-1.5 py-0.5 text-[10px] font-semibold text-[var(--up)]">
                    放量
                  </span>
                )}
              </div>
              <div className="mt-1 flex items-baseline justify-between gap-2">
                <span className="num text-[11px] text-[var(--text-muted)]">{item.code}</span>
                <span className={`num text-xs font-semibold ${pctColor}`}>
                  {item.price.toFixed(3)} ({item.pct_chg > 0 ? "+" : ""}
                  {item.pct_chg.toFixed(2)}%)
                </span>
              </div>
              <div className="mt-1 flex items-center justify-between text-[11px] text-[var(--text-muted)]">
                <span className="num">额 {item.amount_yi.toFixed(1)}亿</span>
                <span className={`num font-medium ${item.is_surge ? "text-[var(--up)]" : ""}`}>
                  量比 {item.volume_ratio !== null ? `${item.volume_ratio.toFixed(2)}x` : "--"}
                </span>
              </div>
            </button>
          );
        })}
      </div>
    </div>
  );
}
