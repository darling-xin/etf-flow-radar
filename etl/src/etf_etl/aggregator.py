"""Aggregation logic for cross-basket tables, share matrices, top12 rankings, and alerts."""

from __future__ import annotations

import json
import sqlite3
from datetime import datetime, timedelta, timezone
from typing import Any

import pandas as pd

from etf_etl.config import AppConfig, BasketConfig

CN_TZ = timezone(timedelta(hours=8))


def period_key(date_str: str, freq: str) -> str:
    """Convert YYYY-MM-DD into period bucket key for D/W/M/Q/Y."""
    if freq == "D":
        return date_str
    dt = datetime.strptime(date_str, "%Y-%m-%d")
    if freq == "W":
        # Monday of that week for clean display, aligned with UP's "2026-11-16 周" style
        monday = dt - timedelta(days=dt.weekday())
        return monday.strftime("%Y-%m-%d")
    if freq == "M":
        return date_str[:7]
    if freq == "Q":
        q = (dt.month - 1) // 3 + 1
        return f"{dt.year}-Q{q}"
    if freq == "Y":
        return date_str[:4]
    raise ValueError(f"Unsupported freq: {freq}")


def load_basket_members(conn: sqlite3.Connection, baskets: list[BasketConfig]) -> dict[str, list[dict[str, Any]]]:
    """Read etf_meta and group members by basket_id."""
    rows = conn.execute("SELECT code, name, exchange, category, basket_ids_json FROM etf_meta").fetchall()
    result: dict[str, list[dict[str, Any]]] = {b.id: [] for b in baskets}
    for r in rows:
        try:
            bids = json.loads(r["basket_ids_json"] or "[]")
        except json.JSONDecodeError:
            bids = []
        for bid in bids:
            if bid in result:
                result[bid].append(
                    {
                        "code": r["code"],
                        "name": r["name"],
                        "exchange": r["exchange"],
                        "category": r["category"],
                    }
                )
    return result


