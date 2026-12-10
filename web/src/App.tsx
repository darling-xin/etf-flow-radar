import { useEffect, useState } from "react";
import { Activity, Moon, Sun } from "lucide-react";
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
import { formatYi } from "./utils/series";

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
      <header className="sticky top-0 z-30 border-b border-[var(--border)] bg-[var(--bg-card)]/95 backdrop-blur-md">
        <div className="mx-auto flex h-[60px] max-w-[1320px] items-center justify-between gap-4 px-4 sm:px-6">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-xl bg-[var(--accent)] text-white">
              <Activity className="h-4 w-4" />
            </div>
            <h1 className="text-sm font-semibold tracking-tight sm:text-base">ETF Flow Radar</h1>
          </div>

          <nav className="flex h-full items-center gap-1 sm:gap-6">
            {(
              [
                { id: "dashboard", label: "资金看板" },
                { id: "stock_connect", label: "南北向资金" },
                { id: "tables", label: "明细矩阵" },
                { id: "top12", label: "全市场 TOP 12" },
              ] as const
            ).map((tab) => {
              const active = view === tab.id;
              return (
                <button
                  key={tab.id}
                  onClick={() => setView(tab.id)}
                  className={`relative flex h-full items-center px-2 text-xs font-medium transition-colors cursor-pointer sm:text-sm ${
                    active
                      ? "text-[var(--accent)] font-semibold"
                      : "text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                  }`}
                >
                  <span className="hidden sm:inline">{tab.label}</span>
                  <span className="sm:hidden">{tab.label.replace("全市场 ", "")}</span>
                  {active && (
                    <span className="absolute inset-x-1 bottom-0 h-[2px] rounded-full bg-[var(--accent)]" />
                  )}
                </button>
              );
            })}
          </nav>

          <div className="flex items-center gap-2">
            {manifest?.latest_trade_date && (
              <span className="num hidden rounded-full bg-[var(--bg-subtle)] px-3 py-1 text-xs font-medium text-[var(--text-secondary)] md:inline-block">
                {manifest.latest_trade_date}
              </span>
            )}
            <button
              onClick={() => setIsDark((d) => !d)}
              className="inline-flex h-8 w-8 items-center justify-center rounded-full bg-[var(--bg-subtle)] text-[var(--text-secondary)] transition-colors hover:bg-[var(--bg-hover)] hover:text-[var(--text-primary)] cursor-pointer"
              title="切换浅色或深色主题"
            >
              {isDark ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto flex max-w-[1320px] flex-col gap-5 px-4 py-5 sm:px-6">
        {error && (
          <div className="rounded-2xl bg-[var(--up-soft)] px-4 py-3 text-sm font-medium text-[var(--up)]">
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
          <div className="flex flex-col gap-5">
            {activeSeries ? (
              <>
                <IndexFlowChart series={activeSeries} isDark={isDark} />
                <div className="grid grid-cols-1 gap-5 xl:grid-cols-12">
                  <div className="xl:col-span-8">
                    <BasketBreakdownCard series={activeSeries} />
                  </div>
                  {stockConnect && (
                    <div className="sheet flex flex-col justify-between gap-4 p-5 xl:col-span-4">
                      <div className="flex flex-col gap-3">
                        <div className="flex items-center justify-between">
                          <h3 className="text-[15px] font-semibold text-[var(--text-primary)]">
                            南北向资金速览
                          </h3>
                        </div>

                        <div className="flex flex-col gap-3">
                          <div className="rounded-xl bg-[var(--bg-page)] p-4">
                            <div className="text-xs text-[var(--text-muted)]">
                              南向港股通 ({stockConnect.latest_southbound?.date ?? "--"})
                            </div>
                            <div
                              className={`num mt-1.5 text-2xl font-semibold tracking-tight ${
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
                            <div className="num mt-1.5 text-xs text-[var(--text-secondary)]">
                              沪 {formatYi(stockConnect.latest_southbound?.sh_net_yi)}&nbsp;&nbsp;深{" "}
                              {formatYi(stockConnect.latest_southbound?.sz_net_yi)}
                            </div>
                          </div>

                          <div className="rounded-xl bg-[var(--bg-page)] p-4">
                            <div className="text-xs text-[var(--text-muted)]">
                              北向总成交 ({stockConnect.latest_northbound?.date ?? "--"})
                            </div>
                            <div className="num mt-1.5 text-2xl font-semibold tracking-tight text-[var(--text-primary)]">
                              {stockConnect.latest_northbound?.total_amt_yi?.toFixed(2) ?? "--"} 亿元
                            </div>
                            <div className="num mt-1.5 text-xs font-medium text-[var(--accent)]">
                              20日均额活跃度 {stockConnect.latest_northbound?.activity_ratio_20d?.toFixed(2) ?? "--"}x
                            </div>
                          </div>
                        </div>
                      </div>

                      <div className="flex flex-col gap-2 border-t border-[var(--border)] pt-3">
                        <p className="text-[11px] leading-relaxed text-[var(--text-muted)]">
                          {stockConnect.northbound_note}
                        </p>
                        <button
                          onClick={() => setView("stock_connect")}
                          className="self-start text-xs font-semibold text-[var(--accent)] hover:underline cursor-pointer"
                        >
                          查看南北向详情
                        </button>
                      </div>
                    </div>
                  )}
                </div>
                {activeMatrix && <ShareMatrixTable matrix={activeMatrix} />}
              </>
            ) : (
              <div className="sheet p-10 text-center text-sm text-[var(--text-muted)]">
                正在加载 {selectedBasketId} 数据...
              </div>
            )}
          </div>
        )}

        {view === "stock_connect" && stockConnect && (
          <StockConnectPanel data={stockConnect} isDark={isDark} />
        )}

        {view === "tables" && (
          <div className="flex flex-col gap-5">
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
