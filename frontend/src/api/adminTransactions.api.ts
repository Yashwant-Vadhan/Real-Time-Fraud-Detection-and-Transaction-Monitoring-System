import type {
  AdminTransactionDetailResponse,
  AdminTransactionFilters,
  PageResponse,
  TransactionResponse,
} from '../types';
import { apiClient, cleanParams } from './client';

export const adminTransactionsApi = {
  async list(filters?: AdminTransactionFilters): Promise<PageResponse<TransactionResponse>> {
    const { data } = await apiClient.get<PageResponse<TransactionResponse>>('/admin/transactions', {
      params: cleanParams(filters),
    });
    return data;
  },

  async getById(transactionId: string): Promise<AdminTransactionDetailResponse> {
    const { data } = await apiClient.get<AdminTransactionDetailResponse>(
      `/admin/transactions/${transactionId}`,
    );
    return data;
  },
};
