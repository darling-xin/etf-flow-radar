import * as XLSX from "xlsx";
import type { BasketMatrixData, CrossBasketData, PeriodFreq, SouthboundTuple } from "../types/data";

export function exportCrossBasketExcel(data: CrossBasketData, freq: PeriodFreq) {
  const rows = data.periods[freq] || [];
  const header = ["日期/周期", ...data.columns.map((c) => c.name), "7大宽基合计(亿元)"];
  const aoa: Array<Array<string | number>> = [header];

  for (const r of rows) {
    aoa.push([
      r.period,
      ...data.columns.map((c) => r.values[c.id] ?? 0),
      r.broad_total,
    ]);
  }

  const ws = XLSX.utils.aoa_to_sheet(aoa);
  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, ws, `跨篮子_${freq}`);
  XLSX.writeFile(wb, `etf_cross_basket_${freq}.xlsx`);
}

export function exportShareMatrixExcel(data: BasketMatrixData, freq: PeriodFreq) {
  const rows = data.periods[freq] || [];
  const header: string[] = ["日期/周期"];
  for (const e of data.etfs) {
    header.push(`${e.name}(${e.code})期末份额(亿份)`, `${e.name}(${e.code})净申赎(亿份)`);
  }
  header.push(`合计${data.etf_count}只净申赎(亿份)`);

  const aoa: Array<Array<string | number>> = [header];
  for (const r of rows) {
    const rowArr: Array<string | number> = [r.period];
    for (const e of data.etfs) {
      const cell = r.cells[e.code];
      rowArr.push(cell?.[0] ?? "", cell?.[1] ?? "");
    }
    rowArr.push(r.total_change_yi);
    aoa.push(rowArr);
  }

  const ws = XLSX.utils.aoa_to_sheet(aoa);
  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, ws, `${data.basket_name}_${freq}`);
  XLSX.writeFile(wb, `${data.basket_id}_share_matrix_${freq}.xlsx`);
}

export function exportSouthboundExcel(records: SouthboundTuple[]) {
  const header = ["日期", "南向净买入(亿港元)", "沪市港股通(亿港元)", "深市港股通(亿港元)", "总成交额(亿港元)", "历史累计净买入(亿港元)"];
  const aoa: Array<Array<string | number>> = [header];
  for (const r of [...records].reverse()) {
    aoa.push([r[0], r[1] ?? "", r[2] ?? "", r[3] ?? "", r[4] ?? "", r[5] ?? ""]);
  }
  const ws = XLSX.utils.aoa_to_sheet(aoa);
  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, ws, "南向资金");
  XLSX.writeFile(wb, "southbound_stock_connect.xlsx");
}
