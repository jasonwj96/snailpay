export type VerificationState = 'NOT_STARTED' | 'SENDING' | 'SENT' | 'VERIFIED' | 'FAILED';

export type CustomerStatus = 'PENDING' | 'ACTIVE' | 'SUSPENDED' | 'LOCKED' | 'CLOSED';
export type KycStatus = 'NOT_STARTED' | 'PENDING' | 'VERIFIED' | 'FAILED' | 'REQUIRES_REVIEW';

export const PASSWORD_MIN_LENGTH = 12;
export const PASSWORD_MAX_LENGTH = 128;

export interface CustomerRegistrationRequest {
  email: string;
  phone: string;
  firstName: string;
  middleName: string | undefined;
  lastName: string;
  secondLastName: string | undefined;
  suffix: string | undefined;
  dateOfBirth: string;
}

export interface CustomerRegistrationResponse {
  email: string;
  externalId: string;
  status: CustomerStatus;
  kycStatus: KycStatus;
  createdAt: string;
  updatedAt: string;
}

export class PersonalInfoFormModel {
  email = '';
  phone = '';
  firstName = '';
  middleName = '';
  lastName = '';
  secondLastName = '';
  suffix = '';
  dateOfBirth = '';
  password = '';
  confirmPassword = '';
}