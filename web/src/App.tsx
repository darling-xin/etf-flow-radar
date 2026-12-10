import { useEffect, useState } from "react";
import { ArrowLeftRight, BarChart3, Layers, Moon, Sun, Trophy } from "lucide-react";
import { BasketBreakdownCard } from "./components/BasketBreakdownCard";
import { BasketTabs } from "./components/BasketTabs";
import { CrossBasketTable } from "./components/CrossBasketTable";
import { IndexFlowChart } from "./components/IndexFlowChart";
import { IntradayVolumeBar } from "./components/IntradayVolumeBar";
import { MarketTopRankings } from "./components/MarketTopRankings";
import { ShareMatrixTable } from "./components/ShareMatrixTable";
import { StockConnectPanel } from "./components/StockConnectPanel";
import type {
  BasketMatrixData,
  BasketSeriesData,
  CrossBasketData,
  ManifestData,
  StockConnectData,
  Top12Data,
} from "./types/data";

type MainView = "dashboard" | "stock_connect" | "tables" | "top12";

export function App() {
  const [isDark, setIsDark] = useState<boolean>(() => localStorage.getItem("efr_theme") === "dark");
  const [view, setView] = useState<MainView>("dashboard");

  const [manifest, setManifest] = useState<ManifestData | null>(null);
  const [selectedBasketId, setSelectedBasketId] = useState<string>("hk_biopharma");
  const [seriesMap, setSeriesMap] = useState<Record<string, BasketSeriesData>>({});
  const [matrixMap, setMatrixMap] = useState<Record<string, BasketMatrixData>>({});
  const [crossBasket, setCrossBasket] = useState<CrossBasketData | null>(null);
  const [top12, setTop12] = useState<Top12Data | null>(null);
  const [stockConnect, setStockConnect] = useState<StockConnectData | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    document.documentElement.classList.toggle("dark", isDark);
    localStorage.setItem("efr_theme", isDark ? "dark" : "light");
  }, [isDark]);

  // Initial load of manifest + core overview datasets
  useEffect(() => {
    let cancelled = false;
    async function boot() {
      try {
        const mRes = await fetch("/data/manifest.json");
        if (!mRes.ok) throw new Error("无法加载 /data/manifest.json");
        const mJson = (await mRes.json()) as ManifestData;
        if (cancelled) return;
        setManifest(mJson);
        setSelectedBasketId(mJson.default_basket_id || "hk_biopharma");

        const [cbRes, tRes, scRes] = await Promise.all([
          fetch("/data/cross_basket.json"),
          fetch("/data/top12.json"),
          fetch("/data/stock_connect.json"),
        ]);
        if (!cancelled) {
          if (cbRes.ok) setCrossBasket((await cbRes.json()) as CrossBasketData);
          if (tRes.ok) setTop12((await tRes.json()) as Top12Data);
          if (scRes.ok) setStockConnect((await scRes.json()) as StockConnectData);
        }
      } catch (err) {
        if (!cancelled) setError(String(err));
      }
    }
    void boot();
    return () => {
      cancelled = true;
    };
  }, []);

  // Load selected basket series & matrix on demand
  useEffect(() => {
    if (!selectedBasketId) return;
    let cancelled = false;

    async function loadBasket() {
      if (!seriesMap[selectedBasketId]) {
        const res = await fetch(`/data/series/${selectedBasketId}.json`);
        if (res.ok && !cancelled) {
          const json = (await res.json()) as BasketSeriesData;
          setSeriesMap((prev) => ({ ...prev, [selectedBasketId]: json }));
        }
      }
      if (!matrixMap[selectedBasketId]) {
        const res = await fetch(`/data/matrix/${selectedBasketId}.json`);
        if (res.ok && !cancelled) {
          const json = (await res.json()) as BasketMatrixData;
          setMatrixMap((prev) => ({ ...prev, [selectedBasketId]: json }));
        }
      }
    }
    void loadBasket();
    return () => {
      cancelled = true;
    };
  }, [selectedBasketId, seriesMap, matrixMap]);

  const activeSeries = seriesMap[selectedBasketId];
  const activeMatrix = matrixMap[selectedBasketId];

  return (
    <div className="min-h-screen bg-[var(--bg-page)] text-[var(--text-primary)]">
      {/* Sticky Top Header */}
      <header className="sticky top-0 z-30 border-b border-[var(--border)] bg-[var(--bg-card)]/90 backdrop-blur-md">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-3 px-4 py-2.5">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-[var(--accent)] text-sm font-black text-white">
              EF
            </div>
            <div>
              <h1 className="text-sm font-bold leading-tight sm:text-base">ETF Flow Radar</h1>
              <p className="text-[11px] text-[var(--text-muted)]">
                港股创新药 · 国家队宽基 · 南北向资金追踪
              </p>
            </div>
          </div>

          <nav className="flex items-center gap-1 rounded-xl border border-[var(--border)] bg-[var(--bg-subtle)] p-1">
            {(
              [
                { id: "dashboard", label: "资金看板", icon: BarChart3 },
                { id: "stock_connect", label: "南北向资金", icon: ArrowLeftRight },
                { id: "tables", label: "明细矩阵", icon: Layers },
                { id: "top12", label: "全市场TOP12", icon: Trophy },
              ] as const
            ).map((tab) => {
              const Icon = tab.icon;
              const active = view === tab.id;
              return (
                <button
                  key={tab.id}
                  onClick={() => setView(tab.id)}
                  className={`inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-xs font-semibold transition-colors cursor-pointer ${
                    active
                      ? "bg-[var(--bg-card)] text-[var(--text-primary)] shadow-xs"
                      : "text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                  }`}
                >
                  <Icon className="h-3.5 w-3.5" />
                  <span className="hidden sm:inline">{tab.label}</span>
                  <span className="sm:hidden">{tab.label.slice(0, 4)}</span>
                </button>
              );
            })}
          </nav>

          <div className="flex items-center gap-2">
            {manifest?.latest_trade_date && (
              <span className="num hidden rounded-md border border-[var(--border)] bg-[var(--bg-subtle)] px-2 py-1 text-xs text-[var(--text-secondary)] md:inline-block">
                最新数据：{manifest.latest_trade_date}
              </span>
            )}
            <button
              onClick={() => setIsDark((d) => !d)}
              className="inline-flex h-8 w-8 items-center justify-center rounded-lg border border-[var(--border)] bg-[var(--bg-card)] text-[var(--text-secondary)] hover:bg-[var(--bg-hover)] cursor-pointer"
              title="切换浅色/深色主题"
            >
              {isDark ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto flex max-w-7xl flex-col gap-4 px-4 py-4">
        {error && (
          <div className="rounded-xl border border-red-400/50 bg-red-500/10 p-4 text-sm text-[var(--up)]">
            数据加载失败：{error}
          </div>
        )}

        {/* Intraday Volume Watchlist Bar */}
        <IntradayVolumeBar
          onSelectBasket={(bid) => {
            setSelectedBasketId(bid);
            setView("dashboard");
          }}
        />

        {/* Basket Switcher on Dashboard & Tables */}
        {manifest && (view === "dashboard" || view === "tables") && (
          <BasketTabs
            baskets={manifest.baskets}
            selectedId={selectedBasketId}
            onSelect={setSelectedBasketId}
          />
        )}

        {view === "dashboard" && (
          <div className="flex flex-col gap-4">
            {activeSeries ? (
              <>
                <IndexFlowChart series={activeSeries} isDark={isDark} />
                <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
                  <BasketBreakdownCard series={activeSeries} />
                  {stockConnect && (
                    <div className="rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-4 flex flex-col justify-between gap-3">
                      <div>
                        <div className="flex items-center justify-between border-b border-[var(--border)] pb-3">
                          <h3 className="text-sm font-bold text-[var(--text-primary)]">南北向资金速览</h3>
                          <button
                            onClick={() => setView("stock_connect")}
                            className="text-xs font-semibold text-[var(--accent)] hover:underline cursor-pointer"
                          >
                            进入南北向专项看板 →
                          </button>
                        </div>
                        <div className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-2">
                          <div className="rounded-lg border border-[var(--border)] bg-[var(--bg-subtle)]/50 p-3">
                            <div className="text-xs text-[var(--text-muted)]">
                              南向资金 ({stockConnect.latest_southbound?.date ?? "--"})
                            </div>
                            <div
                              className={`num mt-1 text-xl font-bold ${
                                (stockConnect.latest_southbound?.net_buy_yi ?? 0) >= 0
                                  ? "text-[var(--up)]"
                                  : "text-[var(--down)]"
                              }`}
                            >
                              {stockConnect.latest_southbound?.net_buy_yi !== null &&
                              stockConnect.latest_southbound?.net_buy_yi !== undefined
                                ? `${stockConnect.latest_southbound.net_buy_yi > 0 ? "+" : ""}${stockConnect.latest_southbound.net_buy_yi.toFixed(2)} 亿港元`
                                : "--"}
                            </div>
                            <div className="num mt-1 text-[11px] text-[var(--text-secondary)]">
                              沪 {stockConnect.latest_southbound?.sh_net_yi ?? "--"} · 深 {stockConnect.latest_southbound?.sz_net_yi ?? "--"}
                            </div>
                          </div>

                          <div className="rounded-lg border border-[var(--border)] bg-[var(--bg-subtle)]/50 p-3">
                            <div className="text-xs text-[var(--text-muted)]">
                              北向总成交 ({stockConnect.latest_northbound?.date ?? "--"})
                            </div>
                            <div className="num mt-1 text-xl font-bold text-[var(--text-primary)]">
                              {stockConnect.latest_northbound?.total_amt_yi?.toFixed(2) ?? "--"} 亿元
                            </div>
                            <div className="num mt-1 text-[11px] text-[var(--accent)]">
                              20日均额活跃度：{stockConnect.latest_northbound?.activity_ratio_20d?.toFixed(2) ?? "--"}x
                            </div>
                          </div>
                        </div>
                      </div>
                      <p className="text-[11px] text-[var(--text-muted)]">
                        {stockConnect.northbound_note}
                      </p>
                    </div>
                  )}
                </div>
                {activeMatrix && <ShareMatrixTable matrix={activeMatrix} />}
              </>
            ) : (
              <div className="rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-8 text-center text-sm text-[var(--text-muted)]">
                正在加载 {selectedBasketId} 数据...
              </div>
            )}
          </div>
        )}

        {view === "stock_connect" && stockConnect && (
          <StockConnectPanel data={stockConnect} isDark={isDark} />
        )}

        {view === "tables" && (
          <div className="flex flex-col gap-4">
            {crossBasket && <CrossBasketTable data={crossBasket} />}
            {activeMatrix && <ShareMatrixTable matrix={activeMatrix} />}
          </div>
        )}

        {view === "top12" && top12 && <MarketTopRankings data={top12} />}
      </main>
    </div>
  );
}

export default App;
