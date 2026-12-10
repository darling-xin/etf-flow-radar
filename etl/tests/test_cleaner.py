"""Tests for split/conversion cleaning and daily net flow calculation."""

import pandas as pd
import pytest

from etf_etl.cleaner import compute_flows_for_code


def test_normal_flow_and_estimated_nav():
    df = pd.DataFrame(
        [
            {"code": "513120", "trade_date": "2026-12-08", "shares_yi": 100.0, "nav": 1.20, "adj_nav": 1.20, "pct_chg": 0.0},
            {"code": "513120", "trade_date": "2026-12-09", "shares_yi": 105.0, "nav": 1.25, "adj_nav": 1.25, "pct_chg": 4.17},
            # Missing NAV on 2026-12-10 -> estimated via prev_nav * (1 + pct_chg/100)
            {"code": "513120", "trade_date": "2026-12-10", "shares_yi": 107.0, "nav": None, "adj_nav": None, "pct_chg": 2.0},
        ]
    )
    cleaned, splits = compute_flows_for_code(df)
    assert splits == []
    assert cleaned.loc[0, "share_change_yi"] is None or pd.isna(cleaned.loc[0, "share_change_yi"])
    assert cleaned.loc[1, "share_change_yi"] == pytest.approx(5.0)
    assert cleaned.loc[1, "net_flow_yi"] == pytest.approx(6.25)
    assert cleaned.loc[1, "is_estimated"] == 0

    # Day 2 estimated NAV = 1.25 * 1.02 = 1.275; flow = 2.0 * 1.275 = 2.55
    assert cleaned.loc[2, "is_estimated"] == 1
    assert cleaned.loc[2, "nav"] == pytest.approx(1.275)
    assert cleaned.loc[2, "net_flow_yi"] == pytest.approx(2.55)


def test_split_1_for_2_prevents_fake_inflow():
    df = pd.DataFrame(
        [
            {"code": "159941", "trade_date": "2024-07-03", "shares_yi": 50.0, "nav": 2.00, "adj_nav": 2.00, "pct_chg": 0.0},
            # 1-for-2 split: shares jump 50 -> 101 (100 from split + 1 real net creation), nav halves to 1.01, adj_nav stays ~2.02
            {"code": "159941", "trade_date": "2024-07-04", "shares_yi": 101.0, "nav": 1.01, "adj_nav": 2.02, "pct_chg": 1.0},
        ]
    )
    cleaned, splits = compute_flows_for_code(df)
    assert len(splits) == 1
    assert splits[0]["inferred_factor"] == pytest.approx(2.0)
    assert cleaned.loc[1, "is_split_adjusted"] == 1
    # Clean share change should be 101 - 50*2 = +1.0 (NOT +51.0!)
    assert cleaned.loc[1, "share_change_yi"] == pytest.approx(1.0)
    assert cleaned.loc[1, "net_flow_yi"] == pytest.approx(1.01)
