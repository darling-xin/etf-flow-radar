"""SQLite schema and helper operations for ETF Flow Radar."""

from __future__ import annotations

import json
import sqlite3
from pathlib import Path
from typing import Iterable

SCHEMA_SQL = """
PRAGMA journal_mode = WAL;
PRAGMA synchronous = NORMAL;

CREATE TABLE IF NOT EXISTS indices (
    index_code TEXT NOT NULL,
    trade_date TEXT NOT NULL,
    open REAL,
    high REAL,
    low REAL,
    close REAL,
    pct_chg REAL,
    volume REAL,
    amount REAL,
    PRIMARY KEY (index_code, trade_date)
);

CREATE TABLE IF NOT EXISTS etf_meta (
    code TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    exchange TEXT,
    category TEXT NOT NULL,
    track_index TEXT,
    basket_ids_json TEXT NOT NULL DEFAULT '[]',
    updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS etf_daily (
    code TEXT NOT NULL,
    trade_date TEXT NOT NULL,
    shares_yi REAL,
    nav REAL,
    adj_nav REAL,
    close_price REAL,
    pct_chg REAL,
    amount_yi REAL,
    share_change_yi REAL,
    net_flow_yi REAL,
    is_estimated INTEGER NOT NULL DEFAULT 0,
    is_split_adjusted INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (code, trade_date)
);

CREATE INDEX IF NOT EXISTS idx_etf_daily_date ON etf_daily(trade_date);
CREATE INDEX IF NOT EXISTS idx_etf_daily_code_date ON etf_daily(code, trade_date);

CREATE TABLE IF NOT EXISTS split_events (
    code TEXT NOT NULL,
    trade_date TEXT NOT NULL,
    raw_share_ratio REAL,
    nav_ratio REAL,
    adj_ratio REAL,
    inferred_factor REAL,
    note TEXT,
    PRIMARY KEY (code, trade_date)
);

CREATE TABLE IF NOT EXISTS stock_connect_daily (
    trade_date TEXT NOT NULL,
    direction TEXT NOT NULL,
    net_buy_yi REAL,
    buy_amt_yi REAL,
    sell_amt_yi REAL,
    total_amt_yi REAL,
    sh_net_buy_yi REAL,
    sz_net_buy_yi REAL,
    sh_total_amt_yi REAL,
    sz_total_amt_yi REAL,
    cum_net_buy_yi REAL,
    PRIMARY KEY (trade_date, direction)
);

CREATE INDEX IF NOT EXISTS idx_sc_dir_date ON stock_connect_daily(direction, trade_date);

CREATE TABLE IF NOT EXISTS sync_log (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    run_at TEXT NOT NULL,
    mode TEXT NOT NULL,
    latest_trade_date TEXT,
    status TEXT NOT NULL,
    detail TEXT
);
"""


def get_connection(db_path: Path) -> sqlite3.Connection:
    """Open SQLite connection and ensure schema exists."""
    db_path.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(str(db_path))
    conn.row_factory = sqlite3.Row
    conn.executescript(SCHEMA_SQL)
    return conn


def upsert_indices(conn: sqlite3.Connection, rows: Iterable[tuple]) -> int:
    sql = """
    INSERT INTO indices (index_code, trade_date, open, high, low, close, pct_chg, volume, amount)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
    ON CONFLICT(index_code, trade_date) DO UPDATE SET
        open=excluded.open,
        high=excluded.high,
        low=excluded.low,
        close=excluded.close,
        pct_chg=excluded.pct_chg,
        volume=excluded.volume,
        amount=excluded.amount
    """
    data = list(rows)
    if not data:
        return 0
    conn.executemany(sql, data)
    conn.commit()
    return len(data)


def upsert_etf_meta(conn: sqlite3.Connection, rows: Iterable[tuple]) -> int:
    sql = """
    INSERT INTO etf_meta (code, name, exchange, category, track_index, basket_ids_json, updated_at)
    VALUES (?, ?, ?, ?, ?, ?, ?)
    ON CONFLICT(code) DO UPDATE SET
        name=excluded.name,
        exchange=COALESCE(excluded.exchange, etf_meta.exchange),
        category=excluded.category,
        track_index=COALESCE(excluded.track_index, etf_meta.track_index),
        basket_ids_json=excluded.basket_ids_json,
        updated_at=excluded.updated_at
    """
    data = list(rows)
    if not data:
        return 0
    conn.executemany(sql, data)
    conn.commit()
    return len(data)


def upsert_etf_daily_raw(conn: sqlite3.Connection, rows: Iterable[tuple]) -> int:
    """Upsert raw ETF daily metrics; cleaner computes share_change_yi & net_flow_yi afterwards."""
    sql = """
    INSERT INTO etf_daily (code, trade_date, shares_yi, nav, adj_nav, close_price, pct_chg, amount_yi)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
    ON CONFLICT(code, trade_date) DO UPDATE SET
        shares_yi=COALESCE(excluded.shares_yi, etf_daily.shares_yi),
        nav=COALESCE(excluded.nav, etf_daily.nav),
        adj_nav=COALESCE(excluded.adj_nav, etf_daily.adj_nav),
        close_price=COALESCE(excluded.close_price, etf_daily.close_price),
        pct_chg=COALESCE(excluded.pct_chg, etf_daily.pct_chg),
        amount_yi=COALESCE(excluded.amount_yi, etf_daily.amount_yi)
    """
    data = list(rows)
    if not data:
        return 0
    conn.executemany(sql, data)
    conn.commit()
    return len(data)


def upsert_stock_connect(conn: sqlite3.Connection, rows: Iterable[tuple]) -> int:
    sql = """
    INSERT INTO stock_connect_daily (
        trade_date, direction, net_buy_yi, buy_amt_yi, sell_amt_yi,
        total_amt_yi, sh_net_buy_yi, sz_net_buy_yi, sh_total_amt_yi, sz_total_amt_yi, cum_net_buy_yi
    )
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    ON CONFLICT(trade_date, direction) DO UPDATE SET
        net_buy_yi=excluded.net_buy_yi,
        buy_amt_yi=excluded.buy_amt_yi,
        sell_amt_yi=excluded.sell_amt_yi,
        total_amt_yi=excluded.total_amt_yi,
        sh_net_buy_yi=excluded.sh_net_buy_yi,
        sz_net_buy_yi=excluded.sz_net_buy_yi,
        sh_total_amt_yi=excluded.sh_total_amt_yi,
        sz_total_amt_yi=excluded.sz_total_amt_yi,
        cum_net_buy_yi=excluded.cum_net_buy_yi
    """
    data = list(rows)
    if not data:
        return 0
    conn.executemany(sql, data)
    conn.commit()
    return len(data)


def log_sync(conn: sqlite3.Connection, run_at: str, mode: str, latest_trade_date: str | None, status: str, detail: str = "") -> None:
    conn.execute(
        "INSERT INTO sync_log (run_at, mode, latest_trade_date, status, detail) VALUES (?, ?, ?, ?, ?)",
        (run_at, mode, latest_trade_date, status, detail),
    )
    conn.commit()
