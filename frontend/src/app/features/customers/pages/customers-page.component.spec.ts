import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { ProductsApiService } from '../../products/services/products-api.service';
import { SalesApiService } from '../../sales/services/sales-api.service';
import { SubscriptionOffersApiService } from '../../subscriptions/services/subscription-offers-api.service';
import type { CustomerDetails } from '../models/customer.models';
import { CustomersApiService } from '../services/customers-api.service';
import { CustomersPageComponent } from './customers-page.component';

describe('CustomersPageComponent', () => {
  it('shows the comment of the selected customer directly below the name, including for namesakes', () => {
    const customers: CustomerDetails[] = ['client-1', 'client-2'].map((customerId) => ({
      customerId,
      name: 'Jean',
      type: 'WALK_IN',
      status: 'ACTIVE',
      remainingMinutes: 0,
      openDebtAmount: 0,
      currentSubscriptionLabel: null,
      purchases: [],
      debts: [],
    }));
    const getComment = vi.fn((customerId: string) => of({
      customerId,
      comment: customerId === 'client-1' ? 'Note du premier Jean\nDeuxième ligne' : 'Note du second Jean',
    }));
    TestBed.configureTestingModule({
      imports: [CustomersPageComponent],
      providers: [
        { provide: CustomersApiService, useValue: {
          search: () => of(customers),
          get: (id: string) => of(customers.find((customer) => customer.customerId === id)),
          getComment,
        } },
        { provide: ProductsApiService, useValue: { search: () => of([]) } },
        { provide: SubscriptionOffersApiService, useValue: { search: () => of([]) } },
        { provide: SalesApiService, useValue: {} },
      ],
    });
    const fixture = TestBed.createComponent(CustomersPageComponent);
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    const open = page.querySelectorAll<HTMLButtonElement>('.list-panel tbody button');
    const commentBelowName = () => page.querySelector('.side-panel input[formControlName="name"]')
      ?.closest('label')?.nextElementSibling;

    open[0].click();
    fixture.detectChanges();
    expect(commentBelowName()?.localName).toBe('app-customer-comment');
    expect(commentBelowName()?.textContent).toContain('Note du premier Jean\nDeuxième ligne');
    expect(getComment).toHaveBeenNthCalledWith(1, 'client-1');

    open[1].click();
    fixture.detectChanges();
    expect(commentBelowName()?.textContent).toContain('Note du second Jean');
    expect(getComment).toHaveBeenNthCalledWith(2, 'client-2');
  });
});
