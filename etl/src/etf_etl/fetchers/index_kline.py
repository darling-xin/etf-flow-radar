"""Fetch daily K-line data for A-share broad/sector indices and HK benchmarks."""

from __future__ import annotations

import akshare as ak
import pandas as pd
from tenacity import retry, stop_after_attempt, wait_exponential

from etf_etl.config import BasketConfig

CSI_INDEX_CODES = {
    "000300",
    "000016",
    "000905",
    "000852",
    "000510",
    "000688",
    "931787",
    "930713",
    "H30184",
    "931152",
}

SINA_MAP = {
    "000300": "sh000300",
    "000016": "sh000016",
    "000905": "sh000905",
    "000852": "sh000852",
    "000688": "sh000688",
    "399006": "sz399006",
}


@retry(stop=stop_after_attempt(3), wait=wait_exponential(multiplier=1, min=1, max=8), reraise=True)
def _fetch_csindex(code: str, start_ymd: str, end_ymd: str) -> pd.DataFrame:
    return ak.index_hist_csindex(symbol=code, start_date=start_ymd, end_date=end_ymd)


@retry(stop=stop_after_attempt(3), wait=wait_exponential(multiplier=1, min=1, max=8), reraise=True)
def _fetch_sina_index(sym: str) -> pd.DataFrame:
    return ak.index_zh_daily_sina(symbol=sym)


@retry(stop=stop_after_attempt(3), wait=wait_exponential(multiplier=1, min=1, max=8), reraise=True)
def _fetch_hk_index(sym: str) -> pd.DataFrame:
    return ak.index_hk_daily_sina(symbol=sym)


def fetch_index_history(index_code: str, start_date: str, end_date: str) -> list[tuple]:
    """Return list of tuples ready for upsert_indices."""
    start_ymd = start_date.replace("-", "")
    end_ymd = end_date.replace("-", "")

    # 1. HK Indices
    if index_code in ("HSI", "HSTECH"):
        df = _fetch_hk_index(index_code)
        return _normalize_sina_df(index_code, df, start_date, end_date)

    # 2. CSI Indices
    if index_code in CSI_INDEX_CODES:
        try:
            df = _fetch_csindex(index_code, start_ymd, end_ymd)
            if not df.empty:
                rows: list[tuple] = []
                for _, r in df.iterrows():
                    d = str(r["日期"])[:10]
                    if d < start_date or d > end_date:
                        continue
                    rows.append(
                        (
                            index_code,
                            d,
                            _f(r.get("开盘")),
                            _f(r.get("最高")),
                            _f(r.get("最低")),
                            _f(r.get("收盘")),
                            _f(r.get("涨跌幅")),
                            _f(r.get("成交量")),
                            _f(r.get("成交金额")),
                        )
                    )
                if rows:
                    return rows
        except Exception as exc:
            print(f"[index] csindex {index_code} failed, trying fallback: {exc}")

    # 3. Sina A-share fallback / 399006
    if index_code in SINA_MAP:
        df = _fetch_sina_index(SINA_MAP[index_code])
        return _normalize_sina_df(index_code, df, start_date, end_date)

    return []


def _normalize_sina_df(index_code: str, df: pd.DataFrame, start_date: str, end_date: str) -> list[tuple]:
    if df.empty:
        return []
    df = df.copy()
    df["date_str"] = df["date"].astype(str).str[:10]
    df = df.sort_values("date_str")
    df["close_num"] = pd.to_numeric(df["close"], errors="coerce")
    df["pct_chg"] = df["close_num"].pct_change() * 100.0
    df = df[(df["date_str"] >= start_date) & (df["date_str"] <= end_date)]
    rows: list[tuple] = []
    for _, r in df.iterrows():
        rows.append(
            (
                index_code,
                r["date_str"],
                _f(r.get("open")),
                _f(r.get("high")),
                _f(r.get("low")),
                _f(r.get("close")),
                round(float(r["pct_chg"]), 2) if pd.notna(r["pct_chg"]) else None,
                _f(r.get("volume")),
                _f(r.get("amount")),
            )
        )
    return rows


def sync_all_indices(baskets: list[BasketConfig], start_date: str, end_date: str) -> tuple[list[tuple], list[str]]:
    """Fetch all unique basket indices + HSI + HSTECH. Also return sorted A-share trading dates from 000300."""
    codes = list({b.index_code for b in baskets if b.index_code not in ("NDX",)} | {"000300", "HSI", "HSTECH"})
    all_rows: list[tuple] = []
    trading_dates: list[str] = []

    for code in sorted(codes):
        try:
            rows = fetch_index_history(code, start_date, end_date)
            all_rows.extend(rows)
            if code == "000300":
                trading_dates = sorted({r[1] for r in rows})
            print(f"[index] {code}: {len(rows)} rows")
        except Exception as exc:
            print(f"[index] {code} failed: {exc}")

    return all_rows, trading_dates


def _f(v) -> float | None:
    if v is None or pd.isna(v):
        return None
    try:
        return float(v)
    except (TypeError, ValueError):
        return None
