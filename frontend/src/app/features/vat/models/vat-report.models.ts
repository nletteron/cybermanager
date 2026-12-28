export type VatPurchaseType = 'PRODUCTS' | 'SUBSCRIPTION' | 'CONNECTION_TIME';

export interface VatReportFilters {
  startDate: string;
  endDate: string;
  type: VatPurchaseType | '';
  item: string;
  category: string;
  customer: string;
}

export interface VatReportRow {
  purchaseDate: string;
  customerName: string | null;
  label: string | null;
  type: VatPurchaseType | null;
  category: string | null;
  quantity: number;
  purchaseAmount: number | null;
  vatAmount: number | null;
  reconstructed: boolean;
}

export interface VatReport {
  rows: VatReportRow[];
  categories: string[];
  purchaseTotal: number;
  vatTotal: number;
  missingVatCount: number;
}
