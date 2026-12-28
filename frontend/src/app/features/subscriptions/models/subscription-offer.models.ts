export interface SubscriptionOffer {
  offerId: string;
  name: string;
  price: number;
  vatRate: number | null;
  includedMinutes: number;
  status: 'ACTIVE' | 'INACTIVE';
}
