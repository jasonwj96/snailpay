import { Component, computed, inject, signal } from '@angular/core';
import { email, form, FormField, maxLength, pattern, required } from '@angular/forms/signals';
import {
  CustomerRegistrationRequest,
  PASSWORD_MAX_LENGTH,
  PASSWORD_MIN_LENGTH,
  PersonalInfoFormModel,
} from '../../models/Registration.models';
import { CustomerRegistrationService } from '../../services/customer-registration';
import { WizardComponent } from '../wizard/wizard';
import { RegistrationStateService } from '../../services/registration-state-service';

@Component({
  selector: 'app-personal-info-step',
  imports: [FormField],
  templateUrl: './personal-info-step.html',
})
export class PersonalInfoStepComponent {
  private readonly wizard = inject(WizardComponent);
  private readonly registrationStateService = inject(RegistrationStateService);
  private readonly registrationService = inject(CustomerRegistrationService);

  protected readonly submitting = signal(false);
  protected readonly submitError = signal<string | null>(null);
  protected readonly submitAttempted = signal(false);

  protected readonly suffixOptions = ['Jr.', 'Sr.', 'II', 'III', 'IV', 'V'];

  protected readonly model = signal(new PersonalInfoFormModel());

  protected readonly personalInfoForm = form(this.model, (schemaPath) => {
    required(schemaPath.email, { message: 'Email is required' });
    email(schemaPath.email, { message: 'Enter a valid email address' });

    required(schemaPath.phone, { message: 'Phone number is required' });
    pattern(schemaPath.phone, /^\+[1-9]\d{6,14}$/, {
      message: 'Enter a valid phone number in international format, e.g. +50761234567',
    });

    required(schemaPath.firstName, { message: 'First name is required' });
    maxLength(schemaPath.firstName, 255);

    maxLength(schemaPath.middleName, 255);

    required(schemaPath.lastName, { message: 'Last name is required' });
    maxLength(schemaPath.lastName, 255);

    maxLength(schemaPath.secondLastName, 255);

    required(schemaPath.dateOfBirth, { message: 'Date of birth is required' });
  });

  // Password rules in one computed, shown after the first submit attempt.
  protected readonly passwordErrors = computed<{ password?: string; confirmPassword?: string }>(
    () => {
      const { password, confirmPassword } = this.model();
      const errors: { password?: string; confirmPassword?: string } = {};

      if (password.length === 0) {
        errors.password = 'Password is required';
      } else if (password.length < PASSWORD_MIN_LENGTH) {
        errors.password = `Use at least ${PASSWORD_MIN_LENGTH} characters`;
      } else if (password.length > PASSWORD_MAX_LENGTH) {
        errors.password = `Use at most ${PASSWORD_MAX_LENGTH} characters`;
      }

      if (confirmPassword.length === 0) {
        errors.confirmPassword = 'Confirm your password';
      } else if (confirmPassword !== password) {
        errors.confirmPassword = 'Passwords do not match';
      }

      return errors;
    },
  );

  protected onSubmit(event: Event): void {
    event.preventDefault();
    this.submitAttempted.set(true);

    const hasPasswordErrors = Object.keys(this.passwordErrors()).length > 0;
    if (this.submitting() || !this.personalInfoForm().valid() || hasPasswordErrors) {
      return;
    }

    this.submitting.set(true);
    this.submitError.set(null);

    const { middleName, secondLastName, suffix, confirmPassword, ...rest } = this.model();
    const request: CustomerRegistrationRequest = {
      ...rest,
      middleName: middleName || undefined,
      secondLastName: secondLastName || undefined,
      suffix: suffix || undefined,
    };

    this.registrationService.createCustomer(request).subscribe({
      next: (response) => {
        this.submitting.set(false);
        this.model.set(new PersonalInfoFormModel());
        this.registrationStateService.customer.set(response);
        this.wizard.goToNextStep();
      },
      error: () => {
        this.submitting.set(false);
        this.submitError.set('Something went wrong. Please check your details and try again.');
      },
    });
  }
}
