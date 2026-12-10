"""End-to-end JSON exporter contract test."""

import json
from pathlib import Path

from etf_etl.cleaner import clean_all_etfs
from etf_etl.config import AlertThresholds, AppConfig, BasketConfig, WatchlistItem
from etf_etl.db import get_connection, upsert_etf_daily_raw, upsert_etf_meta, upsert_indices, upsert_stock_connect
from etf_etl.exporter import export_all


def test_export_all_contract(tmp_path: Path):
    cfg = AppConfig(
        baskets=[
            BasketConfig(
                id="hk_biopharma",
                name="港股创新药",
                group="featured",
                featured=True,
                index_code="931787",
                index_name="中证香港创新药",
                fallback_etf_benchmark="513120",
                match_name_regex="",
                include_codes=["513120"],
            ),
            BasketConfig(
                id="hs300",
                name="沪深300",
                group="broad",
                featured=False,
                index_code="000300",
                index_name="沪深300",
                fallback_etf_benchmark="510300",
                match_name_regex="",
                include_codes=["510300"],
            ),
        ],
        intraday_watchlist=[WatchlistItem(code="513120", name="广发港股创新药ETF", basket_id="hk_biopharma", featured=True)],
        alert_thresholds=AlertThresholds(hk_biopharma_abs_yi=5.0, single_broad_abs_yi=50.0, all_broad_abs_yi=80.0, southbound_abs_yi=100.0),
        repo_root=tmp_path,
    )
    conn = get_connection(tmp_path / "db.sqlite")
    upsert_etf_meta(
        conn,
        [
            ("513120", "广发港股创新药ETF", "sh", "港股创新药", None, json.dumps(["hk_biopharma"]), "2026-12-10"),
            ("510300", "沪深300ETF华泰柏瑞", "sh", "宽基", None, json.dumps(["hs300"]), "2026-12-10"),
        ],
    )
    upsert_indices(
        conn,
        [
            ("931787", "2026-12-09", 100, 101, 99, 100, 0.0, 10, 10),
            ("931787", "2026-12-10", 100, 103, 100, 102, 2.0, 12, 12),
        ],
    )
    upsert_etf_daily_raw(
        conn,
        [
            ("513120", "2026-12-09", 100.0, 1.20, 1.20, 1.20, 0.0, 20.0),
            ("513120", "2026-12-10", 106.0, 1.25, 1.25, 1.25, 4.17, 25.0),
            ("510300", "2026-12-09", 560.0, 4.00, 4.00, 4.00, 0.0, 40.0),
            ("510300", "2026-12-10", 575.0, 4.08, 4.08, 4.08, 2.0, 50.0),
        ],
    )
    upsert_stock_connect(
        conn,
        [
            ("2026-12-10", "southbound", 120.5, 360.0, 239.5, 599.5, 80.0, 40.5, None, None, 40000.0),
            ("2026-12-10", "northbound", None, None, None, 2126.7, None, None, 1100.0, 1026.7, None),
        ],
    )
    clean_all_etfs(conn)

    out_dir = tmp_path / "out"
    manifest = export_all(conn, cfg, output_dir=out_dir)
    conn.close()

    assert manifest["default_basket_id"] == "hk_biopharma"
    assert (out_dir / "manifest.json").exists()
    assert (out_dir / "alerts.json").exists()
    alerts = json.loads((out_dir / "alerts.json").read_text(encoding="utf-8"))
    # hk_biopharma = +7.5 (>5.0), hs300 = +61.2 (>50.0), southbound = +120.5 (>100.0) => 3 triggers
    types = {t["type"] for t in alerts["triggered"]}
    assert {"hk_biopharma", "broad_single", "southbound"} <= types
