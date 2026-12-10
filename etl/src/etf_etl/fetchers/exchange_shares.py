"""Fetch historical and daily ETF shares from SSE and SZSE official disclosures."""

from __future__ import annotations

import asyncio
from datetime import datetime, timedelta

import akshare as ak
import httpx
import pandas as pd
from tenacity import retry, stop_after_attempt, wait_exponential

SSE_QUERY_URL = "https://query.sse.com.cn/commonQuery.do"
SSE_HEADERS = {
    "Referer": "https://www.sse.com.cn/",
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
}


async def _fetch_sse_day(
    client: httpx.AsyncClient,
    sem: asyncio.Semaphore,
    trade_date: str,
) -> list[tuple]:
    """Fetch all SSE ETF shares for a single trading date (YYYY-MM-DD)."""
    params = {
        "isPagination": "true",
        "pageHelp.pageSize": "3000",
        "pageHelp.pageNo": "1",
        "pageHelp.beginPage": "1",
        "pageHelp.cacheSize": "1",
        "pageHelp.endPage": "1",
        "sqlId": "COMMON_SSE_ZQPZ_ETFZL_XXPL_ETFGM_SEARCH_L",
        "STAT_DATE": trade_date,
    }
    async with sem:
        for attempt in range(4):
            try:
                r = await client.get(SSE_QUERY_URL, params=params)
                r.raise_for_status()
                data = r.json()
                items = (data.get("pageHelp") or {}).get("data") or data.get("result") or []
                rows: list[tuple] = []
                for it in items:
                    code = str(it.get("SEC_CODE") or "").strip().zfill(6)
                    stat_d = str(it.get("STAT_DATE") or trade_date)[:10]
                    tot_vol = it.get("TOT_VOL")
                    if not code or tot_vol in (None, "", "-"):
                        continue
                    try:
                        # TOT_VOL is in 万份 -> divide by 10000 for 亿份
                        shares_yi = float(str(tot_vol).replace(",", "")) / 10000.0
                    except ValueError:
                        continue
                    rows.append((code, stat_d, round(shares_yi, 6), None, None, None, None, None))
                return rows
            except Exception:
                if attempt == 3:
                    return []
                await asyncio.sleep(1.5 * (attempt + 1))
    return []


async def _fetch_sse_dates_async(dates: list[str], concurrency: int = 8) -> list[tuple]:
    sem = asyncio.Semaphore(concurrency)
    limits = httpx.Limits(max_connections=concurrency + 4, max_keepalive_connections=concurrency)
    all_rows: list[tuple] = []
    async with httpx.AsyncClient(headers=SSE_HEADERS, timeout=20.0, limits=limits) as client:
        tasks = [_fetch_sse_day(client, sem, d) for d in dates]
        for idx, coro in enumerate(asyncio.as_completed(tasks), 1):
            rows = await coro
            all_rows.extend(rows)
            if idx % 100 == 0 or idx == len(tasks):
                print(f"[sse shares] fetched {idx}/{len(tasks)} dates, total rows={len(all_rows)}")
    return all_rows


def fetch_sse_shares(dates: list[str], concurrency: int = 8) -> list[tuple]:
    """Synchronously fetch SSE ETF shares for a list of YYYY-MM-DD trading dates."""
    if not dates:
        return []
    return asyncio.run(_fetch_sse_dates_async(dates, concurrency=concurrency))


@retry(stop=stop_after_attempt(4), wait=wait_exponential(multiplier=1, min=2, max=12), reraise=True)
def _fetch_szse_chunk(start_ymd: str, end_ymd: str) -> pd.DataFrame:
    return ak.fund_scale_daily_szse(start_date=start_ymd, end_date=end_ymd, symbol="ETF")


@retry(stop=stop_after_attempt(3), wait=wait_exponential(multiplier=1, min=2, max=10), reraise=True)
def _fetch_szse_latest_fallback() -> pd.DataFrame:
    return ak.fund_etf_scale_szse()


def fetch_szse_shares(
    start_date: str,
    end_date: str,
    chunk_days: int = 40,
    existing_ranges_checker=None,
) -> list[tuple]:
    """
    Fetch SZSE daily ETF shares in <=40-day windows to avoid SZSE's 65,535-row xlsx truncation cap.
    """
    dt_start = datetime.strptime(start_date, "%Y-%m-%d")
    dt_end = datetime.strptime(end_date, "%Y-%m-%d")

    all_rows: list[tuple] = []
    cur = dt_start
    chunk_idx = 0
    while cur <= dt_end:
        chunk_end = min(cur + timedelta(days=chunk_days - 1), dt_end)
        s_iso = cur.strftime("%Y-%m-%d")
        e_iso = chunk_end.strftime("%Y-%m-%d")
        s_ymd = cur.strftime("%Y%m%d")
        e_ymd = chunk_end.strftime("%Y%m%d")
        chunk_idx += 1
        if existing_ranges_checker and existing_ranges_checker(s_iso, e_iso):
            print(f"[szse shares] chunk {chunk_idx} ({s_ymd}~{e_ymd}): skipped (already cached)")
            cur = chunk_end + timedelta(days=1)
            continue
        try:
            df = _fetch_szse_chunk(s_ymd, e_ymd)
            if len(df) >= 65000:
                print(f"[szse shares] WARNING: chunk {s_ymd}~{e_ymd} hit {len(df)} rows near 65535 cap!")
            for _, r in df.iterrows():
                code = str(r.get("基金代码") or "").strip().zfill(6)
                d = str(r.get("日期") or "")[:10]
                sh = r.get("基金份额")
                if not code or not d or sh is None or pd.isna(sh):
                    continue
                try:
                    shares_yi = float(sh) / 1e8
                except (TypeError, ValueError):
                    continue
                all_rows.append((code, d, round(shares_yi, 6), None, None, None, None, None))
            print(f"[szse shares] chunk {chunk_idx} ({s_ymd}~{e_ymd}): {len(df)} rows")
        except Exception as exc:
            print(f"[szse shares] chunk {s_ymd}~{e_ymd} failed: {exc}")
        cur = chunk_end + timedelta(days=1)

    return all_rows
