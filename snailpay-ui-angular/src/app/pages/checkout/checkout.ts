import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  computed,
  inject,
  isDevMode,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormField, form } from '@angular/forms/signals';
import { ActivatedRoute, Router } from '@angular/router';
import { timer } from 'rxjs';
import { switchMap, takeWhile } from 'rxjs/operators';
import {
  EligibilityBlocker,
  PayIn4FormModel,
  ResultResponse,
  ScreenResponse,
  ScheduleView,
} from '../../models/PayIn4.models';
import { PayIn4Service } from '../../services/pay-in-4-service';

type PageState = 'LOADING' | 'READY' | 'NOT_FOUND' | 'EXPIRED' | 'WRONG_ACCOUNT' | 'ERROR';

const POLL_MS = 2000;
const POLL_LIMIT = 30; // about a minute, then "still working" stays on screen

@Component({
  selector: 'app-checkout',
  imports: [CurrencyPipe, DatePipe, FormField],
  templateUrl: './checkout.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CheckoutPage implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly payIn4Service = inject(PayIn4Service);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly devMode = isDevMode();

  private token = '';

  protected readonly state = signal<PageState>('LOADING');
  protected readonly screen = signal<ScreenResponse | null>(null);
  protected readonly result = signal<ResultResponse | null>(null);
  protected readonly submitting = signal(false);
  protected readonly submitted = signal(false); // errors show after the first attempt
  protected readonly serverError = signal<string | null>(null);
  protected readonly devMessage = signal<string | null>(null);

  // The schedule the customer is looking at. Replaced when the server says it changed.
  protected readonly schedule = signal<ScheduleView | null>(null);

  protected readonly model = signal(new PayIn4FormModel());
  protected readonly checkoutForm = form(this.model);

  // One key per attempt. Replaced after any answer that isn't final, so a retry is a new attempt.
  private idempotencyKey = crypto.randomUUID();

  protected readonly blockers = computed<EligibilityBlocker[]>(() => this.screen()?.eligibility.blockers ?? []);
  protected readonly needsOnboarding = computed(() => this.blockers().some((b) => b.action === 'ONBOARDING'));
  protected readonly needsCard = computed(() => this.blockers().some((b) => b.action === 'ADD_PAYMENT_METHOD'));
  protected readonly canPay = computed(() => this.screen()?.eligibility.eligible === true);

  protected readonly errors = computed(() => {
    const m = this.model();
    return {
      paymentMethodId: m.paymentMethodId ? '' : 'Choose a card to pay with.',
      acceptPlanTerms: m.acceptPlanTerms ? '' : 'Please agree to the plan terms.',
      authorizeRecurringPayments: m.authorizeRecurringPayments
        ? ''
        : 'Please authorize the automatic payments.',
    };
  });
  protected readonly isValid = computed(() => Object.values(this.errors()).every((e) => e === ''));

  protected readonly finished = computed(() => {
    const r = this.result();
    return r !== null && r.outcome !== 'PROCESSING';
  });

  ngOnInit(): void {
    this.token = this.route.snapshot.paramMap.get('token') ?? '';
    this.load();
  }

  protected dollars(cents: number): number {
    return cents / 100;
  }

  protected load(): void {
    this.state.set('LOADING');
    this.payIn4Service.getCheckout(this.token).subscribe({
      next: (screen) => this.applyScreen(screen),
      error: (e: HttpErrorResponse) => this.handleLoadError(e),
    });
  }

  private applyScreen(screen: ScreenResponse): void {
    this.screen.set(screen);
    this.schedule.set(screen.schedule);
    const defaultCard = screen.paymentMethods.find((m) => m.defaultMethod) ?? screen.paymentMethods[0];
    if (defaultCard && !this.model().paymentMethodId) {
      this.checkoutForm.paymentMethodId().value.set(defaultCard.id);
    }
    this.state.set('READY');
    const existing = screen.existingResult;
    if (existing) {
      this.showResult(existing);
    }
  }

  private handleLoadError(e: HttpErrorResponse): void {
    switch (e.status) {
      case 401:
        // Internal path only; the login page must check this too.
        this.router.navigate(['/login'], { queryParams: { returnUrl: `/checkout/${this.token}` } });
        return;
      case 403:
        this.state.set('WRONG_ACCOUNT');
        return;
      case 404:
        this.state.set('NOT_FOUND');
        return;
      case 410:
        this.state.set('EXPIRED');
        return;
      default:
        this.state.set('ERROR');
    }
  }

  protected pay(): void {
    this.submitted.set(true);
    this.serverError.set(null);
    const screen = this.screen();
    const schedule = this.schedule();
    if (!this.isValid() || this.submitting() || !screen || !schedule) {
      return;
    }
    const m = this.model();
    this.submitting.set(true);
    this.payIn4Service
      .submit({
        token: this.token,
        paymentMethodId: m.paymentMethodId,
        scheduleVersion: schedule.version,
        acceptPlanTerms: m.acceptPlanTerms,
        authorizeRecurringPayments: m.authorizeRecurringPayments,
        idempotencyKey: this.idempotencyKey,
      })
      .subscribe({
        next: (result) => {
          this.submitting.set(false);
          this.handleResult(result);
        },
        error: (e: HttpErrorResponse) => {
          this.submitting.set(false);
          // Same key on purpose: if the request did reach the server, retrying returns that answer.
          this.serverError.set(this.messageFor(e));
          if (e.status === 401) {
            this.router.navigate(['/login'], { queryParams: { returnUrl: `/checkout/${this.token}` } });
          }
        },
      });
  }

  private handleResult(result: ResultResponse): void {
    if (result.outcome === 'SCHEDULE_CHANGED' && result.schedule) {
      // The customer must see the new dates before agreeing again.
      this.schedule.set(result.schedule);
      this.checkoutForm.acceptPlanTerms().value.set(false);
      this.checkoutForm.authorizeRecurringPayments().value.set(false);
      this.submitted.set(false);
      this.serverError.set(result.message);
      this.idempotencyKey = crypto.randomUUID();
      return;
    }
    if (result.outcome === 'INVALID_PAYMENT_METHOD') {
      this.serverError.set(result.message);
      this.idempotencyKey = crypto.randomUUID();
      this.load();
      return;
    }
    if (result.outcome === 'NOT_ELIGIBLE') {
      this.serverError.set(result.message);
      this.load();
      return;
    }
    this.showResult(result);
  }

  private showResult(result: ResultResponse): void {
    this.result.set(result);
    if (result.outcome === 'PROCESSING' && result.requestId) {
      this.poll(result.requestId);
      return;
    }
    if (result.outcome === 'FAILED_PAYMENT') {
      // Not final: the customer can pick another card and try again as a new attempt.
      this.idempotencyKey = crypto.randomUUID();
    }
    if (result.outcome === 'ACCEPTED' && result.returnUrl) {
      const url = result.returnUrl;
      timer(4000)
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe(() => this.goToStore(url));
    }
  }

  private poll(requestId: string): void {
    timer(POLL_MS, POLL_MS)
      .pipe(
        takeWhile((n) => n < POLL_LIMIT),
        switchMap(() => this.payIn4Service.getRequest(requestId)),
        takeWhile((r) => r.outcome === 'PROCESSING', true),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (r) => {
          if (r.outcome !== 'PROCESSING') {
            this.showResult(r);
          }
        },
        error: () => this.serverError.set('We lost the connection. Refresh this page to see where your payment stands.'),
      });
  }

  protected tryAgain(): void {
    this.result.set(null);
    this.load();
  }

  protected goToStore(url: string | null = this.result()?.returnUrl ?? null): void {
    if (url) {
      window.location.href = url;
    }
  }

  protected returnToStore(): void {
    this.goToStore();
  }

  protected goToOnboarding(): void {
    this.router.navigate(['/register']);
  }

  protected fixBlocker(): void {
    if (this.needsOnboarding()) {
      this.goToOnboarding();
    }
  }

  // ---- dev only (the buttons are hidden outside dev mode; the backend refuses the calls anyway) ----
  protected devApprove(): void {
    this.payIn4Service.devApproveMe().subscribe({
      next: () => {
        this.devMessage.set('Account approved.');
        this.load();
      },
      error: () => this.devMessage.set('Could not approve (is the backend running with the dev profile?).'),
    });
  }

  protected devAddCards(): void {
    this.payIn4Service.devAddTestCards().subscribe({
      next: () => {
        this.devMessage.set('Test cards added: 4242 succeeds, 0002 declines, 0341 times out.');
        this.load();
      },
      error: () => this.devMessage.set('Could not add test cards.'),
    });
  }

  private messageFor(e: HttpErrorResponse): string {
    switch (e.status) {
      case 0:
        return "We couldn't reach Snailpay. Check your connection and press Pay again.";
      case 409:
        return 'This order already has a payment plan in progress.';
      case 410:
        return 'This checkout has expired. Go back to the store and start again.';
      case 429:
        return "You've tried too many times. Please wait a while and try again.";
      case 422:
        return 'Please check the form and try again.';
      default:
        return 'Something went wrong. Please try again.';
    }
  }
}