def build_series_payload(
    conn: sqlite3.Connection,
    basket: BasketConfig,
    member_codes: list[str],
    latest_date: str | None,
) -> dict[str, Any]:
    """
    Build series/{basket_id}.json containing:
      - benchmark info & daily OHLC + pct_chg + net_flow_yi + total_aum_yi + is_estimated
      - latest day breakdown[] sorted by abs(net_flow_yi) desc or aum desc
    """
    # 1. Load benchmark OHLC (index first, fallback ETF if missing)
    bench_type = "index"
    bench_code = basket.index_code
    bench_name = basket.index_name

    idx_df = pd.read_sql_query(
        """
        SELECT trade_date, open, high, low, close, pct_chg
        FROM indices
        WHERE index_code = ?
        ORDER BY trade_date
        """,
        conn,
        params=(basket.index_code,),
    )

    if idx_df.empty and basket.fallback_etf_benchmark:
        bench_type = "etf_proxy"
        bench_code = basket.fallback_etf_benchmark
        meta_row = conn.execute("SELECT name FROM etf_meta WHERE code = ?", (bench_code,)).fetchone()
        bench_name = f"{meta_row['name']} ({bench_code}) 替代基准" if meta_row else f"{bench_code} 替代基准"
        idx_df = pd.read_sql_query(
            """
            SELECT trade_date,
                   close_price AS open,
                   close_price AS high,
                   close_price AS low,
                   close_price AS close,
                   pct_chg
            FROM etf_daily
            WHERE code = ? AND close_price IS NOT NULL
            ORDER BY trade_date
            """,
            conn,
            params=(bench_code,),
        )

    # 2. Aggregate basket daily net flows and AUM
    if member_codes:
        placeholders = ",".join("?" for _ in member_codes)
        flow_df = pd.read_sql_query(
            f"""
            SELECT trade_date,
                   SUM(COALESCE(net_flow_yi, 0.0)) AS net_flow_yi,
                   SUM(COALESCE(shares_yi, 0.0) * COALESCE(nav, close_price, 0.0)) AS total_aum_yi,
                   MAX(is_estimated) AS is_estimated,
                   COUNT(DISTINCT code) AS active_etfs
            FROM etf_daily
            WHERE code IN ({placeholders})
            GROUP BY trade_date
            ORDER BY trade_date
            """,
            conn,
            params=member_codes,
        )
    else:
        flow_df = pd.DataFrame(columns=["trade_date", "net_flow_yi", "total_aum_yi", "is_estimated", "active_etfs"])

    if idx_df.empty and not flow_df.empty:
        merged = flow_df.copy()
        merged["open"] = None
        merged["high"] = None
        merged["low"] = None
        merged["close"] = None
        merged["pct_chg"] = None
    elif not idx_df.empty:
        merged = pd.merge(idx_df, flow_df, on="trade_date", how="left")
    else:
        merged = pd.DataFrame()

    records: list[list[Any]] = []
    if not merged.empty:
        merged = merged.sort_values("trade_date")
        for _, r in merged.iterrows():
            records.append(
                [
                    r["trade_date"],
                    _round_opt(r.get("open"), 2),
                    _round_opt(r.get("high"), 2),
                    _round_opt(r.get("low"), 2),
                    _round_opt(r.get("close"), 2),
                    _round_opt(r.get("pct_chg"), 2),
                    _round_opt(r.get("net_flow_yi"), 2, default=0.0),
                    _round_opt(r.get("total_aum_yi"), 2, default=0.0),
                    int(r["is_estimated"]) if pd.notna(r.get("is_estimated")) else 0,
                ]
            )

    # 3. Latest day breakdown
    breakdown: list[dict[str, Any]] = []
    if member_codes and latest_date:
        placeholders = ",".join("?" for _ in member_codes)
        bd_rows = conn.execute(
            f"""
            SELECT d.code, m.name, m.category,
                   d.shares_yi, d.nav, d.share_change_yi, d.net_flow_yi,
                   d.pct_chg, d.amount_yi, d.is_estimated,
                   (COALESCE(d.shares_yi, 0.0) * COALESCE(d.nav, d.close_price, 0.0)) AS aum_yi
            FROM etf_daily d
            JOIN etf_meta m ON d.code = m.code
            WHERE d.trade_date = ? AND d.code IN ({placeholders})
            ORDER BY aum_yi DESC
            """,
            [latest_date, *member_codes],
        ).fetchall()
        for r in bd_rows:
            breakdown.append(
                {
                    "code": r["code"],
                    "name": r["name"],
                    "category": r["category"],
                    "net_flow_yi": _round_opt(r["net_flow_yi"], 2, default=0.0),
                    "share_change_yi": _round_opt(r["share_change_yi"], 2, default=0.0),
                    "shares_yi": _round_opt(r["shares_yi"], 2, default=0.0),
                    "aum_yi": _round_opt(r["aum_yi"], 2, default=0.0),
                    "pct_chg": _round_opt(r["pct_chg"], 2),
                    "amount_yi": _round_opt(r["amount_yi"], 2),
                    "is_estimated": int(r["is_estimated"]),
                }
            )

    return {
        "basket_id": basket.id,
        "basket_name": basket.name,
        "group": basket.group,
        "featured": basket.featured,
        "benchmark_type": bench_type,
        "benchmark_code": bench_code,
        "benchmark_name": bench_name,
        "etf_count": len(member_codes),
        "latest_date": latest_date,
        "fields": [
            "date",
            "open",
            "high",
            "low",
            "close",
            "pct_chg",
            "net_flow_yi",
            "total_aum_yi",
            "is_estimated",
        ],
        "records": records,
        "breakdown": breakdown,
    }


