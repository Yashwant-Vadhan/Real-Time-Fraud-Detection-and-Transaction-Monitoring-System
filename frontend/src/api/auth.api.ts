import type {
  CurrentUserResponse,
  LocationsResponse,
  LoginRequest,
  LoginResponse,
  RegisterRequest,
  RegisterResponse,
} from '../types';
import { apiClient } from './client';

export const authApi = {
  async register(request: RegisterRequest): Promise<RegisterResponse> {
    const { data } = await apiClient.post<RegisterResponse>('/auth/register', request);
    return data;
  },

  async login(request: LoginRequest): Promise<LoginResponse> {
    const { data } = await apiClient.post<LoginResponse>('/auth/login', request);
    return data;
  },

  async me(): Promise<CurrentUserResponse> {
    const { data } = await apiClient.get<CurrentUserResponse>('/auth/me');
    return data;
  },

  async getLocations(): Promise<readonly string[]> {
    const { data } = await apiClient.get<LocationsResponse>('/reference/locations');
    return data.locations;
  },
};
