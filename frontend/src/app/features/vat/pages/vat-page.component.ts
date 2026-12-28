import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';

import { ResultMessageDirective } from '../../../shared/directives/result-message.directive';
import type { VatPurchaseType, VatReport, VatReportFilters } from '../models/vat-report.models';
import { VatReportApiService } from '../services/vat-report-api.service';

@Component({
  selector: 'app-vat-page',
  imports: [CommonModule, ReactiveFormsModule, ResultMessageDirective],
  templateUrl: './vat-page.component.html',
  styleUrl: './vat-page.component.css',
})
export class VatPageComponent {
  private readonly api = inject(VatReportApiService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly purchaseTypes: Record<VatPurchaseType, string> = {
    PRODUCTS: 'Produit',
    SUBSCRIPTION: 'Abonnement',
    CONNECTION_TIME: 'Temps de connexion',
  };
  readonly filters = this.fb.group({
    startDate: '',
    endDate: '',
    type: this.fb.control<VatPurchaseType | ''>(''),
    item: '',
    category: '',
    customer: '',
  });
  readonly appliedFilters = signal<VatReportFilters | null>(null);
  readonly report = signal<VatReport | null>(null);
  readonly showFilters = signal(false);
  readonly loading = signal(false);
  readonly exporting = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  readonly page = signal(1);
  readonly rowsPerPage = signal(25);
  readonly totalPages = computed(() => Math.max(1, Math.ceil((this.report()?.rows.length ?? 0) / this.rowsPerPage())));
  readonly visibleRows = computed(() => {
    const first = (this.page() - 1) * this.rowsPerPage();
    return this.report()?.rows.slice(first, first + this.rowsPerPage()) ?? [];
  });

  constructor() {
    this.load();
  }

  load(): void {
    if (this.loading()) {
      return;
    }
    const draft = this.filters.getRawValue();
    const filters = { ...draft, item: draft.item.trim(), customer: draft.customer.trim() };
    this.error.set('');
    this.success.set('');
    if (filters.startDate && filters.endDate && filters.endDate < filters.startDate) {
      this.error.set('La date de fin doit être égale ou postérieure à la date de début.');
      return;
    }

    this.loading.set(true);
    this.api.search(filters).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (report) => {
        this.report.set(report);
        this.appliedFilters.set(filters);
        this.page.set(1);
        this.loading.set(false);
      },
      error: (error: HttpErrorResponse) => {
        this.error.set(error.error?.message ?? 'Chargement du rapport de TVA impossible.');
        this.loading.set(false);
      },
    });
  }

  updateRowsPerPage(value: string): void {
    this.rowsPerPage.set(Number(value));
    this.page.set(1);
  }

  resetFilters(): void {
    this.filters.reset();
    this.load();
  }

  exportPdf(): void {
    const filters = this.appliedFilters();
    if (!filters || !this.report()?.rows.length || this.loading() || this.exporting()) {
      return;
    }

    this.error.set('');
    this.success.set('');
    this.exporting.set(true);
    this.api.pdf(filters).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (file) => {
        const url = URL.createObjectURL(file);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'rapport-tva.pdf';
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 0);
        this.exporting.set(false);
        this.success.set('Rapport PDF téléchargé.');
      },
      error: () => {
        this.error.set('Génération du rapport PDF impossible.');
        this.exporting.set(false);
      },
    });
  }
}
