"""CLI entry point for ETF Flow Radar ETL."""

from __future__ import annotations

import argparse
import json
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path

from etf_etl.cleaner import clean_all_etfs
from etf_etl.config import AppConfig, load_config
from etf_etl.db import (
    get_connection,
    log_sync,
    upsert_etf_daily_raw,
    upsert_etf_meta,
    upsert_indices,
    upsert_stock_connect,
)
from etf_etl.exporter import export_all
from etf_etl.fetchers.etf_catalog import sync_etf_catalog
from etf_etl.fetchers.etf_nav import (
    fetch_etf_market_prices,
    fetch_etf_nav_history,
    parse_bulk_nav_snapshot,
)
from etf_etl.fetchers.exchange_shares import fetch_sse_shares, fetch_szse_shares
from etf_etl.fetchers.index_kline import sync_all_indices
from etf_etl.fetchers.stock_connect import sync_stock_connect

CN_TZ = timezone(timedelta(hours=8))


def _today_str() -> str:
    return datetime.now(CN_TZ).strftime("%Y-%m-%d")


def _get_all_basket_codes(conn) -> list[str]:
    rows = conn.execute("SELECT code, basket_ids_json FROM etf_meta").fetchall()
    codes: list[str] = []
    for r in rows:
        bids = json.loads(r["basket_ids_json"] or "[]")
        if bids:
            codes.append(r["code"])
    return sorted(set(codes))


def _get_top_share_mover_codes(conn, days: int = 7, limit: int = 80) -> list[str]:
    """Identify non-basket ETFs with large recent absolute share changes so TOP 12 has exact NAVs."""
    rows = conn.execute(
        """
        WITH recent AS (
            SELECT code, trade_date, shares_yi, nav,
                   LAG(shares_yi) OVER (PARTITION BY code ORDER BY trade_date) AS prev_shares
            FROM etf_daily
            WHERE trade_date >= date((SELECT MAX(trade_date) FROM etf_daily), ?)
              AND shares_yi IS NOT NULL
        )
        SELECT code, MAX(ABS(shares_yi - prev_shares)) AS max_delta
        FROM recent
        WHERE prev_shares IS NOT NULL AND nav IS NULL
        GROUP BY code
        ORDER BY max_delta DESC
        LIMIT ?
        """,
        (f"-{days + 5} days", limit),
    ).fetchall()
    return [r["code"] for r in rows]