def build_matrix_payload(
    conn: sqlite3.Connection,
    basket: BasketConfig,
    member_codes: list[str],
    daily_limit: int = 260,
) -> dict[str, Any]:
    """Build matrix/{basket_id}.json with D/W/M/Q/Y share tracking tables."""
    if not member_codes:
        return {
            "basket_id": basket.id,
            "basket_name": basket.name,
            "etfs": [],
            "periods": {f: [] for f in ("D", "W", "M", "Q", "Y")},
        }

    placeholders = ",".join("?" for _ in member_codes)
    df = pd.read_sql_query(
        f"""
        SELECT d.code, m.name, d.trade_date, d.shares_yi, d.share_change_yi, d.nav, d.close_price
        FROM etf_daily d
        JOIN etf_meta m ON d.code = m.code
        WHERE d.code IN ({placeholders})
          AND d.shares_yi IS NOT NULL
        ORDER BY d.trade_date ASC
        """,
        conn,
        params=member_codes,
    )

    if df.empty:
        return {
            "basket_id": basket.id,
            "basket_name": basket.name,
            "etfs": [],
            "periods": {f: [] for f in ("D", "W", "M", "Q", "Y")},
        }

    latest_date = df["trade_date"].max()
    latest_df = df[df["trade_date"] == latest_date].copy()
    latest_df["aum"] = latest_df["shares_yi"].fillna(0) * latest_df["nav"].fillna(latest_df["close_price"]).fillna(1.0)
    etf_order = latest_df.sort_values("aum", ascending=False)["code"].tolist()
    for c in member_codes:
        if c not in etf_order:
            etf_order.append(c)

    # Keep top 25 ETFs in matrix columns for readability while keeping total across ALL member_codes
    name_map = dict(zip(df["code"], df["name"]))
    etfs_meta = [{"code": c, "name": name_map.get(c, c)} for c in etf_order if c in name_map]

    periods: dict[str, list[dict[str, Any]]] = {}
    for freq in ("D", "W", "M", "Q", "Y"):
        df["pkey"] = df["trade_date"].map(lambda d: period_key(d, freq))
        # Sort periods descending (newest first, matching UP's table)
        grouped = (
            df.sort_values("trade_date")
            .groupby(["pkey", "code"], as_index=False)
            .agg(
                end_shares=("shares_yi", "last"),
                net_change=("share_change_yi", "sum"),
                end_date=("trade_date", "last"),
            )
        )
        pkeys = sorted(grouped["pkey"].unique(), reverse=True)
        if freq == "D":
            pkeys = pkeys[:daily_limit]

        # Compute prior period end shares for change_pct = net_change / start_shares
        piv_end = grouped.pivot(index="pkey", columns="code", values="end_shares").sort_index()
        piv_chg = grouped.pivot(index="pkey", columns="code", values="net_change").sort_index()

        rows_out: list[dict[str, Any]] = []
        for pk in pkeys:
            cells: dict[str, list[float | None]] = {}
            total_change = 0.0
            for c in etf_order[:25]:
                end_s = _to_opt_float(piv_end.loc[pk, c]) if c in piv_end.columns else None
                chg_s = _to_opt_float(piv_chg.loc[pk, c]) if c in piv_chg.columns else None
                pct_s = None
                if end_s is not None and chg_s is not None:
                    start_s = end_s - chg_s
                    if start_s > 0:
                        pct_s = round((chg_s / start_s) * 100.0, 2)
                if end_s is not None or chg_s is not None:
                    cells[c] = [
                        round(end_s, 2) if end_s is not None else None,
                        round(chg_s, 2) if chg_s is not None else None,
                        pct_s,
                    ]
            # Total net share change across ALL ETFs in basket
            if pk in piv_chg.index:
                total_change = float(piv_chg.loc[pk].fillna(0.0).sum())
            rows_out.append(
                {
                    "period": pk,
                    "total_change_yi": round(total_change, 2),
                    "cells": cells,
                }
            )
        periods[freq] = rows_out

    return {
        "basket_id": basket.id,
        "basket_name": basket.name,
        "etf_count": len(member_codes),
        "etfs": etfs_meta[:25],
        "periods": periods,
    }


