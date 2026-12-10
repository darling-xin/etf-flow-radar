"""Fetch and classify full-market ETF catalog and map ETFs to configured baskets."""

from __future__ import annotations

import json
import re
from datetime import datetime, timedelta, timezone

import akshare as ak
import pandas as pd
from tenacity import retry, stop_after_attempt, wait_exponential

from etf_etl.config import BasketConfig

CN_TZ = timezone(timedelta(hours=8))


def classify_etf_category(code: str, name: str, raw_type: str = "", basket_ids: list[str] | None = None) -> str:
    """Assign clean Chinese display category for TOP 12 and filtering."""
    bids = set(basket_ids or [])
    if "hk_biopharma" in bids or re.search(r"(香港|港股|恒生).*(创新药|生物|医药|医疗)", name):
        return "港股创新药"
    if any(b in bids for b in ("hs300", "sz50", "zz500", "zz1000", "zza500", "kc50", "cyb")):
        return "宽基"
    if "固收" in raw_type or "债券" in raw_type or re.search(r"(国债|政金债|公司债|可转债|城投债|信用债|科创债|短融|债ETF)", name):
        return "债券"
    if "货币" in raw_type or re.search(r"(货币|添益|快线|保证金|理财)", name):
        return "货币"
    if re.search(r"(黄金|白银|豆粕|有色|能源化工|商品)", name):
        return "商品"
    if re.search(r"(纳斯达克|纳指|标普|道琼斯|日经|德国|法国|沙特|东南亚|亚太|恒生|港股|中概|海外|跨境|美国)", name):
        return "跨境"
    if re.search(r"(沪深300|上证50|上证180|中证500|中证1000|中证2000|中证A500|中证A50|科创50|科创100|科创200|创业板|深证100|北证50|MSCI)", name):
        return "宽基"
    return "行业主题"


@retry(stop=stop_after_attempt(3), wait=wait_exponential(multiplier=1, min=2, max=10), reraise=True)
def _fetch_exchange_nav_catalog() -> pd.DataFrame:
    return ak.fund_exchange_nav_em()


@retry(stop=stop_after_attempt(3), wait=wait_exponential(multiplier=1, min=2, max=10), reraise=True)
def _fetch_sina_etf_catalog() -> pd.DataFrame:
    return ak.fund_etf_category_sina(symbol="ETF基金")


def sync_etf_catalog(baskets: list[BasketConfig]) -> tuple[list[tuple], dict[str, str], pd.DataFrame]:
    """
    Fetch full ETF catalog and return:
      - rows for etf_meta upsert
      - code -> exchange prefix ('sh' or 'sz') map
      - latest snapshot DataFrame (code, nav, market_price, pct_chg) from fund_exchange_nav_em / sina
    """
    em_df = pd.DataFrame()
    sina_df = pd.DataFrame()
    try:
        em_df = _fetch_exchange_nav_catalog()
    except Exception as exc:
        print(f"[catalog] warning: fund_exchange_nav_em failed: {exc}")
    try:
        sina_df = _fetch_sina_etf_catalog()
    except Exception as exc:
        print(f"[catalog] warning: fund_etf_category_sina failed: {exc}")

    # Build unified code -> {name, exchange, raw_type}
    catalog: dict[str, dict[str, str]] = {}

    if not sina_df.empty and "代码" in sina_df.columns:
        for _, r in sina_df.iterrows():
            raw_code = str(r["代码"]).strip().lower()
            ex = "sh" if raw_code.startswith("sh") else ("sz" if raw_code.startswith("sz") else "")
            code = re.sub(r"^\D+", "", raw_code).zfill(6)
            name = str(r.get("名称", "")).strip()
            if code and name:
                catalog[code] = {"name": name, "exchange": ex or _infer_exchange(code), "raw_type": ""}

    if not em_df.empty and "基金代码" in em_df.columns:
        for _, r in em_df.iterrows():
            code = str(r["基金代码"]).strip().zfill(6)
            name = str(r.get("基金简称", "")).strip()
            raw_type = str(r.get("类型", "")).strip()
            if not code or not name:
                continue
            if code in catalog:
                catalog[code]["raw_type"] = raw_type
                if not catalog[code]["name"]:
                    catalog[code]["name"] = name
            else:
                catalog[code] = {"name": name, "exchange": _infer_exchange(code), "raw_type": raw_type}

    # Ensure explicitly included codes in baskets.yaml exist even if temporarily missing
    for b in baskets:
        for c in b.include_codes:
            if c not in catalog:
                catalog[c] = {"name": c, "exchange": _infer_exchange(c), "raw_type": ""}

    compiled_rules = [
        (b, re.compile(b.match_name_regex) if b.match_name_regex else None)
        for b in baskets
    ]

    now_str = datetime.now(CN_TZ).isoformat(timespec="seconds")
    meta_rows: list[tuple] = []
    ex_map: dict[str, str] = {}

    for code, info in sorted(catalog.items()):
        name = info["name"]
        ex = info["exchange"]
        raw_type = info["raw_type"]
        ex_map[code] = ex

        matched_baskets: list[str] = []
        for b, regex in compiled_rules:
            if code in b.exclude_codes:
                continue
            if code in b.include_codes:
                matched_baskets.append(b.id)
                continue
            if regex is not None and regex.search(name):
                matched_baskets.append(b.id)

        category = classify_etf_category(code, name, raw_type, matched_baskets)
        meta_rows.append(
            (
                code,
                name,
                ex,
                category,
                None,
                json.dumps(matched_baskets, ensure_ascii=False),
                now_str,
            )
        )

    return meta_rows, ex_map, em_df


def _infer_exchange(code: str) -> str:
    if code.startswith(("5", "6")):
        return "sh"
    return "sz"
