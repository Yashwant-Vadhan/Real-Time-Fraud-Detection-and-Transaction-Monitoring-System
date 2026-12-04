import type {
  AdminCustomerDetailResponse,
  AdminCustomerFilters,
  AdminCustomerListItem,
  CustomerTransactionFilters,
  PageResponse,
  TransactionResponse,
  UpdateCustomerStatusRequest,
} from '../types';
import { apiClient, cleanParams } from './client';

export const adminCustomersApi = {
  async list(filters?: AdminCustomerFilters): Promise<PageResponse<AdminCustomerListItem>> {
    const { data } = await apiClient.get<PageResponse<AdminCustomerListItem>>('/admin/customers', {
      params: cleanParams(filters),
    });
    return data;
  },

  async getById(customerId: string): Promise<AdminCustomerDetailResponse> {
    const { data } = await apiClient.get<AdminCustomerDetailResponse>(
      `/admin/customers/${customerId}`,
    );
    return data;
  },

  async listTransactions(
    customerId: string,
    filters?: CustomerTransactionFilters,
  ): Promise<PageResponse<TransactionResponse>> {
    const { data } = await apiClient.get<PageResponse<TransactionResponse>>(
      `/admin/customers/${customerId}/transactions`,
      { params: cleanParams(filters) },
    );
    return data;
  },

  async updateStatus(
    customerId: string,
    request: UpdateCustomerStatusRequest,
  ): Promise<AdminCustomerListItem> {
    const { data } = await apiClient.patch<AdminCustomerListItem>(
      `/admin/customers/${customerId}/status`,
      request,
    );
    return data;
  },
};