def build_cross_basket_payload(
    conn: sqlite3.Connection,
    baskets: list[BasketConfig],
    members: dict[str, list[dict[str, Any]]],
    daily_limit: int = 260,
) -> dict[str, Any]:
    """Build cross_basket.json across D/W/M/Q/Y."""
    frames: list[pd.DataFrame] = []
    for b in baskets:
        codes = [m["code"] for m in members.get(b.id, [])]
        if not codes:
            continue
        placeholders = ",".join("?" for _ in codes)
        bdf = pd.read_sql_query(
            f"""
            SELECT trade_date, SUM(COALESCE(net_flow_yi, 0.0)) AS net_flow_yi
            FROM etf_daily
            WHERE code IN ({placeholders})
            GROUP BY trade_date
            """,
            conn,
            params=codes,
        )
        if not bdf.empty:
            bdf["basket_id"] = b.id
            frames.append(bdf)

    if not frames:
        return {"columns": [], "periods": {f: [] for f in ("D", "W", "M", "Q", "Y")}}

    all_df = pd.concat(frames, ignore_index=True)
    broad_ids = [b.id for b in baskets if b.group == "broad"]
    columns = [
        {"id": b.id, "name": b.name, "group": b.group, "featured": b.featured}
        for b in baskets
    ]

    periods: dict[str, list[dict[str, Any]]] = {}
    for freq in ("D", "W", "M", "Q", "Y"):
        all_df["pkey"] = all_df["trade_date"].map(lambda d: period_key(d, freq))
        grouped = all_df.groupby(["pkey", "basket_id"], as_index=False)["net_flow_yi"].sum()
        piv = grouped.pivot(index="pkey", columns="basket_id", values="net_flow_yi")
        pkeys = sorted(piv.index.tolist(), reverse=True)
        if freq == "D":
            pkeys = pkeys[:daily_limit]

        rows_out: list[dict[str, Any]] = []
        for pk in pkeys:
            vals: dict[str, float] = {}
            broad_total = 0.0
            for b in baskets:
                v = float(piv.loc[pk, b.id]) if (b.id in piv.columns and pd.notna(piv.loc[pk, b.id])) else 0.0
                vals[b.id] = round(v, 2)
                if b.id in broad_ids:
                    broad_total += v
            rows_out.append(
                {
                    "period": pk,
                    "broad_total": round(broad_total, 2),
                    "values": vals,
                }
            )
        periods[freq] = rows_out

    return {"columns": columns, "periods": periods}


def build_top12_payload(conn: sqlite3.Connection, days: int = 5) -> dict[str, Any]:
    """Build top12.json for the latest N trading days across all market ETFs."""
    date_rows = conn.execute(
        """
        SELECT DISTINCT trade_date
        FROM etf_daily
        WHERE net_flow_yi IS NOT NULL
        ORDER BY trade_date DESC
        LIMIT ?
        """,
        (days,),
    ).fetchall()
    dates = [r["trade_date"] for r in date_rows]
    by_date: dict[str, dict[str, list[dict[str, Any]]]] = {}

    for d in dates:
        inflow_rows = conn.execute(
            """
            SELECT d.code, m.name, m.category, d.net_flow_yi, d.share_change_yi,
                   (COALESCE(d.shares_yi, 0.0) * COALESCE(d.nav, d.close_price, 0.0)) AS aum_yi,
                   d.pct_chg
            FROM etf_daily d
            JOIN etf_meta m ON d.code = m.code
            WHERE d.trade_date = ? AND d.net_flow_yi IS NOT NULL AND d.net_flow_yi > 0
            ORDER BY d.net_flow_yi DESC
            LIMIT 12
            """,
            (d,),
        ).fetchall()

        outflow_rows = conn.execute(
            """
            SELECT d.code, m.name, m.category, d.net_flow_yi, d.share_change_yi,
                   (COALESCE(d.shares_yi, 0.0) * COALESCE(d.nav, d.close_price, 0.0)) AS aum_yi,
                   d.pct_chg
            FROM etf_daily d
            JOIN etf_meta m ON d.code = m.code
            WHERE d.trade_date = ? AND d.net_flow_yi IS NOT NULL AND d.net_flow_yi < 0
            ORDER BY d.net_flow_yi ASC
            LIMIT 12
            """,
            (d,),
        ).fetchall()

        by_date[d] = {
            "inflow_top12": [_row_to_top_item(r) for r in inflow_rows],
            "outflow_top12": [_row_to_top_item(r) for r in outflow_rows],
        }

    return {"dates": dates, "by_date": by_date}


def _row_to_top_item(r: sqlite3.Row) -> dict[str, Any]:
    return {
        "code": r["code"],
        "name": r["name"],
        "category": r["category"],
        "net_flow_yi": _round_opt(r["net_flow_yi"], 2, default=0.0),
        "share_change_yi": _round_opt(r["share_change_yi"], 2, default=0.0),
        "aum_yi": _round_opt(r["aum_yi"], 2, default=0.0),
        "pct_chg": _round_opt(r["pct_chg"], 2),
    }


