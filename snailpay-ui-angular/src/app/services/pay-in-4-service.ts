import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  PaymentMethodView,
  ResultResponse,
  ScreenResponse,
  SubmitRequest,
} from '../models/PayIn4.models';

// The customer comes from the session cookie; nothing here sends an id.
@Injectable({ providedIn: 'root' })
export class PayIn4Service {
  private readonly http = inject(HttpClient);

  // 401 not signed in, 403 someone else's checkout, 404 unknown link, 410 expired.
  getCheckout(token: string): Observable<ScreenResponse> {
    return this.http.get<ScreenResponse>(`/api/pay-in-4/checkouts/${encodeURIComponent(token)}`);
  }

  submit(request: SubmitRequest): Observable<ResultResponse> {
    return this.http.post<ResultResponse>('/api/pay-in-4/requests', request);
  }

  getRequest(requestId: string): Observable<ResultResponse> {
    return this.http.get<ResultResponse>(`/api/pay-in-4/requests/${encodeURIComponent(requestId)}`);
  }

  // DEV ONLY (backend answers 404 outside the dev profile).
  devApproveMe(): Observable<void> {
    return this.http.post<void>('/api/dev/customers/me/approve', {});
  }

  devAddTestCards(): Observable<PaymentMethodView[]> {
    return this.http.post<PaymentMethodView[]>('/api/dev/payment-methods/test-cards', {});
  }
}
