import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import type { VatReport, VatReportRow } from '../models/vat-report.models';
import { VatReportApiService } from '../services/vat-report-api.service';
import { VatPageComponent } from './vat-page.component';

describe('VatPageComponent', () => {
  it('exports the applied filters while paginating the report on screen', () => {
    const row: VatReportRow = {
      purchaseDate: '12/08/2026 10:00', customerName: 'Élise', label: 'Café', type: 'PRODUCTS',
      category: 'Boissons', quantity: 1, purchaseAmount: 1.20, vatAmount: 0.24, reconstructed: false,
    };
    const report: VatReport = {
      rows: Array.from({ length: 28 }, () => row), categories: ['Boissons'],
      purchaseTotal: 33.60, vatTotal: 6.72, missingVatCount: 0,
    };
    const search = vi.fn(() => of(report));
    const pdf = vi.fn(() => of(new Blob(['%PDF'], { type: 'application/pdf' })));
    const createUrl = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:vat-report');
    const downloadLink = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    try {
      TestBed.configureTestingModule({
        imports: [VatPageComponent],
        providers: [{ provide: VatReportApiService, useValue: { search, pdf } }],
      });
      const fixture = TestBed.createComponent(VatPageComponent);
      const page = fixture.componentInstance;
      page.filters.setValue({
        startDate: '2026-08-12', endDate: '2026-08-13', type: 'PRODUCTS', item: ' Café ', category: 'Boissons', customer: '',
      });
      page.load();
      page.page.set(2);
      page.filters.controls.category.setValue('Autre catégorie');
      fixture.detectChanges();

      expect(page.visibleRows()).toHaveLength(3);
      expect(fixture.nativeElement.textContent).toContain('6.72 EUR');
      fixture.nativeElement.querySelector('.hero-actions button:last-child').click();
      expect(pdf).toHaveBeenCalledWith(expect.objectContaining({ category: 'Boissons', item: 'Café' }));
      expect(downloadLink).toHaveBeenCalledTimes(1);
    } finally {
      downloadLink.mockRestore();
      createUrl.mockRestore();
    }
  });
});
