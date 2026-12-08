import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { LoginRequest, OnboardingStatus } from '../models/Onboarding.models';

// The session lives in an HttpOnly cookie that the browser sends by itself, so
// nothing here stores or reads a token.
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);

  login(request: LoginRequest): Observable<OnboardingStatus> {
    return this.http.post<OnboardingStatus>('/api/auth/login', request);
  }

  logout(): Observable<void> {
    return this.http.post<void>('/api/auth/logout', {});
  }

  // 401 when there is no session: the visitor is new, start at step 1.
  getOnboardingStatus(): Observable<OnboardingStatus> {
    return this.http.get<OnboardingStatus>('/api/onboarding/status');
  }

  // 409 once identity documents exist.
  cancelRegistration(): Observable<void> {
    return this.http.delete<void>('/api/onboarding');
  }
}