export interface MonitoringPeriod {
  startDate: string;
  endDate: string;
}

export interface DayCustomer {
  customerId: string;
  name: string;
  type: string;
  remainingMinutes: number;
  consumedMinutes: number;
  purchasesTotal: number;
  debtTotal: number;
  collectedTotal: number;
  state: string;
  vatTotal: number;
  missingVatCount: number;
  collections: CollectedSale[];
}

export interface CollectedSale {
  saleId: string;
  label: string;
  soldAt: string;
  saleAmount: number;
  openDebtAmount: number;
  collectedAmount: number;
}

export interface VatActivity {
  customerId: string;
  label: string;
  purchasedAt: string;
  vatAmount: number | null;
  reconstructed: boolean;
}

export interface MonitoringSaleDetail {
  label: string;
  quantity: number;
  totalPrice: number;
  debt: boolean;
  soldAt: string;
}

export interface MonitoringSessionDetail {
  sessionLabel: string;
  startedAt: string;
  endedAt: string;
}

export interface MonitoringGiftDetail {
  giftId: string;
  label: string;
  amount: number;
  offeredAt: string;
}

export interface MonitoringCustomerDetail {
  customerId: string;
  name: string;
  sales: MonitoringSaleDetail[];
  sessions: MonitoringSessionDetail[];
  gifts: MonitoringGiftDetail[];
  totalCollected: number;
  totalDebtCreated: number;
}
