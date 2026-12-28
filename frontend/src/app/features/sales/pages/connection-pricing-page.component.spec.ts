import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';

import type { ConnectionPricing, ConnectionPricingUpdate } from '../models/sales.models';
import { SalesApiService } from '../services/sales-api.service';
import { ConnectionPricingPageComponent } from './connection-pricing-page.component';

describe('ConnectionPricingPageComponent', () => {
  it('saves VAT when adding a tier and when editing an existing tier', () => {
    const pricing: ConnectionPricing = {
      tiers: [{
        id: 1, durationMinutes: 60, hours: 1, minutes: 0, price: 4, vatRate: null,
        createdAt: null, updatedAt: null,
      }],
    };
    const updatePricing = vi.fn(({ tiers }: ConnectionPricingUpdate) => of({
      tiers: tiers.map((tier, index) => ({
        ...tier, id: index + 1, durationMinutes: tier.hours * 60 + tier.minutes, createdAt: null, updatedAt: null,
      })),
    }));
    TestBed.configureTestingModule({
      imports: [ConnectionPricingPageComponent],
      providers: [provideRouter([]), { provide: SalesApiService, useValue: { pricing: () => of(pricing), updatePricing } }],
    });

    const fixture = TestBed.createComponent(ConnectionPricingPageComponent);
    const page = fixture.componentInstance;
    page.startTierEdit(page.tiers()[0]);
    page.editTierForm.controls.vatRate.setValue(20);
    page.saveTierEdit();
    page.tierForm.setValue({ hours: 0, minutes: 30, price: 2, vatRate: 0 });
    page.addTier();
    page.savePricing();

    expect(updatePricing).toHaveBeenCalledWith({
      tiers: [
        { hours: 0, minutes: 30, price: 2, vatRate: 0 },
        { hours: 1, minutes: 0, price: 4, vatRate: 20 },
      ],
    });
    expect(page.hasPendingChanges()).toBe(false);
    expect(page.successMessage()).toContain('prise en compte');
  });
});
