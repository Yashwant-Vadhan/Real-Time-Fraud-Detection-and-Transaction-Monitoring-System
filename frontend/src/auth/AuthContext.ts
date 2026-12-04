import { createContext } from 'react';
import type { CurrentUserResponse, LoginRequest } from '../types';

export interface AuthContextValue {
  readonly user: CurrentUserResponse | null;
  readonly isAuthenticated: boolean;
  readonly isLoading: boolean;
  readonly login: (request: LoginRequest) => Promise<CurrentUserResponse>;
  readonly logout: () => void;
  readonly refreshMe: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextValue | null>(null);
