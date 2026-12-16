import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { debounce, email, form, FormField, maxLength, minLength, required } from '@angular/forms/signals';
import { LoginForm } from '../../models/Authentication.models';
import { AuthService } from '../../services/auth-service';

@Component({
  selector: 'app-loginform',
  imports: [FormField],
  templateUrl: './authform.html',
})
export class AuthFormComponent {
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  protected readonly submitting = signal(false);
  protected readonly submitAttempted = signal(false);
  protected readonly submitError = signal<string | null>(null);

  loginModel = signal<LoginForm>({
    email: '',
    password: '',
  });

  loginForm = form(this.loginModel, schemaPath => {
    debounce(schemaPath.email, 500);
    required(schemaPath.email);
    email(schemaPath.email);
    required(schemaPath.password);
    minLength(schemaPath.password, 8);
    maxLength(schemaPath.password, 128);
  });

  onSubmit(event: Event) {
    event.preventDefault();
    this.submitAttempted.set(true);
    this.submitError.set(null);

    if (this.loginForm().invalid() || this.submitting()) {
      return;
    }

    this.submitting.set(true);
    this.authService.login({
      email: this.loginForm.email().value(),
      password: this.loginForm.password().value(),
    }).subscribe({
      next: status => {
        this.submitting.set(false);
        if (status.nextStep === 'COMPLETE') {
          this.router.navigateByUrl(this.safeReturnUrl() ?? '/');
          return;
        }
        // Registration isn't finished. The register page asks the server where the
        // customer stopped (the session cookie is set now) and opens that step.
        this.router.navigateByUrl('/register');
      },
      error: (error: HttpErrorResponse) => {
        this.submitting.set(false);
        this.loginForm.password().value.set('');
        this.submitError.set(this.messageFor(error));
      },
    });
  }

  private messageFor(error: HttpErrorResponse): string {
    switch (error.status) {
      case 401:
        return 'Invalid email or password.';
      case 423:
      case 429:
        return 'Too many failed attempts. Please wait a few minutes and try again.';
      case 0:
        return "We couldn't reach Snailpay. Check your connection and try again.";
      default:
        return 'Something went wrong. Please try again.';
    }
  }

  // Only follow internal paths. Otherwise ?returnUrl=https://evil.example makes the login an open redirect.
  private safeReturnUrl(): string | null {
    const url = this.route.snapshot.queryParamMap.get('returnUrl');
    return url && url.startsWith('/') && !url.startsWith('//') && !url.includes('\\') ? url : null;
  }
}