"""Tests for Southbound & Northbound Stock Connect 2024-08-19 cutoff handling."""

from pathlib import Path

from etf_etl.aggregator import build_stock_connect_payload
from etf_etl.db import get_connection, upsert_stock_connect


def test_northbound_cutoff_preserved(tmp_path: Path):
    conn = get_connection(tmp_path / "sc.sqlite")
    upsert_stock_connect(
        conn,
        [
            ("2024-08-16", "southbound", 47.25, 156.44, 109.18, 265.62, 30.0, 17.25, None, None, 33476.06),
            ("2024-08-19", "southbound", -61.79, 123.95, 185.75, 309.70, -40.0, -21.79, None, None, 33414.27),
            ("2024-08-16", "northbound", -67.75, 426.41, 494.16, 920.58, None, None, 450.0, 470.58, 17615.22),
            ("2024-08-19", "northbound", None, None, None, 881.11, None, None, 430.0, 451.11, None),
        ],
    )
    payload = build_stock_connect_payload(conn)
    assert payload["northbound_cutoff_date"] == "2024-08-19"
    assert len(payload["southbound"]) == 2
    assert payload["southbound"][1][1] == -61.79

    assert len(payload["northbound"]) == 2
    # Pre-cutoff has net_buy_yi
    assert payload["northbound"][0][1] == -67.75
    # Post-cutoff has None for net_buy_yi, valid total_amt_yi, and activity_ratio_20d
    assert payload["northbound"][1][1] is None
    assert payload["northbound"][1][2] == 881.11
    assert payload["northbound"][1][5] is not None
    conn.close()
