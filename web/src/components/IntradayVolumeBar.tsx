import { useEffect, useState } from "react";
import { Activity, Flame, RefreshCw } from "lucide-react";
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
      <div className="flex items-center justify-between rounded-xl border border-[var(--border)] bg-[var(--bg-card)] px-4 py-2.5 text-xs text-[var(--text-muted)]">
        <span className="flex items-center gap-1.5">
          <Activity className="h-3.5 w-3.5" /> 盘中头部 ETF 实时放量对照加载中...
        </span>
      </div>
    );
  }

  return (
    <div className="rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-3">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2 text-xs">
          <span
            className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 font-medium ${
              data.is_trading
                ? "bg-[var(--up-soft)] text-[var(--up)]"
                : "bg-[var(--bg-subtle)] text-[var(--text-secondary)]"
            }`}
          >
            <Activity className="h-3 w-3" />
            {data.is_trading ? `盘中交易中 (进度 ${Math.round(data.trading_progress * 100)}%)` : "非交易时段 · 最新收盘成交对照"}
          </span>
          <span className="text-[var(--text-muted)]">
            置顶 `513120`/`159567` 港股创新药 & 宽基龙头（量比 ≥ 1.8x 触发放量提示）
          </span>
        </div>
        <div className="flex items-center gap-2 text-xs text-[var(--text-muted)]">
          <span className="num">{data.updated_at}</span>
          <button
            onClick={() => void load()}
            className="inline-flex items-center gap-1 rounded-md border border-[var(--border)] px-2 py-0.5 hover:bg-[var(--bg-hover)] cursor-pointer"
            title="立即刷新"
          >
            <RefreshCw className={`h-3 w-3 ${loading ? "animate-spin" : ""}`} />
            刷新
          </button>
        </div>
      </div>

      <div className="flex gap-2 overflow-x-auto pb-1">
        {data.items.map((item) => {
          const isUp = item.pct_chg > 0;
          const isDown = item.pct_chg < 0;
          const pctColor = isUp ? "text-[var(--up)]" : isDown ? "text-[var(--down)]" : "text-[var(--text-secondary)]";
          return (
            <button
              key={item.code}
              onClick={() => item.basket_id !== "other" && onSelectBasket(item.basket_id)}
              className={`min-w-[168px] shrink-0 rounded-lg border px-2.5 py-2 text-left transition-colors cursor-pointer ${
                item.featured
                  ? "border-[var(--accent)]/50 bg-[var(--accent-soft)]/50 hover:border-[var(--accent)]"
                  : "border-[var(--border)] bg-[var(--bg-subtle)]/50 hover:bg-[var(--bg-hover)]"
              }`}
            >
              <div className="flex items-center justify-between gap-1">
                <span className="truncate text-xs font-semibold text-[var(--text-primary)]">
                  {item.name}
                </span>
                {item.is_surge && (
                  <span
                    className={`inline-flex shrink-0 items-center gap-0.5 rounded px-1 py-0.5 text-[10px] font-bold text-white ${
                      isDown ? "bg-amber-600" : "bg-[var(--up)]"
                    }`}
                  >
                    <Flame className="h-2.5 w-2.5" />
                    放量
                  </span>
                )}
              </div>
              <div className="mt-1 flex items-baseline justify-between gap-2">
                <span className="num text-xs text-[var(--text-secondary)]">{item.code}</span>
                <span className={`num text-xs font-bold ${pctColor}`}>
                  {item.price.toFixed(3)} ({item.pct_chg > 0 ? "+" : ""}{item.pct_chg.toFixed(2)}%)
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
