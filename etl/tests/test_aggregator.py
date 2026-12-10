"""Tests for period bucketing, share matrix, cross-basket, and top12 aggregation."""

import json
from pathlib import Path

from etf_etl.aggregator import (
    build_cross_basket_payload,
    build_matrix_payload,
    build_series_payload,
    build_top12_payload,
    load_basket_members,
    period_key,
)
from etf_etl.cleaner import clean_all_etfs
from etf_etl.config import BasketConfig
from etf_etl.db import get_connection, upsert_etf_daily_raw, upsert_etf_meta, upsert_indices


def test_period_keys():
    assert period_key("2026-12-04", "D") == "2026-12-04"
    assert period_key("2026-12-04", "W") == "2026-11-30"  # Friday -> Monday 2026-11-30
    assert period_key("2026-12-04", "M") == "2026-12"
    assert period_key("2026-12-04", "Q") == "2026-Q4"
    assert period_key("2026-12-04", "Y") == "2026"


def test_basket_aggregation_money_vs_shares(tmp_path: Path):
    conn = get_connection(tmp_path / "test.sqlite")
    baskets = [
        BasketConfig(
            id="hk_biopharma",
            name="港股创新药",
            group="featured",
            featured=True,
            index_code="931787",
            index_name="中证香港创新药",
            fallback_etf_benchmark="513120",
            match_name_regex="",
            include_codes=["513120", "159567"],
        ),
        BasketConfig(
            id="hs300",
            name="沪深300",
            group="broad",
            featured=False,
            index_code="000300",
            index_name="沪深300指数",
            fallback_etf_benchmark="510300",
            match_name_regex="",
            include_codes=["510300"],
        ),
    ]

    upsert_etf_meta(
        conn,
        [
            ("513120", "广发港股创新药ETF", "sh", "港股创新药", None, json.dumps(["hk_biopharma"]), "2026-12-04"),
            ("159567", "银华港股创新药ETF", "sz", "港股创新药", None, json.dumps(["hk_biopharma"]), "2026-12-04"),
            ("510300", "沪深300ETF华泰柏瑞", "sh", "宽基", None, json.dumps(["hs300"]), "2026-12-04"),
            ("588170", "科创半导体ETF", "sh", "行业主题", None, json.dumps([]), "2026-12-04"),
        ],
    )
    upsert_indices(
        conn,
        [
            ("931787", "2026-12-03", 1000, 1020, 995, 1010, 1.0, 100, 100),
            ("931787", "2026-12-04", 1010, 1040, 1005, 1030, 1.98, 120, 120),
            ("000300", "2026-12-03", 4000, 4020, 3980, 4000, 0.0, 100, 100),
            ("000300", "2026-12-04", 4000, 4050, 3990, 4040, 1.0, 120, 120),
        ],
    )
    upsert_etf_daily_raw(
        conn,
        [
            ("513120", "2026-12-03", 100.0, 1.20, 1.20, 1.20, 0.0, 10.0),
            ("513120", "2026-12-04", 105.0, 1.25, 1.25, 1.25, 4.17, 15.0),
            ("159567", "2026-12-03", 20.0, 1.50, 1.50, 1.50, 0.0, 2.0),
            ("159567", "2026-12-04", 22.0, 1.55, 1.55, 1.55, 3.33, 3.0),
            ("510300", "2026-12-03", 557.3, 4.00, 4.00, 4.00, 0.0, 30.0),
            ("510300", "2026-12-04", 579.3, 4.08, 4.08, 4.08, 2.0, 50.0),
            ("588170", "2026-12-03", 300.0, 2.00, 2.00, 2.00, 0.0, 10.0),
            ("588170", "2026-12-04", 290.0, 1.95, 1.95, 1.95, -2.5, 12.0),
        ],
    )
    clean_all_etfs(conn)

    members = load_basket_members(conn, baskets)
    hk_series = build_series_payload(conn, baskets[0], ["513120", "159567"], "2026-12-04")
    # 513120 flow = +5 * 1.25 = 6.25; 159567 flow = +2 * 1.55 = 3.10 => total = 9.35
    assert hk_series["records"][-1][6] == 9.35

    hk_matrix = build_matrix_payload(conn, baskets[0], ["513120", "159567"])
    # Share total change = 5.0 + 2.0 = 7.0
    assert hk_matrix["periods"]["D"][0]["total_change_yi"] == 7.0

    cb = build_cross_basket_payload(conn, baskets, members)
    # broad_total only sums broad group (hs300: +22 * 4.08 = 89.76), NOT hk_biopharma
    assert cb["periods"]["D"][0]["broad_total"] == 89.76
    assert cb["periods"]["D"][0]["values"]["hk_biopharma"] == 9.35

    top12 = build_top12_payload(conn, days=2)
    assert top12["by_date"]["2026-12-04"]["inflow_top12"][0]["code"] == "510300"
    assert top12["by_date"]["2026-12-04"]["outflow_top12"][0]["code"] == "588170"
    conn.close()
