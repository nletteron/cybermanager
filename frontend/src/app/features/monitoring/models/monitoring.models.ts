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

export interface MonitoringCustomerDetail {
  customerId: string;
  name: string;
  sales: MonitoringSaleDetail[];
  sessions: MonitoringSessionDetail[];
  totalCollected: number;
  totalDebtCreated: number;
}
