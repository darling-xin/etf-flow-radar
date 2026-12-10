"""Export aggregated datasets into sharded static JSON files for Web and Android."""

from __future__ import annotations

import json
import sqlite3
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

from etf_etl.aggregator import (
    build_alerts_payload,
    build_cross_basket_payload,
    build_matrix_payload,
    build_series_payload,
    build_stock_connect_payload,
    build_top12_payload,
    load_basket_members,
)
from etf_etl.config import AppConfig

CN_TZ = timezone(timedelta(hours=8))


def _write_json(path: Path, payload: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")


def export_all(conn: sqlite3.Connection, cfg: AppConfig, output_dir: Path | None = None) -> dict[str, Any]:
    """Generate manifest.json, series/*.json, matrix/*.json, cross_basket.json, top12.json, stock_connect.json, alerts.json."""
    out = output_dir or cfg.web_data_dir
    out.mkdir(parents=True, exist_ok=True)

    row = conn.execute("SELECT MAX(trade_date) AS max_d, MIN(trade_date) AS min_d FROM etf_daily").fetchone()
    latest_date: str | None = row["max_d"] if row else None
    start_date: str | None = row["min_d"] if row else None

    members = load_basket_members(conn, cfg.baskets)

    baskets_manifest: list[dict[str, Any]] = []
    for b in cfg.baskets:
        codes = [m["code"] for m in members.get(b.id, [])]
        series_payload = build_series_payload(conn, b, codes, latest_date)
        matrix_payload = build_matrix_payload(conn, b, codes)

        _write_json(out / "series" / f"{b.id}.json", series_payload)
        _write_json(out / "matrix" / f"{b.id}.json", matrix_payload)

        recs = series_payload["records"]
        latest_rec = recs[-1] if recs else None
        baskets_manifest.append(
            {
                "id": b.id,
                "name": b.name,
                "group": b.group,
                "featured": b.featured,
                "index_code": b.index_code,
                "benchmark_type": series_payload["benchmark_type"],
                "benchmark_code": series_payload["benchmark_code"],
                "benchmark_name": series_payload["benchmark_name"],
                "etf_count": len(codes),
                "latest_flow_yi": latest_rec[6] if latest_rec else 0.0,
                "latest_pct_chg": latest_rec[5] if latest_rec else None,
                "total_aum_yi": latest_rec[7] if latest_rec else 0.0,
            }
        )

    cross_basket = build_cross_basket_payload(conn, cfg.baskets, members)
    _write_json(out / "cross_basket.json", cross_basket)

    top12 = build_top12_payload(conn, days=5)
    _write_json(out / "top12.json", top12)

    stock_connect = build_stock_connect_payload(conn)
    _write_json(out / "stock_connect.json", stock_connect)

    alerts = build_alerts_payload(cfg, latest_date, cross_basket, stock_connect, top12)
    _write_json(out / "alerts.json", alerts)

    now_str = datetime.now(CN_TZ).isoformat(timespec="seconds")
    manifest = {
        "latest_trade_date": latest_date,
        "history_start_date": start_date,
        "updated_at": now_str,
        "data_version": f"{latest_date or 'empty'}_{int(datetime.now(CN_TZ).timestamp())}",
        "default_basket_id": "hk_biopharma",
        "baskets": baskets_manifest,
        "stock_connect_summary": {
            "southbound": stock_connect.get("latest_southbound"),
            "northbound": stock_connect.get("latest_northbound"),
            "northbound_cutoff_date": stock_connect.get("northbound_cutoff_date"),
        },
        "intraday_watchlist": [
            {
                "code": w.code,
                "name": w.name,
                "basket_id": w.basket_id,
                "featured": w.featured,
            }
            for w in cfg.intraday_watchlist
        ],
        "alert_thresholds": {
            "hk_biopharma_abs_yi": cfg.alert_thresholds.hk_biopharma_abs_yi,
            "single_broad_abs_yi": cfg.alert_thresholds.single_broad_abs_yi,
            "all_broad_abs_yi": cfg.alert_thresholds.all_broad_abs_yi,
            "southbound_abs_yi": cfg.alert_thresholds.southbound_abs_yi,
        },
    }
    _write_json(out / "manifest.json", manifest)
    return manifest
