// Mirrors the backend DTOs. All money is in cents; dates are 'yyyy-MM-dd'.
export type ResultOutcome =
  | 'ACCEPTED'
  | 'PROCESSING'
  | 'DECLINED'
  | 'PENDING_REVIEW'
  | 'FAILED_PAYMENT'
  | 'SCHEDULE_CHANGED'
  | 'NOT_ELIGIBLE'
  | 'INVALID_PAYMENT_METHOD';

export type BlockerAction = 'ONBOARDING' | 'ADD_PAYMENT_METHOD' | 'RETURN_TO_STORE' | 'NONE';

export interface CheckoutItem {
  name: string;
  quantity: number;
  unitPriceCents: number;
}

export interface CheckoutView {
  checkoutId: string;
  merchantName: string;
  description: string;
  amountCents: number;
  currency: string;
  items: CheckoutItem[];
  expiresAt: string;
}

export interface ScheduledInstallment {
  number: number;
  dueDate: string;
  amountCents: number;
}

export interface ScheduleView {
  version: string;
  installments: ScheduledInstallment[];
}

export interface EligibilityBlocker {
  code: string;
  message: string;
  action: BlockerAction;
}

export interface Eligibility {
  eligible: boolean;
  availableCents: number;
  blockers: EligibilityBlocker[];
}

export interface PaymentMethodView {
  id: string;
  brand: string;
  last4: string;
  expMonth: number;
  expYear: number;
  defaultMethod: boolean;
}

export interface TermsView {
  planTermsVersion: string;
  paymentAuthorizationVersion: string;
  lenderName: string;
}

export interface ResultResponse {
  outcome: ResultOutcome;
  requestId: string | null;
  message: string;
  reasons: string[];
  schedule: ScheduleView | null;
  retryable: boolean;
  returnUrl: string | null;
}

export interface ScreenResponse {
  checkout: CheckoutView;
  eligibility: Eligibility;
  schedule: ScheduleView;
  paymentMethods: PaymentMethodView[];
  terms: TermsView;
  existingResult: ResultResponse | null;
}

export interface SubmitRequest {
  token: string;
  paymentMethodId: string;
  scheduleVersion: string;
  acceptPlanTerms: boolean;
  authorizeRecurringPayments: boolean;
  idempotencyKey: string;
}

// What the customer fills in. A class with defaults, so `new PayIn4FormModel()` is the empty form.
export class PayIn4FormModel {
  paymentMethodId = '';
  acceptPlanTerms = false;
  authorizeRecurringPayments = false;
}
