import type {
  CustomerAlertDetailResponse,
  CustomerAlertFilters,
  CustomerAlertListItem,
  CustomerOverviewResponse,
  CustomerProfileResponse,
  CustomerTransactionDetailResponse,
  CustomerTransactionFilters,
  ManualTransactionRequest,
  NotificationFilters,
  NotificationItem,
  PageResponse,
  TransactionResponse,
} from '../types';
import { apiClient, cleanParams } from './client';

export const customerApi = {
  async getProfile(): Promise<CustomerProfileResponse> {
    const { data } = await apiClient.get<CustomerProfileResponse>('/customer/profile');
    return data;
  },

  async getOverview(): Promise<CustomerOverviewResponse> {
    const { data } = await apiClient.get<CustomerOverviewResponse>('/customer/overview');
    return data;
  },

  async listTransactions(
    filters?: CustomerTransactionFilters,
  ): Promise<PageResponse<TransactionResponse>> {
    const { data } = await apiClient.get<PageResponse<TransactionResponse>>(
      '/customer/transactions',
      { params: cleanParams(filters) },
    );
    return data;
  },

  async getTransaction(transactionId: string): Promise<CustomerTransactionDetailResponse> {
    const { data } = await apiClient.get<CustomerTransactionDetailResponse>(
      `/customer/transactions/${transactionId}`,
    );
    return data;
  },

  async createManualTransaction(
    request: ManualTransactionRequest,
  ): Promise<CustomerTransactionDetailResponse> {
    const { data } = await apiClient.post<CustomerTransactionDetailResponse>(
      '/customer/transactions',
      request,
    );
    return data;
  },

  async listAlerts(filters?: CustomerAlertFilters): Promise<PageResponse<CustomerAlertListItem>> {
    const { data } = await apiClient.get<PageResponse<CustomerAlertListItem>>('/customer/alerts', {
      params: cleanParams(filters),
    });
    return data;
  },

  async getAlert(alertId: string): Promise<CustomerAlertDetailResponse> {
    const { data } = await apiClient.get<CustomerAlertDetailResponse>(
      `/customer/alerts/${alertId}`,
    );
    return data;
  },

  async listNotifications(filters?: NotificationFilters): Promise<PageResponse<NotificationItem>> {
    const { data } = await apiClient.get<PageResponse<NotificationItem>>(
      '/customer/notifications',
      { params: cleanParams(filters) },
    );
    return data;
  },

  async markNotificationRead(notificationId: string): Promise<void> {
    await apiClient.post(`/customer/notifications/${notificationId}/read`);
  },

  async markAllNotificationsRead(): Promise<void> {
    await apiClient.post('/customer/notifications/read-all');
  },
};
