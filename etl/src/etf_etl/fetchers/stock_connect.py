"""Fetch Southbound & Northbound Stock Connect historical and daily flows."""

from __future__ import annotations

from typing import Any

import httpx
import pandas as pd
from tenacity import retry, stop_after_attempt, wait_exponential

NORTHBOUND_CUTOFF_DATE = "2024-08-19"
EASTMONEY_HSGT_URL = "https://datacenter-web.eastmoney.com/api/data/v1/get"


@retry(stop=stop_after_attempt(4), wait=wait_exponential(multiplier=1, min=2, max=12), reraise=True)
def _fetch_mutual_type(client: httpx.Client, mutual_type: str, start_date: str) -> pd.DataFrame:
    """Paginate Eastmoney RPT_MUTUAL_DEAL_HISTORY for a single MUTUAL_TYPE."""
    rows: list[dict[str, Any]] = []
    page = 1
    while True:
        params = {
            "sortColumns": "TRADE_DATE",
            "sortTypes": "-1",
            "pageSize": "500",
            "pageNumber": str(page),
            "reportName": "RPT_MUTUAL_DEAL_HISTORY",
            "columns": "TRADE_DATE,NET_DEAL_AMT,BUY_AMT,SELL_AMT,DEAL_AMT,ACCUM_DEAL_AMT",
            "source": "WEB",
            "client": "WEB",
            "filter": f'(MUTUAL_TYPE="{mutual_type}")(TRADE_DATE>=\'{start_date}\')',
        }
        r = client.get(EASTMONEY_HSGT_URL, params=params)
        r.raise_for_status()
        payload = r.json()
        result = payload.get("result") or {}
        data = result.get("data") or []
        if not data:
            break
        rows.extend(data)
        total_pages = int(result.get("pages") or 1)
        if page >= total_pages:
            break
        page += 1

    if not rows:
        return pd.DataFrame(columns=["trade_date", "net_deal_amt", "buy_amt", "sell_amt", "deal_amt", "accum_deal_amt"])

    df = pd.DataFrame(rows)
    df["trade_date"] = df["TRADE_DATE"].astype(str).str[:10]
    for col, out in [
        ("NET_DEAL_AMT", "net_deal_amt"),
        ("BUY_AMT", "buy_amt"),
        ("SELL_AMT", "sell_amt"),
        ("DEAL_AMT", "deal_amt"),
        ("ACCUM_DEAL_AMT", "accum_deal_amt"),
    ]:
        # Raw values are in 百万元 -> divide by 100 for 亿元/亿港元
        df[out] = pd.to_numeric(df[col], errors="coerce") / 100.0
    return df[["trade_date", "net_deal_amt", "buy_amt", "sell_amt", "deal_amt", "accum_deal_amt"]].drop_duplicates("trade_date")


def sync_stock_connect(start_date: str) -> list[tuple]:
    """
    Fetch Southbound (006 + SH 002 + SZ 004) and Northbound (005 + SH 001 + SZ 003).
    Enforces northbound cutoff: net_buy_yi = None for trade_date >= 2024-08-19.
    """
    headers = {
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
        "Referer": "https://data.eastmoney.com/",
    }
    with httpx.Client(headers=headers, timeout=20.0) as client:
        sb_total = _fetch_mutual_type(client, "006", start_date)
        sb_sh = _fetch_mutual_type(client, "002", start_date)
        sb_sz = _fetch_mutual_type(client, "004", start_date)

        nb_total = _fetch_mutual_type(client, "005", start_date)
        nb_sh = _fetch_mutual_type(client, "001", start_date)
        nb_sz = _fetch_mutual_type(client, "003", start_date)

    rows_out: list[tuple] = []

    # Southbound merge
    if not sb_total.empty:
        sb = sb_total.merge(
            sb_sh[["trade_date", "net_deal_amt"]].rename(columns={"net_deal_amt": "sh_net"}),
            on="trade_date",
            how="left",
        ).merge(
            sb_sz[["trade_date", "net_deal_amt"]].rename(columns={"net_deal_amt": "sz_net"}),
            on="trade_date",
            how="left",
        )
        sb = sb.sort_values("trade_date")
        for _, r in sb.iterrows():
            total_amt = _opt_round(r["deal_amt"])
            if total_amt is None and pd.notna(r["buy_amt"]) and pd.notna(r["sell_amt"]):
                total_amt = round(float(r["buy_amt"]) + float(r["sell_amt"]), 2)
            rows_out.append(
                (
                    r["trade_date"],
                    "southbound",
                    _opt_round(r["net_deal_amt"]),
                    _opt_round(r["buy_amt"]),
                    _opt_round(r["sell_amt"]),
                    total_amt,
                    _opt_round(r["sh_net"]),
                    _opt_round(r["sz_net"]),
                    None,
                    None,
                    _opt_round(r["accum_deal_amt"]),
                )
            )

    # Northbound merge
    if not nb_total.empty:
        nb = nb_total.merge(
            nb_sh[["trade_date", "deal_amt"]].rename(columns={"deal_amt": "sh_amt"}),
            on="trade_date",
            how="left",
        ).merge(
            nb_sz[["trade_date", "deal_amt"]].rename(columns={"deal_amt": "sz_amt"}),
            on="trade_date",
            how="left",
        )
        nb = nb.sort_values("trade_date")
        for _, r in nb.iterrows():
            td = r["trade_date"]
            after_cutoff = td >= NORTHBOUND_CUTOFF_DATE
            rows_out.append(
                (
                    td,
                    "northbound",
                    None if after_cutoff else _opt_round(r["net_deal_amt"]),
                    None if after_cutoff else _opt_round(r["buy_amt"]),
                    None if after_cutoff else _opt_round(r["sell_amt"]),
                    _opt_round(r["deal_amt"]),
                    None,
                    None,
                    _opt_round(r["sh_amt"]),
                    _opt_round(r["sz_amt"]),
                    None if after_cutoff else _opt_round(r["accum_deal_amt"]),
                )
            )

    return rows_out


def _opt_round(v: Any, digits: int = 2) -> float | None:
    if v is None or pd.isna(v):
        return None
    return round(float(v), digits)
