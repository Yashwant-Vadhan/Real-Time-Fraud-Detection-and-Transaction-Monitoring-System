import type { AuditLogFilters, AuditLogItem, PageResponse } from '../types';
import { apiClient, cleanParams } from './client';

export const adminAuditApi = {
  async list(filters?: AuditLogFilters): Promise<PageResponse<AuditLogItem>> {
    const { data } = await apiClient.get<PageResponse<AuditLogItem>>('/admin/audit-logs', {
      params: cleanParams(filters),
    });
    return data;
  },
};