def run_sync(cfg: AppConfig, start_date: str, end_date: str, mode: str) -> None:
    conn = get_connection(cfg.db_path)
    run_at = datetime.now(CN_TZ).isoformat(timespec="seconds")
    try:
        # 1. Sync ETF catalog & basket membership
        print(f"[{mode}] Syncing ETF catalog...")
        meta_rows, ex_map, em_snapshot = sync_etf_catalog(cfg.baskets)
        upsert_etf_meta(conn, meta_rows)
        print(f"[{mode}] Catalog upserted: {len(meta_rows)} ETFs")

        # 2. Sync indices & extract trading calendar
        print(f"[{mode}] Syncing indices ({start_date} ~ {end_date})...")
        idx_rows, trading_dates = sync_all_indices(cfg.baskets, start_date, end_date)
        upsert_indices(conn, idx_rows)
        if not trading_dates:
            # Fallback to calendar from existing DB
            trading_dates = [
                r["trade_date"]
                for r in conn.execute(
                    "SELECT DISTINCT trade_date FROM indices WHERE index_code='000300' AND trade_date >= ? AND trade_date <= ? ORDER BY trade_date",
                    (start_date, end_date),
                ).fetchall()
            ]
        print(f"[{mode}] Trading dates in window: {len(trading_dates)}")

        # 3. Sync SSE & SZSE ETF shares
        if mode == "backfill":
            # Skip SSE dates that already have >= 300 rows (except recent 7 days)
            recent_cutoff = trading_dates[-7] if len(trading_dates) >= 7 else start_date
            existing_counts = {
                r["trade_date"]: r["cnt"]
                for r in conn.execute(
                    "SELECT trade_date, COUNT(*) AS cnt FROM etf_daily WHERE code LIKE '5%' AND shares_yi IS NOT NULL GROUP BY trade_date"
                ).fetchall()
            }
            sse_dates = [
                d for d in trading_dates
                if d >= recent_cutoff or existing_counts.get(d, 0) < 300
            ]
        else:
            sse_dates = trading_dates

        print(f"[{mode}] Fetching SSE shares for {len(sse_dates)} trading days...")
        sse_rows = fetch_sse_shares(sse_dates, concurrency=8)
        upsert_etf_daily_raw(conn, sse_rows)

        print(f"[{mode}] Fetching SZSE shares ({start_date} ~ {end_date})...")
        recent_szse_cutoff = (datetime.strptime(end_date, "%Y-%m-%d") - timedelta(days=10)).strftime("%Y-%m-%d")

        def _szse_chunk_cached(s_iso: str, e_iso: str) -> bool:
            if mode != "backfill" or e_iso >= recent_szse_cutoff:
                return False
            cnt = conn.execute(
                "SELECT COUNT(*) AS c FROM etf_daily WHERE code LIKE '15%' AND trade_date >= ? AND trade_date <= ? AND shares_yi IS NOT NULL",
                (s_iso, e_iso),
            ).fetchone()["c"]
            return cnt >= 1000

        szse_rows = fetch_szse_shares(start_date, end_date, chunk_days=40, existing_ranges_checker=_szse_chunk_cached)
        upsert_etf_daily_raw(conn, szse_rows)

        # 4. Bulk snapshot NAVs (all 1,700+ ETFs latest 2 days)
        snap_rows = parse_bulk_nav_snapshot(em_snapshot)
        upsert_etf_daily_raw(conn, snap_rows)
        print(f"[{mode}] Bulk NAV snapshot upserted: {len(snap_rows)} rows")

        # 5. Historical NAVs + Sina close prices for all basket ETFs & watchlist
        basket_codes = sorted(
            set(_get_all_basket_codes(conn))
            | {w.code for w in cfg.intraday_watchlist}
            | {b.fallback_etf_benchmark for b in cfg.baskets if b.fallback_etf_benchmark}
        )
        print(f"[{mode}] Fetching NAV history for {len(basket_codes)} basket/watchlist ETFs...")
        nav_rows = fetch_etf_nav_history(basket_codes, start_date, end_date, concurrency=10)
        upsert_etf_daily_raw(conn, nav_rows)

        if mode == "backfill":
            # Skip ETFs that already have recent close prices from earlier run
            price_counts = {
                r["code"]: r["latest_d"]
                for r in conn.execute(
                    "SELECT code, MAX(trade_date) AS latest_d FROM etf_daily WHERE close_price IS NOT NULL GROUP BY code"
                ).fetchall()
            }
            recent_price_cutoff = (datetime.strptime(end_date, "%Y-%m-%d") - timedelta(days=7)).strftime("%Y-%m-%d")
            price_targets = [c for c in basket_codes if price_counts.get(c, "") < recent_price_cutoff]
        else:
            price_targets = basket_codes
        print(f"[{mode}] Fetching exchange market prices for {len(price_targets)}/{len(basket_codes)} basket/watchlist ETFs...")
        price_rows = fetch_etf_market_prices(ex_map, price_targets, start_date, end_date, max_workers=6)
        upsert_etf_daily_raw(conn, price_rows)

        # 6. Top non-basket share movers in recent 5 days -> fetch NAV so TOP 12 is accurate across whole market
        mover_codes = _get_top_share_mover_codes(conn, days=7, limit=80)
        if mover_codes:
            recent_start = (datetime.strptime(end_date, "%Y-%m-%d") - timedelta(days=20)).strftime("%Y-%m-%d")
            print(f"[{mode}] Fetching recent NAVs for {len(mover_codes)} top non-basket ETFs...")
            mover_navs = fetch_etf_nav_history(mover_codes, recent_start, end_date, concurrency=8)
            upsert_etf_daily_raw(conn, mover_navs)

        # 7. Clean splits & compute net flows
        print(f"[{mode}] Cleaning splits and computing net flows...")
        clean_stats = clean_all_etfs(conn)
        print(
            f"[{mode}] Clean done: updated={clean_stats.rows_updated}, "
            f"splits={clean_stats.splits_detected}, estimated={clean_stats.estimated_rows}"
        )

        # 8. Stock Connect (Southbound & Northbound)
        print(f"[{mode}] Syncing Stock Connect (Southbound & Northbound)...")
        sc_rows = sync_stock_connect(start_date)
        upsert_stock_connect(conn, sc_rows)
        print(f"[{mode}] Stock Connect rows upserted: {len(sc_rows)}")

        # 9. Export static sharded JSON
        print(f"[{mode}] Exporting static JSON to {cfg.web_data_dir}...")
        manifest = export_all(conn, cfg)
        latest = manifest.get("latest_trade_date")
        log_sync(conn, run_at, mode, latest, "success", f"baskets={len(manifest.get('baskets', []))}")
        print(f"[{mode}] Complete! latest_trade_date={latest}")
    except Exception as exc:
        log_sync(conn, run_at, mode, None, "failed", str(exc))
        raise
    finally:
        conn.close()


