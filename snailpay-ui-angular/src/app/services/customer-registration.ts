import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  CustomerRegistrationRequest,
  CustomerRegistrationResponse,
} from '../models/Registration.models';

@Injectable({
  providedIn: 'root',
})
export class CustomerRegistrationService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api';

  createCustomer(request: CustomerRegistrationRequest): Observable<CustomerRegistrationResponse> {
    return this.http.post<CustomerRegistrationResponse>(`${this.baseUrl}/customers`, request);
  }

  sendEmailVerification(externalId: string): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/customers/${externalId}/email-verification/send`, {});
  }

  checkVerificationStatus(
    externalId: string,
  ): Observable<{ emailVerified: boolean; phoneVerified: boolean }> {
    return this.http.get<{ emailVerified: boolean; phoneVerified: boolean }>(
      `${this.baseUrl}/${externalId}/verification-status`,
    );
  }

  sendPhoneVerificationCode(externalId: string): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/phone-verification/${externalId}/send`, {});
  }

  verifyPhoneCode(externalId: string, code: string): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/phone-verification/${externalId}/verify`, { code });
  }

  confirmEmail(token: string): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/email-verification/confirm`, { token });
  }
}