def build_stock_connect_payload(conn: sqlite3.Connection) -> dict[str, Any]:
    """Build stock_connect.json for Southbound & Northbound flows + HK benchmarks."""
    sb_df = pd.read_sql_query(
        """
        SELECT trade_date, net_buy_yi, sh_net_buy_yi, sz_net_buy_yi, total_amt_yi, cum_net_buy_yi
        FROM stock_connect_daily
        WHERE direction = 'southbound'
        ORDER BY trade_date ASC
        """,
        conn,
    )
    nb_df = pd.read_sql_query(
        """
        SELECT trade_date, net_buy_yi, total_amt_yi, sh_total_amt_yi, sz_total_amt_yi, cum_net_buy_yi
        FROM stock_connect_daily
        WHERE direction = 'northbound'
        ORDER BY trade_date ASC
        """,
        conn,
    )

    if not nb_df.empty:
        nb_df["ma20_amt"] = nb_df["total_amt_yi"].rolling(20, min_periods=1).mean()
        nb_df["activity_ratio"] = nb_df["total_amt_yi"] / nb_df["ma20_amt"].replace(0, pd.NA)
    else:
        nb_df["activity_ratio"] = pd.Series(dtype=float)

    southbound_records = [
        [
            r["trade_date"],
            _round_opt(r["net_buy_yi"], 2),
            _round_opt(r["sh_net_buy_yi"], 2),
            _round_opt(r["sz_net_buy_yi"], 2),
            _round_opt(r["total_amt_yi"], 2),
            _round_opt(r["cum_net_buy_yi"], 2),
        ]
        for _, r in sb_df.iterrows()
    ]

    northbound_records = [
        [
            r["trade_date"],
            _round_opt(r["net_buy_yi"], 2),  # null after 2024-08-19
            _round_opt(r["total_amt_yi"], 2),
            _round_opt(r["sh_total_amt_yi"], 2),
            _round_opt(r["sz_total_amt_yi"], 2),
            _round_opt(r["activity_ratio"], 2),
        ]
        for _, r in nb_df.iterrows()
    ]

    # Load HK benchmarks for Southbound overlay (HSI, HSTECH, and 513120/931787)
    hk_benchmarks: dict[str, list[list[Any]]] = {}
    for key, code, is_etf in [("hsi", "HSI", False), ("hstech", "HSTECH", False), ("hk_biopharma", "513120", True)]:
        if is_etf:
            bdf = pd.read_sql_query(
                """
                SELECT trade_date, close_price AS close, pct_chg
                FROM etf_daily
                WHERE code = ? AND close_price IS NOT NULL
                ORDER BY trade_date ASC
                """,
                conn,
                params=(code,),
            )
        else:
            bdf = pd.read_sql_query(
                """
                SELECT trade_date, close, pct_chg
                FROM indices
                WHERE index_code = ? AND close IS NOT NULL
                ORDER BY trade_date ASC
                """,
                conn,
                params=(code,),
            )
        hk_benchmarks[key] = [
            [r["trade_date"], _round_opt(r["close"], 3 if is_etf else 2), _round_opt(r["pct_chg"], 2)]
            for _, r in bdf.iterrows()
        ]

    latest_sb = southbound_records[-1] if southbound_records else None
    latest_nb = northbound_records[-1] if northbound_records else None

    return {
        "northbound_cutoff_date": "2024-08-19",
        "northbound_note": "自 2024-08-19 起沪深港通停止披露北向每日净买入额，现行口径展示每日北向总成交额、沪/深股通成交拆分及相对 20 日均额的活跃度倍数。",
        "latest_southbound": {
            "date": latest_sb[0],
            "net_buy_yi": latest_sb[1],
            "sh_net_yi": latest_sb[2],
            "sz_net_yi": latest_sb[3],
            "total_amt_yi": latest_sb[4],
            "cum_net_yi": latest_sb[5],
        }
        if latest_sb
        else None,
        "latest_northbound": {
            "date": latest_nb[0],
            "net_buy_yi": latest_nb[1],
            "total_amt_yi": latest_nb[2],
            "sh_amt_yi": latest_nb[3],
            "sz_amt_yi": latest_nb[4],
            "activity_ratio_20d": latest_nb[5],
        }
        if latest_nb
        else None,
        "southbound_fields": ["date", "net_buy_yi", "sh_net_yi", "sz_net_yi", "total_amt_yi", "cum_net_yi"],
        "southbound": southbound_records,
        "northbound_fields": ["date", "net_buy_yi", "total_amt_yi", "sh_amt_yi", "sz_amt_yi", "activity_ratio_20d"],
        "northbound": northbound_records,
        "hk_benchmarks": hk_benchmarks,
    }