def run_verify(cfg: AppConfig) -> int:
    """Verify exported JSON files and key domain invariants."""
    out = cfg.web_data_dir
    required = [
        out / "manifest.json",
        out / "cross_basket.json",
        out / "top12.json",
        out / "stock_connect.json",
        out / "alerts.json",
        out / "series" / "hk_biopharma.json",
        out / "series" / "hs300.json",
        out / "matrix" / "hk_biopharma.json",
        out / "matrix" / "hs300.json",
    ]
    missing = [str(p) for p in required if not p.exists()]
    if missing:
        print("[verify] FAILED missing files:", missing)
        return 1

    manifest = json.loads((out / "manifest.json").read_text(encoding="utf-8"))
    hk = json.loads((out / "series" / "hk_biopharma.json").read_text(encoding="utf-8"))
    hs300 = json.loads((out / "series" / "hs300.json").read_text(encoding="utf-8"))
    cb = json.loads((out / "cross_basket.json").read_text(encoding="utf-8"))
    sc = json.loads((out / "stock_connect.json").read_text(encoding="utf-8"))
    top12 = json.loads((out / "top12.json").read_text(encoding="utf-8"))

    errors: list[str] = []
    if not manifest.get("latest_trade_date"):
        errors.append("manifest.latest_trade_date is empty")
    if len(hk.get("records", [])) < 100:
        errors.append(f"hk_biopharma records too few: {len(hk.get('records', []))}")
    if not any(b.get("code") == "513120" for b in hk.get("breakdown", [])):
        errors.append("513120 missing from hk_biopharma breakdown")
    if len(hs300.get("records", [])) < 100:
        errors.append(f"hs300 records too few: {len(hs300.get('records', []))}")

    # Verify 2024-01 HS300 monthly inflow is significantly positive (historical national team support)
    m_rows = cb.get("periods", {}).get("M", [])
    jan24 = next((r for r in m_rows if r["period"] == "2024-01"), None)
    if jan24 is None:
        errors.append("2024-01 monthly row missing in cross_basket")
    else:
        hs300_jan24 = jan24["values"].get("hs300", 0)
        print(f"[verify] 2024-01 HS300 net flow = {hs300_jan24:+.2f} 亿")
        if hs300_jan24 <= 500:
            errors.append(f"Expected 2024-01 HS300 inflow > 500 亿, got {hs300_jan24}")

    # Verify Stock Connect Southbound & Northbound cutoff
    if len(sc.get("southbound", [])) < 100:
        errors.append("southbound records too few")
    nb_recs = sc.get("northbound", [])
    post_cutoff = [r for r in nb_recs if r[0] >= "2024-08-19"]
    if not post_cutoff:
        errors.append("no post-2024-08-19 northbound turnover records")
    else:
        bad_post = [r for r in post_cutoff if r[1] is not None]
        if bad_post:
            errors.append(f"northbound net_buy should be null after 2024-08-19, found {len(bad_post)} non-null")
        non_null_amt = [r for r in post_cutoff if r[2] is not None and r[2] > 0]
        if len(non_null_amt) < len(post_cutoff) * 0.8:
            errors.append("northbound total_amt missing after 2024-08-19")

    if not top12.get("dates"):
        errors.append("top12.dates is empty")

    if errors:
        print("[verify] FAILED:")
        for e in errors:
            print("  -", e)
        return 1

    print(
        f"[verify] PASSED! latest={manifest['latest_trade_date']}, "
        f"baskets={len(manifest['baskets'])}, hk_recs={len(hk['records'])}, "
        f"hs300_recs={len(hs300['records'])}, sb_recs={len(sc['southbound'])}, nb_recs={len(nb_recs)}"
    )
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="etf-etl", description="ETF Flow Radar ETL CLI")
    sub = parser.add_subparsers(dest="cmd", required=True)

    p_backfill = sub.add_parser("backfill", help="Backfill historical data from start-date")
    p_backfill.add_argument("--start-date", default="2023-01-01", help="YYYY-MM-DD (e.g. 2016-01-05)")
    p_backfill.add_argument("--end-date", default=_today_str(), help="YYYY-MM-DD")

    p_daily = sub.add_parser("daily", help="Incremental daily sync (last 10 calendar days)")
    p_daily.add_argument("--days", type=int, default=10)

    sub.add_parser("export", help="Re-clean and export static JSON from existing SQLite DB")
    sub.add_parser("verify", help="Verify exported static JSON and domain assertions")

    args = parser.parse_args(argv)
    cfg = load_config()

    if args.cmd == "backfill":
        run_sync(cfg, args.start_date, args.end_date, mode="backfill")
        return 0
    if args.cmd == "daily":
        end_d = _today_str()
        start_d = (datetime.now(CN_TZ) - timedelta(days=args.days)).strftime("%Y-%m-%d")
        run_sync(cfg, start_d, end_d, mode="daily")
        return 0
    if args.cmd == "export":
        conn = get_connection(cfg.db_path)
        try:
            clean_all_etfs(conn)
            manifest = export_all(conn, cfg)
            print(f"[export] Done, latest_trade_date={manifest.get('latest_trade_date')}")
        finally:
            conn.close()
        return 0
    if args.cmd == "verify":
        return run_verify(cfg)
    return 1


if __name__ == "__main__":
    sys.exit(main())
