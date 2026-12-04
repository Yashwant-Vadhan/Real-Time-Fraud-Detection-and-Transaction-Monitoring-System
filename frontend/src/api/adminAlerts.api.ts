import type {
  AddNoteRequest,
  AdminAlertDetailResponse,
  AdminAlertFilters,
  AdminAlertListItem,
  ChangeAlertStatusRequest,
  FraudCaseDetailResponse,
  FraudCaseFilters,
  FraudCaseListItem,
  InvestigationNoteView,
  PageResponse,
} from '../types';
import { apiClient, cleanParams } from './client';

export const adminAlertsApi = {
  async listAlerts(filters?: AdminAlertFilters): Promise<PageResponse<AdminAlertListItem>> {
    const { data } = await apiClient.get<PageResponse<AdminAlertListItem>>('/admin/alerts', {
      params: cleanParams(filters),
    });
    return data;
  },

  async getAlert(alertId: string): Promise<AdminAlertDetailResponse> {
    const { data } = await apiClient.get<AdminAlertDetailResponse>(`/admin/alerts/${alertId}`);
    return data;
  },

  async addNote(alertId: string, request: AddNoteRequest): Promise<InvestigationNoteView> {
    const { data } = await apiClient.post<InvestigationNoteView>(
      `/admin/alerts/${alertId}/notes`,
      request,
    );
    return data;
  },

  async changeStatus(
    alertId: string,
    request: ChangeAlertStatusRequest,
  ): Promise<AdminAlertDetailResponse> {
    const { data } = await apiClient.post<AdminAlertDetailResponse>(
      `/admin/alerts/${alertId}/status`,
      request,
    );
    return data;
  },

  async listCases(filters?: FraudCaseFilters): Promise<PageResponse<FraudCaseListItem>> {
    const { data } = await apiClient.get<PageResponse<FraudCaseListItem>>('/admin/fraud-cases', {
      params: cleanParams(filters),
    });
    return data;
  },

  async getCase(caseId: string): Promise<FraudCaseDetailResponse> {
    const { data } = await apiClient.get<FraudCaseDetailResponse>(`/admin/fraud-cases/${caseId}`);
    return data;
  },
};
