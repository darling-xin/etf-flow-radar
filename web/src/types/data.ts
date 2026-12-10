export type PeriodFreq = "D" | "W" | "M" | "Q" | "Y";

export interface BasketManifestItem {
  id: string;
  name: string;
  group: "featured" | "broad" | "sector" | "cross_border";
  featured: boolean;
  index_code: string;
  benchmark_type: "index" | "etf_proxy";
  benchmark_code: string;
  benchmark_name: string;
  etf_count: number;
  latest_flow_yi: number;
  latest_pct_chg: number | null;
  total_aum_yi: number;
}

export interface WatchlistMeta {
  code: string;
  name: string;
  basket_id: string;
  featured: boolean;
}

export interface ManifestData {
  latest_trade_date: string | null;
  history_start_date: string | null;
  updated_at: string;
  data_version: string;
  default_basket_id: string;
  baskets: BasketManifestItem[];
  stock_connect_summary: {
    southbound: SouthboundLatest | null;
    northbound: NorthboundLatest | null;
    northbound_cutoff_date: string;
  };
  intraday_watchlist: WatchlistMeta[];
  alert_thresholds: {
    hk_biopharma_abs_yi: number;
    single_broad_abs_yi: number;
    all_broad_abs_yi: number;
    southbound_abs_yi: number;
  };
}

// Tuple: [date, open, high, low, close, pct_chg, net_flow_yi, total_aum_yi, is_estimated]
export type SeriesTuple = [
  string,
  number | null,
  number | null,
  number | null,
  number | null,
  number | null,
  number,
  number,
  number
];

export interface BreakdownItem {
  code: string;
  name: string;
  category: string;
  net_flow_yi: number;
  share_change_yi: number;
  shares_yi: number;
  aum_yi: number;
  pct_chg: number | null;
  amount_yi: number | null;
  is_estimated: number;
}

export interface BasketSeriesData {
  basket_id: string;
  basket_name: string;
  group: string;
  featured: boolean;
  benchmark_type: "index" | "etf_proxy";
  benchmark_code: string;
  benchmark_name: string;
  etf_count: number;
  latest_date: string | null;
  records: SeriesTuple[];
  breakdown: BreakdownItem[];
}

export interface MatrixRow {
  period: string;
  total_change_yi: number;
  // code -> [end_shares_yi, net_change_yi, change_pct]
  cells: Record<string, [number | null, number | null, number | null]>;
}

export interface BasketMatrixData {
  basket_id: string;
  basket_name: string;
  etf_count: number;
  etfs: Array<{ code: string; name: string }>;
  periods: Record<PeriodFreq, MatrixRow[]>;
}

export interface CrossBasketRow {
  period: string;
  broad_total: number;
  values: Record<string, number>;
}

export interface CrossBasketData {
  columns: Array<{ id: string; name: string; group: string; featured: boolean }>;
  periods: Record<PeriodFreq, CrossBasketRow[]>;
}

export interface Top12Item {
  code: string;
  name: string;
  category: string;
  net_flow_yi: number;
  share_change_yi: number;
  aum_yi: number;
  pct_chg: number | null;
}

export interface Top12Data {
  dates: string[];
  by_date: Record<string, { inflow_top12: Top12Item[]; outflow_top12: Top12Item[] }>;
}

export interface SouthboundLatest {
  date: string;
  net_buy_yi: number | null;
  sh_net_yi: number | null;
  sz_net_yi: number | null;
  total_amt_yi: number | null;
  cum_net_yi: number | null;
}

export interface NorthboundLatest {
  date: string;
  net_buy_yi: number | null;
  total_amt_yi: number | null;
  sh_amt_yi: number | null;
  sz_amt_yi: number | null;
  activity_ratio_20d: number | null;
}

// [date, net_buy_yi, sh_net_yi, sz_net_yi, total_amt_yi, cum_net_yi]
export type SouthboundTuple = [string, number | null, number | null, number | null, number | null, number | null];
// [date, net_buy_yi_or_null, total_amt_yi, sh_amt_yi, sz_amt_yi, activity_ratio_20d]
export type NorthboundTuple = [string, number | null, number | null, number | null, number | null, number | null];
// [date, close, pct_chg]
export type HkBenchTuple = [string, number | null, number | null];

export interface StockConnectData {
  northbound_cutoff_date: string;
  northbound_note: string;
  latest_southbound: SouthboundLatest | null;
  latest_northbound: NorthboundLatest | null;
  southbound: SouthboundTuple[];
  northbound: NorthboundTuple[];
  hk_benchmarks: Record<"hsi" | "hstech" | "hk_biopharma", HkBenchTuple[]>;
}

export interface IntradayItem {
  code: string;
  name: string;
  basket_id: string;
  featured: boolean;
  price: number;
  prev_close: number;
  pct_chg: number;
  amount_yi: number;
  avg5d_amount_yi: number | null;
  volume_ratio: number | null;
  is_surge: boolean;
}

export interface IntradayResponse {
  is_trading: boolean;
  trading_progress: number;
  updated_at: string;
  items: IntradayItem[];
}
