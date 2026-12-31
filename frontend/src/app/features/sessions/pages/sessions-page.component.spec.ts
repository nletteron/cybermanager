import { TestBed } from '@angular/core/testing';
import { NEVER, of, Subject, throwError } from 'rxjs';

import { AppLoggerService } from '../../../core/services/app-logger.service';
import { CustomersApiService } from '../../customers/services/customers-api.service';
import type { Customer, CustomerDetails } from '../../customers/models/customer.models';
import { ProductsApiService } from '../../products/services/products-api.service';
import type { Sale } from '../../sales/models/sales.models';
import { SalesApiService } from '../../sales/services/sales-api.service';
import { SubscriptionOffersApiService } from '../../subscriptions/services/subscription-offers-api.service';
import type { CafeSession } from '../models/session.models';
import type { SessionDisplayPreference } from '../models/session-display-preference.models';
import { SessionsApiService } from '../services/sessions-api.service';
import { SessionsPageComponent } from './sessions-page.component';

describe('SessionsPageComponent table controls', () => {
  const sessions: CafeSession[] = [
    { sessionId: '1', customerId: '1', customerName: 'Alice', startedAt: '2026-11-02T10:00:00Z', paused: false, endedAt: null, paid: false },
    { sessionId: '2', customerId: '2', customerName: 'Zoé', startedAt: '2026-11-02T12:00:00Z', paused: true, endedAt: null, paid: false },
    { sessionId: '3', customerId: '3', customerName: 'Bob', startedAt: '2026-11-02T11:00:00Z', paused: false, endedAt: '2026-11-02T12:00:00Z', paid: false },
  ].map((item) => ({
    ...item, customerType: 'WALK_IN', remainingMinutes: 0, displayRemainingMinutes: 0,
    consumedSeconds: 0, consumedMinutes: 0, calculatedPrice: 0, purchasesAmount: 0,
    openDebtAmount: 0, totalAmountDue: 0, totalPaidAmount: 0,
  }));

  const current = vi.fn(() => of({ sessions }));
  const start = vi.fn(() => of(sessions[0]));
  const pay = vi.fn<SessionsApiService['pay']>(() => NEVER);
  const adjustTime = vi.fn<SessionsApiService['adjustTime']>();
  const payWithInvoice = vi.fn<SessionsApiService['payWithInvoice']>(() => NEVER);
  const gift = vi.fn<SessionsApiService['gift']>(() => of({ ...sessions[2], paid: true }));
  const giftPurchase = vi.fn<SessionsApiService['giftPurchase']>(() => of(undefined));
  const giftDebt = vi.fn<SessionsApiService['giftDebt']>(() => of(undefined));
  const subscriptionSale = vi.fn<SalesApiService['subscriptionSale']>();
  let persistedPreference: SessionDisplayPreference | null = null;
  const displayPreference = vi.fn(() => of<SessionDisplayPreference | null>(persistedPreference));
  const configureDisplayPreference = vi.fn((groupEntries: boolean) => {
    persistedPreference = { groupEntries };
    return of(persistedPreference);
  });
  const customerSearch = vi.fn<CustomersApiService['search']>(() => of<Customer[]>([]));
  const details = (id: string): CustomerDetails => ({ customerId: id, name: 'Alice', type: 'WALK_IN', status: 'ACTIVE', remainingMinutes: 0, openDebtAmount: 0, currentSubscriptionLabel: null, purchases: [], debts: [] });
  const customerGet = vi.fn((id: string) => of(details(id)));
  const deletePurchase = vi.fn(() => of(undefined));
  const deleteDebt = vi.fn(() => of(undefined));
  const createDebtFromSale = vi.fn(() => of(undefined));
  const reattachDebtToSession = vi.fn(() => of(undefined));
  const saleGet = vi.fn((saleId: string) => of({ saleId, customerId: '1', type: 'PRODUCTS', soldAt: '2026-11-02T10:02:00Z',
    totalAmount: 2, lines: [{ label: 'Produit 1', quantity: 1, unitPrice: 2, totalPrice: 2 }] }));
  const customers: Customer[] = [
    { customerId: '4', name: 'Alice Client', type: 'WALK_IN', status: 'ACTIVE', remainingMinutes: 0, openDebtAmount: 0 },
    { customerId: '5', name: 'Alice Abonnée', type: 'SUBSCRIBER', status: 'ACTIVE', remainingMinutes: 90, openDebtAmount: 0 },
  ];

  beforeEach(async () => {
    current.mockReturnValue(of({ sessions }));
    start.mockClear();
    pay.mockClear();
    adjustTime.mockReset();
    payWithInvoice.mockClear();
    gift.mockClear();
    giftPurchase.mockClear();
    giftDebt.mockClear();
    subscriptionSale.mockReset();
    persistedPreference = null;
    displayPreference.mockReset().mockImplementation(() => of(persistedPreference));
    configureDisplayPreference.mockReset().mockImplementation((groupEntries: boolean) => {
      persistedPreference = { groupEntries };
      return of(persistedPreference);
    });
    customerSearch.mockReset().mockReturnValue(of([]));
    customerGet.mockReset().mockImplementation((id: string) => of(details(id)));
    deletePurchase.mockClear();
    deleteDebt.mockClear();
    createDebtFromSale.mockClear();
    reattachDebtToSession.mockClear();
    saleGet.mockReset().mockImplementation((saleId: string) => of({ saleId, customerId: '1', type: 'PRODUCTS', soldAt: '2026-11-02T10:02:00Z',
      totalAmount: 2, lines: [{ label: 'Produit 1', quantity: 1, unitPrice: 2, totalPrice: 2 }] }));
    await TestBed.configureTestingModule({
      imports: [SessionsPageComponent],
      providers: [
        { provide: SessionsApiService, useValue: { current, start, pay, adjustTime, payWithInvoice, gift, giftPurchase, giftDebt, deletePurchase, deleteDebt, displayPreference, configureDisplayPreference } },
        { provide: CustomersApiService, useValue: {
          search: customerSearch,
          get: customerGet,
          createDebtFromSale,
          reattachDebtToSession,
          getComment: (id: string) => of({ customerId: id, comment: null }),
        } },
        { provide: SubscriptionOffersApiService, useValue: { search: () => of([]) } },
        { provide: ProductsApiService, useValue: { search: () => of([]) } },
        { provide: SalesApiService, useValue: { get: saleGet, pricing: () => of({ tiers: [] }), subscriptionSale } },
        { provide: AppLoggerService, useValue: { info: vi.fn(), debug: vi.fn(), warn: vi.fn() } },
      ],
    }).compileComponents();
  });

  const setup = () => {
    const fixture = TestBed.createComponent(SessionsPageComponent);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    const names = () => Array.from(element.querySelectorAll('.client-link')).map((node) => node.textContent?.trim());
    const click = (selector: string) => {
      element.querySelector<HTMLElement>(selector)!.click();
      fixture.detectChanges();
    };
    const filter = () => {
      fixture.componentInstance.showCurrentFilters.set(true);
      fixture.detectChanges();
      click('app-session-state-filter summary');
    };
    return { fixture, element, names, click, filter };
  };

  it('applies credit and consumed time only when confirmed and uses the updated amount for payment', () => {
    const stopped = { ...sessions[2], customerType: 'SUBSCRIBER' as const, remainingMinutes: 20,
      displayRemainingMinutes: 20, consumedSeconds: 600, consumedMinutes: 10 };
    current.mockReturnValue(of({ sessions: [sessions[0], sessions[1], stopped] }));
    const increased = { ...stopped, remainingMinutes: 60, displayRemainingMinutes: 60 };
    const credited = { ...increased, remainingMinutes: 45, displayRemainingMinutes: 45 };
    const adjusted = { ...credited, consumedSeconds: 390, consumedMinutes: 7, billableMinutes: 2,
      calculatedPrice: 3, totalAmountDue: 3 };
    adjustTime.mockReturnValueOnce(of(increased)).mockReturnValueOnce(of(credited)).mockReturnValueOnce(of(adjusted));
    const { fixture, element, click } = setup();
    const page = fixture.componentInstance;

    expect(element.querySelectorAll('button[aria-label="Modifier le crédit"]')).toHaveLength(1);
    expect(element.querySelectorAll('button[aria-label="Modifier le temps consommé"]')).toHaveLength(1);
    click('button[aria-label="Modifier le crédit"]');
    expect(page.timeEditForm.controls.minutes.value).toBe(20);
    page.timeEditForm.setValue({ minutes: 60, seconds: 0 });
    expect(adjustTime).not.toHaveBeenCalled();
    page.saveTimeEdit();
    fixture.detectChanges();

    click('button[aria-label="Modifier le crédit"]');
    expect(page.timeEditForm.controls.minutes.value).toBe(60);
    page.timeEditForm.setValue({ minutes: 45, seconds: 0 });
    page.saveTimeEdit();
    fixture.detectChanges();

    click('button[aria-label="Modifier le temps consommé"]');
    expect(page.timeEditForm.controls.minutes.value).toBe(10);
    page.timeEditForm.setValue({ minutes: 6, seconds: 30 });
    page.saveTimeEdit();
    fixture.detectChanges();

    expect(adjustTime.mock.calls).toEqual([
      ['3', { creditBalanceMinutes: 60 }],
      ['3', { creditBalanceMinutes: 45 }],
      ['3', { consumedSeconds: 390 }],
    ]);
    expect(page.expandedSessionIds().size).toBe(0);
    expect(page.current().find((session) => session.sessionId === '3')).toEqual(adjusted);
    page.openPaymentDialog(adjusted);
    expect(page.paymentResolutionForm.controls.amountPaid.value).toBe(3);
    expect(page.paymentDialogTotalAmount(adjusted)).toBe(3);
  });

  it('discards the credit draft when the user cancels', () => {
    const { fixture, click } = setup();
    const page = fixture.componentInstance;

    click('button[aria-label="Modifier le crédit"]');
    page.timeEditForm.setValue({ minutes: 40, seconds: 0 });
    page.closeTimeEdit();

    expect(adjustTime).not.toHaveBeenCalled();
    expect(page.current().find((session) => session.sessionId === '3')?.remainingMinutes).toBe(0);
  });

  it('keeps the input after a failed correction and rejects invalid seconds', () => {
    const { fixture, click } = setup();
    const page = fixture.componentInstance;
    adjustTime.mockReturnValue(throwError(() => ({ error: { message: 'Session déjà réglée.' } })));

    click('button[aria-label="Modifier le temps consommé"]');
    page.timeEditForm.setValue({ minutes: 1, seconds: 60 });
    page.saveTimeEdit();
    expect(adjustTime).not.toHaveBeenCalled();

    page.timeEditForm.setValue({ minutes: 1, seconds: 59 });
    page.saveTimeEdit();
    expect(adjustTime).toHaveBeenCalledExactlyOnceWith('3', { consumedSeconds: 119 });
    expect(page.timeEdit()).not.toBeNull();
    expect(page.timeEditForm.controls.seconds.value).toBe(59);
  });

  it.each([false, true])('sends the session VAT choice with invoice set to %s', (withInvoice) => {
    const { fixture, element } = setup();
    const page = fixture.componentInstance;
    page.openPaymentDialog(sessions[2]);
    fixture.detectChanges();
    const checkbox = element.querySelector<HTMLInputElement>('input[formControlName="withoutVat"]')!;
    expect(checkbox.checked).toBe(false);
    checkbox.click();
    if (withInvoice) {
      page.confirmPaymentWithInvoice();
    } else {
      page.confirmPayment();
    }

    expect(withInvoice ? payWithInvoice : pay).toHaveBeenCalledExactlyOnceWith('3', {
      amountPaid: 0,
      subscriptionOfferIds: [],
      createSubscriptionDebt: false,
      withoutVat: true,
    });
    page.closePaymentDialog();
    page.openPaymentDialog(sessions[2]);
    expect(page.paymentResolutionForm.controls.withoutVat.value).toBe(false);
  });

  it('closes an offered settlement without submitting a payment amount', () => {
    const { fixture, element, click } = setup();
    const page = fixture.componentInstance;
    page.current.update((items) => items.map((item) => item.sessionId === '3' ? { ...item, calculatedPrice: 10 } : item));
    page.openPaymentDialog(page.current()[2]);
    page.paymentResolutionForm.controls.amountPaid.setValue(0);
    current.mockReturnValueOnce(of({ sessions: sessions.slice(0, 2) }));
    fixture.detectChanges();

    expect(element.querySelector('button[aria-label="Offrir le règlement"] svg[aria-hidden="true"]')).not.toBeNull();
    click('button[aria-label="Offrir le règlement"]');

    expect(gift).toHaveBeenCalledExactlyOnceWith('3', []);
    expect(pay).not.toHaveBeenCalled();
    expect(payWithInvoice).not.toHaveBeenCalled();
    expect(element.querySelector('.modal-backdrop')).toBeNull();
    expect(page.current().map((session) => session.sessionId)).toEqual(['1', '2']);
  });

  it.each(['mouse', 'touch'])('moves the payment modal by its header with %s and keeps it in the viewport', (pointerType) => {
    const { fixture, element, click } = setup();
    fixture.componentInstance.openPaymentDialog(sessions[2]);
    fixture.detectChanges();

    const backdrop = element.querySelector<HTMLElement>('.modal-backdrop')!;
    const modal = backdrop.querySelector<HTMLElement>('.confirm-modal')!;
    const heading = modal.querySelector<HTMLElement>('h3')!;
    const close = modal.querySelector<HTMLButtonElement>('[data-modal-drag-handle] button')!;
    const capture = vi.fn();
    modal.setPointerCapture = capture;
    vi.spyOn(backdrop, 'getBoundingClientRect').mockReturnValue(new DOMRect(0, 0, 800, 600));
    vi.spyOn(modal, 'getBoundingClientRect').mockImplementation(() => {
      const [x = 0, y = 0] = modal.style.translate.split(' ').filter(Boolean).map(Number.parseFloat);
      return new DOMRect(200 + x, 100 + y, 400, 400);
    });
    const pointer = (target: HTMLElement, type: string, clientX: number, clientY: number) => {
      target.dispatchEvent(new PointerEvent(type, { bubbles: true, isPrimary: true, pointerId: 1, pointerType, clientX, clientY }));
    };

    pointer(close, 'pointerdown', 550, 130);
    expect(capture).not.toHaveBeenCalled();
    pointer(heading, 'pointerdown', 250, 130);
    expect(capture).toHaveBeenCalledWith(1);
    pointer(modal, 'pointermove', 380, 160);
    expect(modal.style.translate).toBe('130px 30px');
    pointer(modal, 'pointermove', 900, 750);
    expect(modal.getBoundingClientRect().right).toBe(800);
    expect(modal.getBoundingClientRect().bottom).toBe(600);
    pointer(modal, 'pointerup', 900, 750);
    pointer(modal, 'pointermove', 320, 150);
    expect(modal.style.translate).toBe('200px 100px');

    click('[data-modal-drag-handle] button');
    expect(element.querySelector('.modal-backdrop')).toBeNull();
    fixture.componentInstance.openPaymentDialog(sessions[2]);
    fixture.detectChanges();
    expect(element.querySelector<HTMLElement>('.confirm-modal')?.style.translate).toBe('');
  });

  it('sorts from column headings and exposes the direction to assistive technology', () => {
    const { element, names, click } = setup();
    expect(names()).toEqual(['Zoé', 'Bob', 'Alice']);
    expect(element.querySelector('th[aria-sort="descending"]')?.textContent).toContain('Début');
    click('th:nth-child(2) button');
    expect(names()).toEqual(['Alice', 'Bob', 'Zoé']);
    expect(element.querySelector('th:nth-child(2)')?.getAttribute('aria-sort')).toBe('ascending');
    click('th:nth-child(2) button');
    expect(names()).toEqual(['Zoé', 'Bob', 'Alice']);
    click('th:nth-child(4) button');
    expect(names()).toEqual(['Alice', 'Zoé', 'Bob']);
    click('th:nth-child(8) button');
    click('th:nth-child(8) button');
    expect(names()).toEqual(['Alice', 'Bob', 'Zoé']);
  });

  it('searches available states, applies a state and restores all states', () => {
    const { fixture, element, names, filter, click } = setup();
    filter();
    const search = element.querySelector<HTMLInputElement>('app-session-state-filter input')!;
    search.value = 'PÁU';
    search.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    const options = element.querySelectorAll('app-session-state-filter .state-options button');
    expect(Array.from(options).map((option) => option.textContent?.trim())).toEqual(['Tous les états', 'Pause']);
    (options[1] as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(names()).toEqual(['Zoé']);
    expect(element.querySelector<HTMLDetailsElement>('details')?.open).toBe(false);
    click('app-session-state-filter summary');
    click('app-session-state-filter .state-options button');
    expect(names()).toHaveLength(3);
  });

  it('keeps the selection when searching states and supports empty searches and Escape', () => {
    const { fixture, element, filter } = setup();
    fixture.componentInstance.currentState.set('Pause');
    filter();
    const search = element.querySelector<HTMLInputElement>('app-session-state-filter input')!;
    search.value = 'inexistant';
    search.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(element.querySelector('[role="status"]')?.textContent).toContain('Aucun état trouvé');
    expect(fixture.componentInstance.currentState()).toBe('Pause');
    search.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    fixture.detectChanges();
    expect(element.querySelector<HTMLDetailsElement>('details')?.open).toBe(false);
    expect(document.activeElement).toBe(element.querySelector('app-session-state-filter summary'));
  });

  it('combines filters reactively and keeps them after reloading sessions', async () => {
    const { fixture, element, names } = setup();
    const page = fixture.componentInstance;
    page.currentFilters.controls.term.setValue('zo');
    page.currentFilters.controls.startedAfter.setValue('2026-11-02T11:30:00Z');
    page.currentState.set('Pause');
    page.sortCurrent('customerName');
    await vi.waitFor(() => expect(page.currentTerm()).toBe('zo'));
    fixture.detectChanges();
    expect(names()).toEqual(['Zoé']);
    current.mockReturnValue(of({ sessions: sessions.map((session) => ({ ...session, paused: false })) }));
    page.reload();
    fixture.detectChanges();
    expect(names()).toEqual([]);
    expect(element.textContent).toContain('Aucune session ne correspond aux filtres.');
    expect(page.currentState()).toBe('Pause');
    expect(page.currentSort()).toEqual({ column: 'customerName', direction: 'asc' });
  });

  it('keeps the expanded detail and row actions attached to the same session after sorting', () => {
    const { fixture, element, click } = setup();
    fixture.componentInstance.expandedSessionIds.set(new Set(['1']));
    fixture.detectChanges();
    click('th:nth-child(2) button');
    const aliceRow = element.querySelector('.detail-row')?.previousElementSibling;
    expect(aliceRow?.querySelector('.client-link')?.textContent?.trim()).toBe('Alice');
    const toggle = aliceRow!.querySelector<HTMLButtonElement>('.detail-toggle')!;
    expect(toggle.textContent).toBe('−');
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    toggle.click();
    fixture.detectChanges();
    expect(element.querySelector('.detail-row')).toBeNull();
    expect(toggle.textContent).toBe('+');
    expect(aliceRow!.lastElementChild?.contains(toggle)).toBe(true);
    expect(element.textContent).not.toContain('Convertir');
  });

  it('updates session states and removes paid rows without recreating the remaining rows', () => {
    const { fixture, element } = setup();
    const page = fixture.componentInstance;
    const aliceSelector = '.session-row[aria-controls="session-detail-1"]';
    const bobSelector = '.session-row[aria-controls="session-detail-3"]';
    const aliceRow = element.querySelector(aliceSelector);

    page.current.update((items) => items.map((item) => item.sessionId === '1' ? { ...item, paused: true } : item));
    fixture.detectChanges();

    expect(element.querySelector(aliceSelector)).toBe(aliceRow);
    expect(aliceRow?.querySelector('.inline-state')?.textContent).toBe('Pause');

    current.mockReturnValueOnce(of({
      sessions: page.current().filter((item) => item.sessionId !== '3').map((item) => ({ ...item })),
    }));
    page.reload();
    fixture.detectChanges();

    expect(element.querySelector(bobSelector)).toBeNull();
    expect(element.querySelector(aliceSelector)).toBe(aliceRow);
  });

  it('searches all clients and selects a subscriber without creating a new customer', async () => {
    customerSearch.mockReturnValue(of(customers));
    const { fixture, element } = setup();
    const page = fixture.componentInstance;
    page.clientForm.controls.customerName.setValue('ali');
    await vi.waitFor(() => expect(customerSearch).toHaveBeenCalledWith('ali'));
    fixture.detectChanges();
    expect(element.querySelectorAll('.customer-option')).toHaveLength(2);
    expect(element.textContent).toContain('Alice Abonnée');
    expect(element.textContent).not.toContain('Abonne existant');
    expect(element.textContent).not.toContain('Nouvel abonne');
    element.querySelectorAll<HTMLButtonElement>('.customer-option')[1].click();
    fixture.detectChanges();
    expect(page.clientForm.controls.customerName.value).toBe('Alice Abonnée');
    page.startClientSession();
    expect(start).toHaveBeenCalledWith({ customerId: '5' });
    expect(page.selectedCustomer()).toBeNull();
  });

  it('shows the client search and filters above the session table', () => {
    const { fixture, element } = setup();
    const controls = element.querySelector('.session-controls')!;
    const filters = controls.querySelector('#current-session-filters')!;
    const toggle = controls.querySelector<HTMLButtonElement>('.filter-toggle')!;

    expect(fixture.componentInstance.showCurrentFilters()).toBe(true);
    expect(controls.querySelector('.client-search-form')).not.toBeNull();
    expect(filters.classList.contains('is-collapsed')).toBe(false);
    expect(controls.nextElementSibling?.querySelector('.current-section .table')).not.toBeNull();

    toggle.click();
    fixture.detectChanges();

    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(filters.hasAttribute('inert')).toBe(true);
    expect(controls.querySelector('.client-search-form')?.closest('[inert]')).toBeNull();
  });

  it('toggles details by clicking session cells and keeps other details open', () => {
    const { fixture, element } = setup();
    const alice = element.querySelector<HTMLElement>('.session-row[aria-controls="session-detail-1"]')!;
    const zoe = element.querySelector<HTMLElement>('.session-row[aria-controls="session-detail-2"]')!;
    (alice.children[2] as HTMLElement).click();
    (zoe.children[3] as HTMLElement).click();
    fixture.detectChanges();
    expect(element.querySelectorAll('.detail-row')).toHaveLength(2);
    expect(alice.getAttribute('aria-expanded')).toBe('true');
    alice.click();
    fixture.detectChanges();
    expect(element.querySelectorAll('.detail-row')).toHaveLength(1);
    expect(fixture.componentInstance.expandedSessionIds().has('2')).toBe(true);
    zoe.querySelector<HTMLButtonElement>('.detail-toggle')!.click();
    fixture.detectChanges();
    expect(element.querySelectorAll('.detail-row')).toHaveLength(0);
  });

  it('keeps customer, pause, stop and payment buttons independent of the row toggle', () => {
    const { fixture, element } = setup();
    const page = fixture.componentInstance;
    const openCustomer = vi.spyOn(page, 'openCustomerModal').mockImplementation(() => {});
    const pause = vi.spyOn(page, 'togglePause').mockImplementation(() => {});
    const stop = vi.spyOn(page, 'stopSession').mockImplementation(() => {});
    const pay = vi.spyOn(page, 'openPaymentDialog').mockImplementation(() => {});
    const alice = element.querySelector<HTMLElement>('.session-row[aria-controls="session-detail-1"]')!;
    const bob = element.querySelector<HTMLElement>('.session-row[aria-controls="session-detail-3"]')!;
    alice.querySelector<HTMLButtonElement>('.client-link')!.click();
    const aliceActions = alice.querySelectorAll<HTMLButtonElement>('.action-cell button');
    aliceActions[0].click();
    aliceActions[1].click();
    Array.from(bob.querySelectorAll<HTMLButtonElement>('.action-cell button')).find((button) => button.textContent?.trim() === 'Payer')!.click();
    fixture.detectChanges();
    expect(openCustomer).toHaveBeenCalledExactlyOnceWith('1');
    expect(pause).toHaveBeenCalledExactlyOnceWith(sessions[0]);
    expect(stop).toHaveBeenCalledExactlyOnceWith(sessions[0]);
    expect(pay).toHaveBeenCalledExactlyOnceWith(sessions[2]);
    expect(page.expandedSessionIds().size).toBe(0);
  });

  it('supports Enter and Space on session rows without consuming nested button keys', () => {
    const { fixture, element } = setup();
    const row = element.querySelector<HTMLElement>('.session-row[aria-controls="session-detail-1"]')!;
    const enter = new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true });
    row.dispatchEvent(enter);
    fixture.detectChanges();
    expect(enter.defaultPrevented).toBe(true);
    expect(row.getAttribute('aria-expanded')).toBe('true');
    const nestedEnter = new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true });
    row.querySelector('.detail-toggle')!.dispatchEvent(nestedEnter);
    fixture.detectChanges();
    expect(nestedEnter.defaultPrevented).toBe(false);
    expect(row.getAttribute('aria-expanded')).toBe('true');
    row.dispatchEvent(new KeyboardEvent('keydown', { key: ' ', bubbles: true, cancelable: true }));
    fixture.detectChanges();
    expect(row.getAttribute('aria-expanded')).toBe('false');
  });

  it('exposes icon sales on the session row without toggling details and keeps the comment compact', () => {
    const { fixture, element } = setup();
    const page = fixture.componentInstance;
    const product = vi.spyOn(page, 'openProductSaleModal').mockImplementation(() => {});
    const subscription = vi.spyOn(page, 'openSubscriptionSaleModal').mockImplementation(() => {});
    const row = element.querySelector<HTMLElement>('.session-row[aria-controls="session-detail-1"]')!;
    const actions = row.querySelectorAll<HTMLButtonElement>('.session-sale-actions button');
    expect(Array.from(actions).map((button) => button.getAttribute('aria-label'))).toEqual(['Vendre un produit', 'Vendre un abonnement']);
    expect(Array.from(actions).map((button) => button.title)).toEqual(['Vendre un produit', 'Vendre un abonnement']);
    expect(row.querySelectorAll('.session-sale-actions svg')).toHaveLength(2);
    actions[0].querySelector('path')!.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    actions[1].click();
    expect(product).toHaveBeenCalledExactlyOnceWith(sessions[0]);
    expect(subscription).toHaveBeenCalledExactlyOnceWith(sessions[0]);
    expect(page.expandedSessionIds().size).toBe(0);
    row.click();
    fixture.detectChanges();
    const detail = element.querySelector<HTMLElement>('#session-detail-1')!;
    expect(detail.textContent).not.toContain('Resume abonnement');
    expect(detail.textContent).not.toContain('Cout connexion');
    expect(detail.querySelector('.session-sale-actions')).toBeNull();
    expect(detail.querySelector<HTMLTextAreaElement>('app-customer-comment textarea')?.rows).toBe(1);
    expect(page.expandedSessionIds().has('1')).toBe(true);
  });

  it('opens several session details independently and preserves them after sorting and refresh', () => {
    const { fixture, element, click } = setup();
    const page = fixture.componentInstance;
    page.toggleDetails(sessions[0]);
    page.toggleDetails(sessions[1]);
    fixture.detectChanges();
    expect(element.querySelectorAll('.detail-row')).toHaveLength(2);
    click('th:nth-child(2) button');
    page.reload();
    fixture.detectChanges();
    expect(element.querySelectorAll('.detail-row')).toHaveLength(2);
    page.toggleDetails(sessions[0]);
    fixture.detectChanges();
    expect(element.querySelectorAll('.detail-row')).toHaveLength(1);
    expect(page.expandedSessionIds().has('2')).toBe(true);
  });

  it('submits the selected subscription once and waits for an actual sale confirmation', () => {
    const { fixture, element, click } = setup();
    const page = fixture.componentInstance;
    const response = new Subject<Sale>();
    subscriptionSale.mockReturnValueOnce(response);
    page.offers.set([{ offerId: 'offer-1', name: 'Forfait', includedMinutes: 60, price: 5, vatRate: 0, status: 'ACTIVE' }]);
    click('.session-row[aria-controls="session-detail-1"] button[aria-label="Vendre un abonnement"]');

    const select = element.querySelector<HTMLSelectElement>('select[formControlName="subscriptionOfferId"]')!;
    const submit = element.querySelector<HTMLButtonElement>('.confirm-modal button[type="submit"]')!;
    expect(submit.disabled).toBe(true);
    select.value = 'offer-1';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    submit.click();
    submit.click();
    fixture.detectChanges();
    expect(subscriptionSale).toHaveBeenCalledExactlyOnceWith({
      customerId: '1', sessionId: '1', subscriptionOfferId: 'offer-1', createDebt: false,
    });
    expect(submit.disabled).toBe(true);

    response.next(null!);
    response.complete();
    fixture.detectChanges();
    expect(page.error()).toContain('Le serveur n’a pas confirmé la vente');
    expect(select.value).toBe('offer-1');
    expect(submit.disabled).toBe(false);

    subscriptionSale.mockReturnValueOnce(of({
      saleId: 'sale-1', customerId: '1', type: 'SUBSCRIPTION', totalAmount: 5, soldAt: '2026-11-02T10:15:00Z', lines: [],
    }));
    submit.click();
    fixture.detectChanges();
    expect(page.saleTargetSession()).toBeNull();
    expect(page.notice()).toBe('Vente d’abonnement enregistrée.');
  });

  it('restores the database grouping choice after leaving the page and applies it to every session', () => {
    const first = setup();
    first.fixture.componentInstance.toggleEntryGrouping(sessions[0]);
    expect(configureDisplayPreference).toHaveBeenCalledExactlyOnceWith(true);
    expect(first.fixture.componentInstance.isEntryGrouping(sessions[1])).toBe(true);
    first.fixture.destroy();

    const reopened = setup();
    const page = reopened.fixture.componentInstance;
    expect(displayPreference).toHaveBeenCalledTimes(2);
    expect(page.isEntryGrouping(sessions[0])).toBe(true);
    expect(page.isEntryGrouping(sessions[1])).toBe(true);
    page.toggleDetails(sessions[0]);
    page.showSeparateEntries(sessions[0]);
    expect(page.isEntryGrouping(sessions[0])).toBe(false);
    expect(page.isEntryGrouping(sessions[1])).toBe(true);
    page.toggleDetails(sessions[0]);
    page.toggleDetails(sessions[0]);
    expect(page.isEntryGrouping(sessions[0])).toBe(true);
    expect(configureDisplayPreference).toHaveBeenCalledTimes(1);
  });

  it('persists an explicit return to separate rows and reloads the choice for a new page', () => {
    persistedPreference = { groupEntries: true };
    const first = setup();
    first.fixture.componentInstance.toggleEntryGrouping(sessions[0]);
    expect(configureDisplayPreference).toHaveBeenCalledExactlyOnceWith(false);
    first.fixture.destroy();
    const reopened = setup();
    expect(reopened.fixture.componentInstance.isEntryGrouping(sessions[0])).toBe(false);
  });

  it('keeps the previous display choice and shows an error when persistence fails', () => {
    const { fixture } = setup();
    const page = fixture.componentInstance;
    configureDisplayPreference.mockReturnValueOnce(throwError(() => new Error('Persistence failed')));
    page.toggleEntryGrouping(sessions[0]);
    expect(page.isEntryGrouping(sessions[0])).toBe(false);
    expect(page.savingGroupingPreference()).toBe(false);
    expect(page.error()).toContain('Enregistrement');
  });

  it('waits for the persisted choice and prevents overlapping preference writes', () => {
    const loading = new Subject<SessionDisplayPreference | null>();
    displayPreference.mockReturnValueOnce(loading);
    const { fixture } = setup();
    const page = fixture.componentInstance;
    page.toggleEntryGrouping(sessions[0]);
    expect(configureDisplayPreference).not.toHaveBeenCalled();
    loading.next(null);
    loading.complete();
    const saving = new Subject<SessionDisplayPreference>();
    configureDisplayPreference.mockReturnValueOnce(saving);
    page.toggleEntryGrouping(sessions[0]);
    expect(page.savingGroupingPreference()).toBe(true);
    page.toggleEntryGrouping(sessions[1]);
    expect(configureDisplayPreference).toHaveBeenCalledTimes(1);
    saving.next({ groupEntries: true });
    saving.complete();
    expect(page.isEntryGrouping(sessions[0])).toBe(true);
    expect(page.isEntryGrouping(sessions[1])).toBe(true);
  });

  it('removes only the selected repeated product purchase and leaves the other row', () => {
    const { fixture, element } = setup();
    const purchases = ['sale-1', 'sale-2'].map((saleId) => ({ saleId, sessionId: '1', type: 'PRODUCTS', label: 'Produit 1', debtLabel: 'Produit 1', soldAt: '2026-11-02T10:02:00Z', totalAmount: 2, openDebt: false }));
    const customer = { ...details('1'), purchases };
    fixture.componentInstance.sessionDetails.set({ '1': customer });
    fixture.componentInstance.expandedSessionIds.set(new Set(['1']));
    fixture.detectChanges();
    expect(element.querySelectorAll('.session-entry .icon-remove')).toHaveLength(2);
    customerGet.mockReturnValue(of({ ...customer, purchases: [purchases[1]] }));

    element.querySelector<HTMLButtonElement>('.session-entry .icon-remove')!.click();
    fixture.detectChanges();

    expect(deletePurchase).toHaveBeenCalledExactlyOnceWith('1', 'sale-1');
    expect(deleteDebt).not.toHaveBeenCalled();
    expect(element.querySelectorAll('.session-entry')).toHaveLength(1);
    expect(fixture.componentInstance.sessionEntries(sessions[0], fixture.componentInstance.sessionDetails()['1'])[0].saleId).toBe('sale-2');
  });

  it('offers the selected purchase or debt and refreshes the session detail', () => {
    const { fixture, element } = setup();
    const page = fixture.componentInstance;
    const date = '2026-11-02T10:02:00Z';
    const purchase = { saleId: 'sale-1', sessionId: '1', type: 'PRODUCTS', label: 'Café', debtLabel: 'Café', soldAt: date, totalAmount: 2, openDebt: false };
    const debt = { debtId: 'debt-1', label: 'Biscuit', amount: 3, status: 'OPEN', createdAt: date, settledAt: null } as const;
    const customer = { ...details('1'), purchases: [purchase], debts: [debt] };
    page.sessionDetails.set({ '1': customer });
    page.expandedSessionIds.set(new Set(['1']));
    customerGet.mockReturnValueOnce(of({ ...customer, purchases: [] }));
    fixture.detectChanges();

    expect(element.querySelectorAll('.session-entry .gift-action svg[aria-hidden="true"]')).toHaveLength(2);
    element.querySelector<HTMLButtonElement>('.session-entry:not(.debt-entry) .gift-action')!.click();
    fixture.detectChanges();

    expect(giftPurchase).toHaveBeenCalledExactlyOnceWith('1', 'sale-1');
    expect(element.querySelector('.session-entry:not(.debt-entry)')).toBeNull();
    customerGet.mockReturnValueOnce(of({ ...customer, purchases: [], debts: [{ ...debt, status: 'GIFT', settledAt: date }] }));
    element.querySelector<HTMLButtonElement>('.debt-entry .gift-action')!.click();
    fixture.detectChanges();

    expect(giftDebt).toHaveBeenCalledExactlyOnceWith('1', 'debt-1');
    expect(element.querySelector('.session-entry')).toBeNull();
  });

  it('stacks purchases and debts without changing business rows and saves only the display preference', () => {
    const { fixture, element } = setup();
    const page = fixture.componentInstance;
    const purchases = [
      { saleId: 'sale-1', quantity: 2, debtId: null }, { saleId: 'sale-2', quantity: 3, debtId: null },
      { saleId: 'sale-3', quantity: 1, debtId: 'debt-3' }, { saleId: 'sale-4', quantity: 2, debtId: 'debt-4' },
    ].map((row) => ({ saleId: row.saleId, debtId: row.debtId, sessionId: '1', type: 'PRODUCTS', label: 'Produit 1',
      debtLabel: 'Produit 1', soldAt: '2026-11-02T10:02:00Z', totalAmount: row.quantity * 2, openDebt: !!row.debtId,
      lines: [{ label: 'Produit 1', quantity: row.quantity, unitPrice: 2, totalPrice: row.quantity * 2 }] }));
    const debts: CustomerDetails['debts'] = [
      { debtId: 'debt-3', label: 'Produit 1', amount: 2, status: 'OPEN', createdAt: '2026-11-02T10:02:00Z', settledAt: null },
      { debtId: 'debt-4', label: 'Produit 1', amount: 4, status: 'OPEN', createdAt: '2026-11-02T10:02:00Z', settledAt: null },
    ];
    const customer = { ...details('1'), purchases, debts };
    page.sessionDetails.set({ '1': customer });
    page.expandedSessionIds.set(new Set(['1']));
    fixture.detectChanges();
    const grouping = element.querySelector<HTMLButtonElement>('.entry-group-toggle')!;
    expect(grouping.getAttribute('aria-pressed')).toBe('false');
    expect(element.querySelectorAll('.session-entry')).toHaveLength(4);
    expect(element.querySelector('.session-entry strong')?.textContent).toContain('2 x Produit 1');
    const originalReads = customerGet.mock.calls.length;

    grouping.click();
    fixture.detectChanges();

    expect(grouping.getAttribute('aria-pressed')).toBe('true');
    expect(element.querySelectorAll('.session-entry')).toHaveLength(2);
    expect(element.querySelector('.session-entry:not(.debt-entry)')?.textContent).toContain('5 x Produit 1');
    expect(element.querySelector('.debt-entry')?.textContent).toContain('3 x Produit 1');
    expect(element.querySelector('.session-entry:not(.debt-entry) .entry-amount')?.textContent).toContain('10.00');
    expect(element.querySelector('.debt-entry .entry-amount')?.textContent).toContain('6.00');
    expect(element.querySelectorAll('.session-entry .icon-remove')).toHaveLength(0);
    expect(deletePurchase).not.toHaveBeenCalled();
    expect(deleteDebt).not.toHaveBeenCalled();
    expect(createDebtFromSale).not.toHaveBeenCalled();
    expect(reattachDebtToSession).not.toHaveBeenCalled();
    expect(customerGet.mock.calls.length).toBe(originalReads);
    expect(configureDisplayPreference).toHaveBeenCalledExactlyOnceWith(true);
    expect(page.sessionDetails()['1'].purchases).toEqual(purchases);
    expect(page.sessionDetails()['1'].debts).toEqual(debts);

    element.querySelector<HTMLButtonElement>('.session-entry .detail-toggle')!.click();
    fixture.detectChanges();
    expect(element.querySelectorAll('.session-entry')).toHaveLength(4);
    expect(element.querySelectorAll('.session-entry .icon-remove')).toHaveLength(4);
    expect(grouping.getAttribute('aria-pressed')).toBe('false');
    expect(page.groupingPreference()?.groupEntries).toBe(true);
    expect(configureDisplayPreference).toHaveBeenCalledTimes(1);
  });

  it('loads missing sale lines from the running API and renders two coffees before grouping matching purchases', () => {
    const purchases = ['coffee-1', 'coffee-2'].map((saleId, index) => ({
      saleId, sessionId: '1', type: 'PRODUCTS', label: 'Café', debtLabel: 'Café',
      soldAt: '2026-11-02T10:02:00Z', totalAmount: index === 0 ? 3 : 1.5, openDebt: false,
    }));
    customerGet.mockReturnValue(of({ ...details('1'), purchases }));
    saleGet.mockImplementation((saleId: string) => {
      const quantity = saleId === 'coffee-1' ? 2 : 1;
      return of({ saleId, customerId: '1', type: 'PRODUCTS', soldAt: '2026-11-02T10:02:00Z',
        totalAmount: quantity * 1.5, lines: [{ label: 'Café', quantity, unitPrice: 1.5, totalPrice: quantity * 1.5 }] });
    });
    const { fixture, element } = setup();
    fixture.componentInstance.toggleDetails(sessions[0]);
    fixture.detectChanges();

    expect(element.querySelectorAll('.session-entry')).toHaveLength(2);
    expect(element.querySelector('.session-entry strong')?.textContent).toContain('2 x Café');
    expect(saleGet).toHaveBeenCalledWith('coffee-1');
    expect(saleGet).toHaveBeenCalledWith('coffee-2');
    element.querySelector<HTMLButtonElement>('.entry-group-toggle')!.click();
    fixture.detectChanges();
    expect(element.querySelectorAll('.session-entry')).toHaveLength(1);
    expect(element.querySelector('.session-entry strong')?.textContent).toContain('3 x Café');
    expect(element.querySelector('.session-entry .entry-amount')?.textContent).toContain('4.50');
  });

  it('unchecks or deletes only the chosen debt among identical purchases and standalone debts', () => {
    const { fixture, element } = setup();
    const purchases = ['sale-1', 'sale-2'].map((saleId, index) => ({ saleId, debtId: `debt-${index + 1}`, sessionId: '1', type: 'PRODUCTS', label: 'Produit 1', debtLabel: 'Produit 1', soldAt: '2026-11-02T10:02:00Z', totalAmount: 2, openDebt: true }));
    const debts: CustomerDetails['debts'] = ['debt-1', 'debt-2', 'debt-3'].map((debtId) => ({ debtId, label: 'Produit 1', amount: 2, status: 'OPEN', createdAt: '2026-11-02T10:02:00Z', settledAt: null }));
    const customer = { ...details('1'), purchases, debts };
    customerGet.mockReturnValue(of(customer));
    const page = fixture.componentInstance;
    page.sessionDetails.set({ '1': customer });
    page.expandedSessionIds.set(new Set(['1']));
    fixture.detectChanges();
    expect(element.querySelectorAll('.session-entry .icon-remove')).toHaveLength(3);
    const row = page.sessionEntries(sessions[0], customer).find((entry) => entry.debtId === 'debt-1')!;
    const checkbox = element.querySelector<HTMLInputElement>('.session-entry .entry-check input')!;
    checkbox.checked = false;
    page.toggleEntryDebt(sessions[0], row, { target: checkbox } as unknown as Event);
    expect(reattachDebtToSession).toHaveBeenCalledExactlyOnceWith('debt-1', '1');
    expect(createDebtFromSale).not.toHaveBeenCalled();

    page.deleteEntry(sessions[0], row);
    expect(deleteDebt).toHaveBeenCalledExactlyOnceWith('1', 'debt-1');
    expect(deletePurchase).not.toHaveBeenCalled();
  });

  it('starts an existing walk-in by id or an unknown customer by name', async () => {
    const { fixture, element } = setup();
    const page = fixture.componentInstance;
    page.selectCustomer(customers[0]);
    fixture.detectChanges();
    expect(element.querySelector('.client-search-form button[type="submit"]')?.textContent?.trim()).toBe('Démarrer une session');
    page.startClientSession();
    expect(start).toHaveBeenLastCalledWith({ customerId: '4' });
    page.clientForm.controls.customerName.setValue('Nouveau Client');
    await vi.waitFor(() => expect(page.searchingCustomers()).toBe(false));
    page.startClientSession();
    expect(start).toHaveBeenLastCalledWith({ customerName: 'Nouveau Client' });
  });

  it('starts two new walk-ins by name even when a subscriber and another walk-in have the same name', async () => {
    const subscriber = { ...customers[1], customerId: '1', name: 'Jean' };
    const walkIn = { ...customers[0], name: 'Jean' };
    current.mockReturnValue(of({ sessions: [{ ...sessions[0], customerName: 'Jean', customerType: 'SUBSCRIBER' }] }));
    customerSearch.mockReturnValueOnce(of([subscriber])).mockReturnValueOnce(of([subscriber, walkIn]));
    const { fixture, element, click } = setup();
    const page = fixture.componentInstance;
    page.clientForm.controls.customerName.setValue(' Jean ');
    page.startClientSession();
    expect(start).not.toHaveBeenCalled();
    await vi.waitFor(() => expect(page.searchingCustomers()).toBe(false));
    fixture.detectChanges();
    expect(element.querySelector<HTMLButtonElement>('.customer-option')?.disabled).toBe(true);
    const submit = '.client-search-form button[type="submit"]';
    expect(element.querySelector(submit)?.textContent?.trim()).toBe('Démarrer une session');
    click(submit);
    expect(start).toHaveBeenNthCalledWith(1, { customerName: 'Jean' });

    page.clientForm.controls.customerName.setValue('Jean');
    await vi.waitFor(() => expect(page.searchingCustomers()).toBe(false));
    fixture.detectChanges();
    expect(element.querySelectorAll('.customer-option')).toHaveLength(2);
    click(submit);
    expect(start).toHaveBeenNthCalledWith(2, { customerName: 'Jean' });
  });

  it('prevents starting an inactive or busy selected customer by id', () => {
    const { fixture } = setup();
    const page = fixture.componentInstance;
    page.selectCustomer({ ...customers[0], customerId: '1' });
    page.startClientSession();
    expect(start).not.toHaveBeenCalled();
    page.selectCustomer({ ...customers[0], status: 'INACTIVE' });
    page.startClientSession();
    expect(start).not.toHaveBeenCalled();
    page.current.set([{ ...sessions[0], endedAt: '2026-11-02T12:00:00Z', paid: true }]);
    page.selectCustomer({ ...customers[0], customerId: '1' });
    page.startClientSession();
    expect(start).toHaveBeenCalledWith({ customerId: '1' });
  });

  it('ignores stale autocomplete responses after another name is typed', async () => {
    const first = new Subject<Customer[]>();
    const second = new Subject<Customer[]>();
    customerSearch.mockReturnValueOnce(first).mockReturnValueOnce(second);
    const { fixture } = setup();
    const page = fixture.componentInstance;
    page.clientForm.controls.customerName.setValue('ali');
    await vi.waitFor(() => expect(customerSearch).toHaveBeenCalledWith('ali'));
    page.clientForm.controls.customerName.setValue('bob');
    await vi.waitFor(() => expect(customerSearch).toHaveBeenCalledWith('bob'));
    second.next([customers[1]]);
    first.next([customers[0]]);
    expect(page.customerResults()).toEqual([customers[1]]);
  });
});
