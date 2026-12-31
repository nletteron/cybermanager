export interface CafeSession {
  sessionId: string;
  customerId: string;
  customerName: string;
  customerType: 'WALK_IN' | 'SUBSCRIBER';
  remainingMinutes: number;
  displayRemainingMinutes: number;
  startedAt: string;
  endedAt: string | null;
  paused: boolean;
  paid: boolean;
  consumedSeconds: number;
  consumedMinutes: number;
  calculatedPrice: number;
  purchasesAmount: number;
  openDebtAmount: number;
  totalAmountDue: number;
  totalPaidAmount: number;
  billableMinutes?: number | null;
}

export type SessionTimeAdjustment = { creditBalanceMinutes: number } | { consumedSeconds: number };

export interface SessionTimeEdit {
  session: CafeSession;
  field: 'credit' | 'consumed';
}

export interface PaySessionPayload {
  amountPaid: number;
  subscriptionOfferIds: string[];
  createSubscriptionDebt: boolean;
  withoutVat: boolean;
}
