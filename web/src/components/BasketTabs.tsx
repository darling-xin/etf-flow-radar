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

  const renderChip = (b: BasketManifestItem) => {
    const active = b.id === selectedId;
    const flow = b.latest_flow_yi ?? 0;
    const flowColor =
      flow > 0 ? "text-[var(--up)]" : flow < 0 ? "text-[var(--down)]" : "text-[var(--text-muted)]";

    return (
      <button
        key={b.id}
        onClick={() => onSelect(b.id)}
        className={`flex items-center gap-1.5 rounded-full px-3.5 py-1.5 text-xs font-medium transition-all cursor-pointer whitespace-nowrap sm:text-[13px] ${
          active
            ? "bg-[var(--accent)] text-white shadow-xs"
            : "bg-[var(--bg-card)] text-[var(--text-primary)] shadow-[0_1px_2px_rgba(20,30,43,0.04)] hover:bg-[var(--accent-soft)]"
        }`}
      >
        <span>{b.name}</span>
        <span className={`num text-xs font-semibold ${active ? "text-white/90" : flowColor}`}>
          {formatYi(flow)}亿
        </span>
      </button>
    );
  };

  return (
    <div className="flex flex-col gap-2">
      <div className="flex flex-wrap items-center gap-2">
        {featured.map((b) => renderChip(b))}
        <span className="mx-0.5 hidden h-4 w-px bg-[var(--border)] sm:inline-block" />
        {broad.map((b) => renderChip(b))}
      </div>

      {other.length > 0 && (
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-xs font-medium text-[var(--text-muted)]">行业与跨境</span>
          {other.map((b) => renderChip(b))}
        </div>
      )}
    </div>
  );
}
