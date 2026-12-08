import { CustomerRegistrationResponse } from './Registration.models';

export type OnboardingStep = 'VERIFY_EMAIL' | 'VERIFY_PHONE' | 'KYC' | 'COMPLETE';

// Same shape as the registration response plus where the customer left off, so a
// resumed wizard can store it in RegistrationStateService.customer unchanged.
export interface OnboardingStatus extends CustomerRegistrationResponse {
  emailVerified: boolean;
  phoneVerified: boolean;
  nextStep: OnboardingStep;
}

export interface LoginRequest {
  email: string;
  password: string;
}

// Position of each unfinished step in the register page's `steps` array:
// 0 personal info, 1 email, 2 phone, 3 KYC. Change this if you reorder the steps.
export const ONBOARDING_STEP_INDEX: Record<Exclude<OnboardingStep, 'COMPLETE'>, number> = {
  VERIFY_EMAIL: 1,
  VERIFY_PHONE: 2,
  KYC: 3,
};