import { Star } from "lucide-react";
import type { BasketManifestItem } from "../types/data";
import { formatYi } from "../utils/series";

interface Props {
  baskets: BasketManifestItem[];
  selectedId: string;
  onSelect: (id: string) => void;
}

export function BasketTabs({ baskets, selectedId, onSelect }: Props) {
  const featured = baskets.filter((b) => b.featured || b.group === "featured");
  const broad = baskets.filter((b) => b.group === "broad");
  const other = baskets.filter((b) => !b.featured && b.group !== "featured" && b.group !== "broad");

  const renderChip = (b: BasketManifestItem, isFeatured = false) => {
    const active = b.id === selectedId;
    const flow = b.latest_flow_yi ?? 0;
    const flowColor = flow > 0 ? "text-[var(--up)]" : flow < 0 ? "text-[var(--down)]" : "text-[var(--text-muted)]";

    return (
      <button
        key={b.id}
        onClick={() => onSelect(b.id)}
        className={`group flex items-center gap-1.5 rounded-lg border px-3 py-1.5 text-sm font-medium transition-all cursor-pointer whitespace-nowrap ${
          active
            ? isFeatured
              ? "border-[var(--accent)] bg-[var(--accent)] text-white shadow-sm"
              : "border-[var(--text-primary)] bg-[var(--text-primary)] text-[var(--bg-card)] shadow-sm"
            : isFeatured
              ? "border-[var(--accent)]/50 bg-[var(--accent-soft)] text-[var(--text-primary)] hover:border-[var(--accent)]"
              : "border-[var(--border)] bg-[var(--bg-card)] text-[var(--text-primary)] hover:bg-[var(--bg-hover)]"
        }`}
      >
        {isFeatured && <Star className={`h-3.5 w-3.5 ${active ? "fill-white text-white" : "fill-[var(--accent)] text-[var(--accent)]"}`} />}
        <span>{b.name}</span>
        <span
          className={`num text-xs font-semibold ${
            active ? "text-white/90" : flowColor
          }`}
        >
          {formatYi(flow)}亿
        </span>
      </button>
    );
  };

  return (
    <div className="flex flex-col gap-2 rounded-xl border border-[var(--border)] bg-[var(--bg-card)] p-3">
      <div className="flex flex-wrap items-center gap-2">
        <span className="text-xs font-semibold uppercase tracking-wider text-[var(--accent)]">
          重点观测
        </span>
        {featured.map((b) => renderChip(b, true))}
        <span className="mx-1 hidden h-4 w-px bg-[var(--border)] sm:inline-block" />
        <span className="text-xs font-semibold text-[var(--text-muted)]">七大宽基</span>
        <div className="flex flex-wrap gap-1.5">{broad.map((b) => renderChip(b, false))}</div>
      </div>

      {other.length > 0 && (
        <div className="flex flex-wrap items-center gap-1.5 border-t border-[var(--border)]/60 pt-2">
          <span className="mr-1 text-xs font-semibold text-[var(--text-muted)]">行业 / 跨境</span>
          {other.map((b) => renderChip(b, false))}
        </div>
      )}
    </div>
  );
}
