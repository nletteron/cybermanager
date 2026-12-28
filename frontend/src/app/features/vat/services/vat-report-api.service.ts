import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';

import { environment } from '../../../../environments/environment';
import type { VatReport, VatReportFilters } from '../models/vat-report.models';

@Injectable({ providedIn: 'root' })
export class VatReportApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.usersApiUrl}/vat`;

  search(filters: VatReportFilters) {
    return this.http.get<VatReport>(this.baseUrl, { params: this.params(filters) });
  }

  pdf(filters: VatReportFilters) {
    return this.http.get(`${this.baseUrl}/pdf`, { params: this.params(filters), responseType: 'blob' });
  }

  private params(filters: VatReportFilters): HttpParams {
    let params = new HttpParams();
    for (const [field, value] of Object.entries(filters)) {
      if (value) {
        params = params.set(field, value);
      }
    }
    return params;
  }
}
