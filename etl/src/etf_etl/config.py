"""Configuration loader for baskets, watchlist, and alert thresholds."""

from __future__ import annotations

from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

import yaml


def find_repo_root() -> Path:
    """Locate repository root containing config/baskets.yaml."""
    here = Path(__file__).resolve()
    for parent in [here, *here.parents]:
        if (parent / "config" / "baskets.yaml").exists():
            return parent
    return Path.cwd()


@dataclass
class BasketConfig:
    id: str
    name: str
    group: str  # featured | broad | sector | cross_border
    featured: bool
    index_code: str
    index_name: str
    fallback_etf_benchmark: str
    match_name_regex: str
    include_codes: list[str] = field(default_factory=list)
    exclude_codes: list[str] = field(default_factory=list)


@dataclass
class WatchlistItem:
    code: str
    name: str
    basket_id: str
    featured: bool = False


@dataclass
class AlertThresholds:
    hk_biopharma_abs_yi: float = 5.0
    single_broad_abs_yi: float = 50.0
    all_broad_abs_yi: float = 80.0
    southbound_abs_yi: float = 100.0


@dataclass
class AppConfig:
    baskets: list[BasketConfig]
    intraday_watchlist: list[WatchlistItem]
    alert_thresholds: AlertThresholds
    repo_root: Path

    @property
    def db_path(self) -> Path:
        return self.repo_root / "etl" / "data" / "etf_flow.sqlite"

    @property
    def web_data_dir(self) -> Path:
        return self.repo_root / "web" / "public" / "data"


def load_config(config_path: Path | None = None) -> AppConfig:
    """Load YAML configuration from config/baskets.yaml."""
    root = find_repo_root()
    path = config_path or (root / "config" / "baskets.yaml")
    raw: dict[str, Any] = yaml.safe_load(path.read_text(encoding="utf-8"))

    baskets = [
        BasketConfig(
            id=item["id"],
            name=item["name"],
            group=item["group"],
            featured=bool(item.get("featured", False)),
            index_code=str(item["index_code"]),
            index_name=str(item["index_name"]),
            fallback_etf_benchmark=str(item.get("fallback_etf_benchmark", "")),
            match_name_regex=str(item.get("match_name_regex", "")),
            include_codes=[str(c).zfill(6) for c in item.get("include_codes", [])],
            exclude_codes=[str(c).zfill(6) for c in item.get("exclude_codes", [])],
        )
        for item in raw.get("baskets", [])
    ]

    watchlist = [
        WatchlistItem(
            code=str(item["code"]).zfill(6),
            name=str(item["name"]),
            basket_id=str(item["basket_id"]),
            featured=bool(item.get("featured", False)),
        )
        for item in raw.get("intraday_watchlist", [])
    ]

    t = raw.get("alert_thresholds", {})
    thresholds = AlertThresholds(
        hk_biopharma_abs_yi=float(t.get("hk_biopharma_abs_yi", 5.0)),
        single_broad_abs_yi=float(t.get("single_broad_abs_yi", 50.0)),
        all_broad_abs_yi=float(t.get("all_broad_abs_yi", 80.0)),
        southbound_abs_yi=float(t.get("southbound_abs_yi", 100.0)),
    )

    return AppConfig(
        baskets=baskets,
        intraday_watchlist=watchlist,
        alert_thresholds=thresholds,
        repo_root=root,
    )
