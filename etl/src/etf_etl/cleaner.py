"""ETF share split/conversion detection and daily net flow calculation."""

from __future__ import annotations

import sqlite3
from dataclasses import dataclass

import pandas as pd


@dataclass
class CleanStats:
    rows_updated: int = 0
    splits_detected: int = 0
    estimated_rows: int = 0


def compute_flows_for_code(df: pd.DataFrame) -> tuple[pd.DataFrame, list[dict]]:
    """
    Given daily rows for a single ETF sorted ascending by trade_date, compute:
      - share_change_yi (cleaned against split/conversion anomalies)
      - net_flow_yi = share_change_yi * effective_nav
      - is_estimated = 1 if today's NAV was missing and inferred from prev_nav * (1 + pct_chg/100)
      - is_split_adjusted = 1 on split/conversion dates
    """
    if df.empty:
        return df, []

    df = df.sort_values("trade_date").reset_index(drop=True).copy()
    splits: list[dict] = []

    effective_navs: list[float | None] = []
    is_est_list: list[int] = []
    share_changes: list[float | None] = []
    net_flows: list[float | None] = []
    is_split_list: list[int] = []

    prev_nav: float | None = None
    prev_adj: float | None = None
    prev_shares: float | None = None

    for idx, row in df.iterrows():
        shares = _to_float(row.get("shares_yi"))
        nav = _to_float(row.get("nav"))
        adj_nav = _to_float(row.get("adj_nav"))
        pct_chg = _to_float(row.get("pct_chg"))

        est_flag = 0
        eff_nav = nav
        if eff_nav is None and prev_nav is not None and pct_chg is not None:
            eff_nav = round(prev_nav * (1.0 + pct_chg / 100.0), 6)
            est_flag = 1

        split_flag = 0
        delta_s: float | None = None
        flow: float | None = None

        if shares is not None and prev_shares is not None and prev_shares > 0:
            raw_ratio = shares / prev_shares
            nav_ratio = (eff_nav / prev_nav) if (eff_nav and prev_nav and prev_nav > 0) else None
            adj_ratio = (adj_nav / prev_adj) if (adj_nav and prev_adj and prev_adj > 0) else None

            # Detect share split / reverse-split (e.g. 1-for-2: shares x2, nav x0.5, adj_nav ~1.0)
            if (
                abs(raw_ratio - 1.0) > 0.25
                and nav_ratio is not None
                and adj_ratio is not None
                and nav_ratio > 0
                and abs(nav_ratio - adj_ratio) > 0.15
            ):
                inferred_factor = adj_ratio / nav_ratio
                # Snap very clean factors (like 2.0, 0.5, 3.0, 4.0, 0.25) if within 2%
                snapped = _snap_split_factor(inferred_factor)
                delta_s = shares - prev_shares * snapped
                split_flag = 1
                splits.append(
                    {
                        "code": row["code"],
                        "trade_date": row["trade_date"],
                        "raw_share_ratio": round(raw_ratio, 6),
                        "nav_ratio": round(nav_ratio, 6),
                        "adj_ratio": round(adj_ratio, 6),
                        "inferred_factor": round(snapped, 6),
                        "note": f"Auto-adjusted split/conversion factor={snapped:.4f}",
                    }
                )
            else:
                delta_s = shares - prev_shares

            if delta_s is not None and eff_nav is not None:
                # shares_yi is in 1e8 shares, eff_nav is RMB/share => product is 1e8 RMB (亿元)
                flow = round(delta_s * eff_nav, 4)

        effective_navs.append(eff_nav)
        is_est_list.append(est_flag)
        share_changes.append(round(delta_s, 4) if delta_s is not None else None)
        net_flows.append(flow)
        is_split_list.append(split_flag)

        if eff_nav is not None and eff_nav > 0:
            prev_nav = eff_nav
        if adj_nav is not None and adj_nav > 0:
            prev_adj = adj_nav
        if shares is not None and shares > 0:
            prev_shares = shares

    df["nav"] = effective_navs
    df["is_estimated"] = is_est_list
    df["share_change_yi"] = share_changes
    df["net_flow_yi"] = net_flows
    df["is_split_adjusted"] = is_split_list
    return df, splits


def _snap_split_factor(factor: float) -> float:
    common = [0.1, 0.2, 0.25, 0.5, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 10.0]
    for c in common:
        if abs(factor - c) / c <= 0.02:
            return c
    return round(factor, 4)


def _to_float(val) -> float | None:
    if val is None or pd.isna(val):
        return None
    try:
        return float(val)
    except (TypeError, ValueError):
        return None


def clean_all_etfs(conn: sqlite3.Connection, codes: list[str] | None = None) -> CleanStats:
    """Recompute cleaned share changes and net flows in SQLite."""
    if codes:
        placeholders = ",".join("?" for _ in codes)
        raw_df = pd.read_sql_query(
            f"SELECT * FROM etf_daily WHERE code IN ({placeholders}) ORDER BY code, trade_date",
            conn,
            params=codes,
        )
    else:
        raw_df = pd.read_sql_query("SELECT * FROM etf_daily ORDER BY code, trade_date", conn)

    stats = CleanStats()
    if raw_df.empty:
        return stats

    update_rows: list[tuple] = []
    split_rows: list[tuple] = []

    for _, group in raw_df.groupby("code", sort=False):
        cleaned, splits = compute_flows_for_code(group)
        for _, r in cleaned.iterrows():
            update_rows.append(
                (
                    _to_float(r["nav"]),
                    _to_float(r["share_change_yi"]),
                    _to_float(r["net_flow_yi"]),
                    int(r["is_estimated"]),
                    int(r["is_split_adjusted"]),
                    r["code"],
                    r["trade_date"],
                )
            )
            if int(r["is_estimated"]) == 1:
                stats.estimated_rows += 1
        for sp in splits:
            split_rows.append(
                (
                    sp["code"],
                    sp["trade_date"],
                    sp["raw_share_ratio"],
                    sp["nav_ratio"],
                    sp["adj_ratio"],
                    sp["inferred_factor"],
                    sp["note"],
                )
            )

    if update_rows:
        conn.executemany(
            """
            UPDATE etf_daily
            SET nav = ?, share_change_yi = ?, net_flow_yi = ?, is_estimated = ?, is_split_adjusted = ?
            WHERE code = ? AND trade_date = ?
            """,
            update_rows,
        )
        stats.rows_updated = len(update_rows)

    if split_rows:
        conn.executemany(
            """
            INSERT INTO split_events (code, trade_date, raw_share_ratio, nav_ratio, adj_ratio, inferred_factor, note)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(code, trade_date) DO UPDATE SET
                raw_share_ratio=excluded.raw_share_ratio,
                nav_ratio=excluded.nav_ratio,
                adj_ratio=excluded.adj_ratio,
                inferred_factor=excluded.inferred_factor,
                note=excluded.note
            """,
            split_rows,
        )
        stats.splits_detected = len(split_rows)

    conn.commit()
    return stats
