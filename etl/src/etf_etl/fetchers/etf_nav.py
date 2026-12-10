"""Fetch ETF daily NAV, cumulative/adjusted NAV, and market price/amount."""

from __future__ import annotations

import asyncio
import re
from concurrent.futures import ThreadPoolExecutor, as_completed

import akshare as ak
import httpx
import pandas as pd

LSJZ_URL = "https://api.fund.eastmoney.com/f10/lsjz"


def parse_bulk_nav_snapshot(em_df: pd.DataFrame) -> list[tuple]:
    """
    Parse ak.fund_exchange_nav_em() snapshot covering latest 2 trading days for all ~1,700 ETFs.
    Returns rows compatible with upsert_etf_daily_raw:
      (code, trade_date, shares_yi, nav, adj_nav, close_price, pct_chg, amount_yi)
    """
    if em_df is None or em_df.empty:
        return []

    date_cols = [c for c in em_df.columns if re.match(r"^\d{4}-\d{2}-\d{2}-单位净值$", str(c))]
    if not date_cols:
        return []

    date_cols_sorted = sorted(date_cols, reverse=True)
    latest_col = date_cols_sorted[0]
    latest_date = latest_col[:10]
    prev_date = date_cols_sorted[1][:10] if len(date_cols_sorted) > 1 else None

    rows: list[tuple] = []
    for _, r in em_df.iterrows():
        code = str(r.get("基金代码") or "").strip().zfill(6)
        if not code:
            continue

        nav_latest = _to_float(r.get(f"{latest_date}-单位净值"))
        adj_latest = _to_float(r.get(f"{latest_date}-累计净值"))
        market_price = _to_float(r.get("市价"))
        pct_chg = _parse_pct(r.get("增长率"))

        if nav_latest is not None or market_price is not None:
            rows.append((code, latest_date, None, nav_latest, adj_latest, market_price, pct_chg, None))

        if prev_date:
            nav_prev = _to_float(r.get(f"{prev_date}-单位净值"))
            adj_prev = _to_float(r.get(f"{prev_date}-累计净值"))
            if nav_prev is not None:
                rows.append((code, prev_date, None, nav_prev, adj_prev, None, None, None))

    return rows


async def _fetch_lsjz_one(
    client: httpx.AsyncClient,
    sem: asyncio.Semaphore,
    code: str,
    start_date: str,
    end_date: str,
) -> list[tuple]:
    """Fetch NAV + adj NAV for a single ETF from Eastmoney f10/lsjz."""
    headers = {
        "Referer": f"https://fundf10.eastmoney.com/jjjz_{code}.html",
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
    }
    rows: list[tuple] = []
    page = 1
    page_size = 50
    async with sem:
        while True:
            params = {
                "fundCode": code,
                "pageIndex": str(page),
                "pageSize": str(page_size),
                "startDate": start_date,
                "endDate": end_date,
            }
            payload = None
            for attempt in range(3):
                try:
                    r = await client.get(LSJZ_URL, params=params, headers=headers)
                    r.raise_for_status()
                    payload = r.json()
                    break
                except Exception:
                    if attempt == 2:
                        return rows
                    await asyncio.sleep(1.0 * (attempt + 1))
            if not payload:
                break
            data = payload.get("Data") or {}
            lsjz_list = data.get("LSJZList") or []
            if not lsjz_list:
                break
            for it in lsjz_list:
                td = str(it.get("FSRQ") or "")[:10]
                if not td or td < start_date or td > end_date:
                    continue
                nav = _to_float(it.get("DWJZ"))
                adj_nav = _to_float(it.get("LJJZ"))
                pct = _to_float(it.get("JZZZL"))
                rows.append((code, td, None, nav, adj_nav, None, pct, None))
            total_count = int(payload.get("TotalCount") or 0)
            actual_page_size = int(payload.get("PageSize") or len(lsjz_list) or 20)
            if page * actual_page_size >= total_count:
                break
            page += 1
    return rows


async def _fetch_nav_batch_async(
    codes: list[str],
    start_date: str,
    end_date: str,
    concurrency: int = 8,
) -> list[tuple]:
    sem = asyncio.Semaphore(concurrency)
    limits = httpx.Limits(max_connections=concurrency + 4, max_keepalive_connections=concurrency)
    all_rows: list[tuple] = []
    async with httpx.AsyncClient(timeout=20.0, limits=limits) as client:
        tasks = [_fetch_lsjz_one(client, sem, c, start_date, end_date) for c in codes]
        for idx, coro in enumerate(asyncio.as_completed(tasks), 1):
            all_rows.extend(await coro)
            if idx % 20 == 0 or idx == len(tasks):
                print(f"[etf nav] fetched {idx}/{len(tasks)} ETFs, rows={len(all_rows)}")
    return all_rows


def fetch_etf_nav_history(codes: list[str], start_date: str, end_date: str, concurrency: int = 8) -> list[tuple]:
    """Fetch NAV history for a list of ETF codes."""
    if not codes:
        return []
    return asyncio.run(_fetch_nav_batch_async(sorted(set(codes)), start_date, end_date, concurrency=concurrency))


def fetch_etf_market_prices(
    code_ex_map: dict[str, str],
    codes: list[str],
    start_date: str,
    end_date: str,
    max_workers: int = 6,
) -> list[tuple]:
    """Fetch daily exchange close price and turnover (亿元) via Sina for selected ETFs."""
    def _one(code: str) -> list[tuple]:
        ex = code_ex_map.get(code) or ("sh" if code.startswith(("5", "6")) else "sz")
        sym = f"{ex}{code}"
        try:
            df = ak.fund_etf_hist_sina(symbol=sym)
            if df is None or df.empty:
                return []
            df = df.copy()
            df["date_str"] = df["date"].astype(str).str[:10]
            df = df.sort_values("date_str")
            df["close_num"] = pd.to_numeric(df["close"], errors="coerce")
            df["pct"] = df["close_num"].pct_change() * 100.0
            df = df[(df["date_str"] >= start_date) & (df["date_str"] <= end_date)]
            out: list[tuple] = []
            for _, r in df.iterrows():
                amt = _to_float(r.get("amount"))
                amt_yi = round(amt / 1e8, 4) if amt is not None else None
                pct = _to_float(r.get("pct"))
                out.append(
                    (
                        code,
                        r["date_str"],
                        None,
                        None,
                        None,
                        _to_float(r.get("close")),
                        round(pct, 2) if pct is not None else None,
                        amt_yi,
                    )
                )
            return out
        except Exception:
            return []

    all_rows: list[tuple] = []
    targets = sorted(set(codes))
    with ThreadPoolExecutor(max_workers=max_workers) as pool:
        futures = {pool.submit(_one, c): c for c in targets}
        done = 0
        for fut in as_completed(futures):
            done += 1
            all_rows.extend(fut.result())
            if done % 25 == 0 or done == len(targets):
                print(f"[etf price] fetched {done}/{len(targets)} ETFs, rows={len(all_rows)}")
    return all_rows


def _to_float(v) -> float | None:
    if v is None or pd.isna(v):
        return None
    s = str(v).strip().replace("%", "").replace(",", "")
    if s in ("", "-", "--", "nan", "None"):
        return None
    try:
        return float(s)
    except ValueError:
        return None


def _parse_pct(v) -> float | None:
    return _to_float(v)