def build_alerts_payload(
    cfg: AppConfig,
    latest_date: str | None,
    cross_basket: dict[str, Any],
    stock_connect: dict[str, Any],
    top12: dict[str, Any],
) -> dict[str, Any]:
    """Build alerts.json for Android WorkManager nightly check."""
    if not latest_date:
        return {"latest_trade_date": None, "triggered": [], "summary": ""}

    daily_rows = cross_basket.get("periods", {}).get("D", [])
    latest_cb = next((r for r in daily_rows if r["period"] == latest_date), None)
    values = latest_cb.get("values", {}) if latest_cb else {}
    broad_total = latest_cb.get("broad_total", 0.0) if latest_cb else 0.0

    hk_flow = float(values.get("hk_biopharma", 0.0))
    sb_latest = stock_connect.get("latest_southbound") or {}
    sb_flow = float(sb_latest.get("net_buy_yi") or 0.0)
    nb_latest = stock_connect.get("latest_northbound") or {}
    nb_amt = float(nb_latest.get("total_amt_yi") or 0.0)

    triggered: list[dict[str, Any]] = []
    th = cfg.alert_thresholds

    if abs(hk_flow) >= th.hk_biopharma_abs_yi:
        triggered.append(
            {
                "type": "hk_biopharma",
                "basket_id": "hk_biopharma",
                "title": f"港股创新药单日{'净流入' if hk_flow >= 0 else '净流出'} {hk_flow:+.2f} 亿",
                "value_yi": hk_flow,
            }
        )

    for b in cfg.baskets:
        if b.group == "broad":
            v = float(values.get(b.id, 0.0))
            if abs(v) >= th.single_broad_abs_yi:
                triggered.append(
                    {
                        "type": "broad_single",
                        "basket_id": b.id,
                        "title": f"{b.name} 单日{'净流入' if v >= 0 else '净流出'} {v:+.2f} 亿",
                        "value_yi": v,
                    }
                )

    if abs(broad_total) >= th.all_broad_abs_yi:
        triggered.append(
            {
                "type": "broad_total",
                "basket_id": "hs300",
                "title": f"7大宽基合计{'净流入' if broad_total >= 0 else '净流出'} {broad_total:+.2f} 亿",
                "value_yi": broad_total,
            }
        )

    if abs(sb_flow) >= th.southbound_abs_yi:
        triggered.append(
            {
                "type": "southbound",
                "basket_id": "stock_connect",
                "title": f"南向资金单日{'净买入' if sb_flow >= 0 else '净卖出'} {sb_flow:+.2f} 亿港元",
                "value_yi": sb_flow,
            }
        )

    day_top = top12.get("by_date", {}).get(latest_date, {})
    top_in = (day_top.get("inflow_top12") or [None])[0]
    top_out = (day_top.get("outflow_top12") or [None])[0]

    summary_parts = [
        f"港股创新药 {hk_flow:+.2f}亿",
        f"沪深300 {float(values.get('hs300', 0.0)):+.2f}亿",
        f"7宽基合计 {broad_total:+.2f}亿",
        f"南向 {sb_flow:+.2f}亿",
    ]
    if nb_amt > 0:
        summary_parts.append(f"北向成交 {nb_amt:.1f}亿")

    return {
        "latest_trade_date": latest_date,
        "updated_at": datetime.now(CN_TZ).isoformat(timespec="seconds"),
        "metrics": {
            "hk_biopharma_yi": round(hk_flow, 2),
            "broad_total_yi": round(broad_total, 2),
            "southbound_net_buy_yi": round(sb_flow, 2),
            "northbound_total_amt_yi": round(nb_amt, 2),
            "basket_values": values,
        },
        "top_inflow": top_in,
        "top_outflow": top_out,
        "triggered": triggered,
        "summary": " | ".join(summary_parts),
    }


def _to_opt_float(v: Any) -> float | None:
    if v is None or pd.isna(v):
        return None
    return float(v)


def _round_opt(v: Any, digits: int, default: float | None = None) -> float | None:
    f = _to_opt_float(v)
    if f is None:
        return default
    return round(f, digits)
