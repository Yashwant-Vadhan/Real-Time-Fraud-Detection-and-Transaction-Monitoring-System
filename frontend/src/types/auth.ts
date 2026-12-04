import type { UserRole } from './common';

export interface RegisterRequest {
  readonly name: string;
  readonly email: string;
  readonly password: string;
  readonly registeredLocation: string;
}

export interface RegisterResponse {
  readonly id: string;
  readonly name: string;
  readonly email: string;
  readonly role: 'CUSTOMER';
}

export interface LoginRequest {
  readonly email: string;
  readonly password: string;
}

export interface LoginUserSummary {
  readonly id: string;
  readonly name: string;
  readonly email: string;
  readonly role: UserRole;
}

export interface LoginResponse {
  readonly accessToken: string;
  readonly tokenType: 'Bearer';
  readonly expiresIn: number;
  readonly user: LoginUserSummary;
}

export interface CurrentUserResponse {
  readonly id: string;
  readonly name: string;
  readonly email: string;
  readonly role: UserRole;
  readonly customerId: string | null;
}

export interface LocationsResponse {
  readonly locations: readonly string[];
}
