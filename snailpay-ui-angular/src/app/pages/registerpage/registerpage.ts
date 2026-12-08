import { Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { WizardComponent } from '../../components/wizard/wizard';
import { KycStepComponent } from '../../components/kyc-step/kyc-step';
import { WizardStep } from '../../models/Wizard.models';
import { RegistrationStateService } from '../../services/registration-state-service';
import { PersonalInfoStepComponent } from '../../components/personal-info-step/personal-info-step';
import { PhoneVerificationStep } from '../../components/phone-verification-step/phone-verification-step';
import { VerifyEmailStepComponent } from '../../components/verify-email-step/verify-email-step';
import { AuthService } from '../../services/auth-service';
import { HttpErrorResponse } from '@angular/common/http';
import { ONBOARDING_STEP_INDEX } from '../../models/Onboarding.models';

@Component({
  selector: 'app-registerpage',
  imports: [WizardComponent],
  providers: [RegistrationStateService],
  templateUrl: './registerpage.html',
})
export class RegisterPage {
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  protected readonly registrationStateService = inject(RegistrationStateService);

  protected readonly loaded = signal(false);
  protected readonly startIndex = signal(0);
  protected readonly wizardKey = signal(0);
  protected readonly cancelling = signal(false);
  protected readonly cancelError = signal<string | null>(null);

  protected readonly steps: readonly WizardStep[] = [
    { id: 'personal-info', component: PersonalInfoStepComponent, label: 'General Information' },
    { id: 'verify-email', component: VerifyEmailStepComponent, label: 'Email Verification' },
    { id: 'phone-verification', component: PhoneVerificationStep, label: 'Phone Verification' },
    { id: 'kyc', component: KycStepComponent, label: 'Additional Information' },
  ];

  constructor() {
    this.authService.getOnboardingStatus().subscribe({
      next: status => {
        if (status.nextStep === 'COMPLETE') {
          this.router.navigateByUrl('/');   // onboarding is finished: send them to your app
          return;
        }
        this.registrationStateService.customer.set(status);
        this.registrationStateService.emailVerified.set(status.emailVerified);
        this.registrationStateService.phoneVerified.set(status.phoneVerified);
        this.startIndex.set(ONBOARDING_STEP_INDEX[status.nextStep]);
        this.loaded.set(true);
      },
      error: () => this.loaded.set(true),   // 401: new visitor, start at step 1
    });
  }

  protected startOver(): void {
    if (!confirm('Delete this registration and start over? This cannot be undone.')) {
      return;
    }
    this.cancelling.set(true);
    this.cancelError.set(null);

    this.authService.cancelRegistration().subscribe({
      next: () => {
        this.cancelling.set(false);
        this.registrationStateService.customer.set(null);
        this.registrationStateService.emailVerified.set(false);
        this.registrationStateService.phoneVerified.set(false);
        this.startIndex.set(0);
        this.wizardKey.update(key => key + 1);
      },
      error: (error: HttpErrorResponse) => {
        this.cancelling.set(false);
        this.cancelError.set(
          error.status === 409
            ? 'This registration already has identity information, so it can\'t be deleted here. Please contact support.'
            : 'Could not delete the registration. Please try again.'
        );
      },
    });
  }

  protected onCompleted(): void {
    this.router.navigate(['/']);
  }
}