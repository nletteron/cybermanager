import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';

import { environment } from '../../../../environments/environment';
import type { DayCustomer, MonitoringCustomerDetail, MonitoringPeriod, VatActivity } from '../models/monitoring.models';

@Injectable({ providedIn: 'root' })
export class MonitoringApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.usersApiUrl}/day-monitoring/customers`;

  customers({ startDate, endDate }: MonitoringPeriod, includeCollections = false) {
    return this.http.get<DayCustomer[]>(this.baseUrl, { params: { startDate, endDate, includeCollections } });
  }

  customer(customerId: string, { startDate, endDate }: MonitoringPeriod) {
    return this.http.get<MonitoringCustomerDetail>(`${this.baseUrl}/${customerId}`, { params: { startDate, endDate } });
  }

  vat({ startDate, endDate }: MonitoringPeriod) {
    return this.http.get<VatActivity[]>(`${this.baseUrl}/vat`, { params: { startDate, endDate } });
  }
}
