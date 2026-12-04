import type {
  AdminAnalyticsSummaryResponse,
  AdminTrendPoint,
  DateRangeParams,
  RiskDistributionPoint,
} from '../types';
import { apiClient, cleanParams } from './client';

export const adminAnalyticsApi = {
  async getSummary(range?: DateRangeParams): Promise<AdminAnalyticsSummaryResponse> {
    const { data } = await apiClient.get<AdminAnalyticsSummaryResponse>(
      '/admin/analytics/summary',
      { params: cleanParams(range) },
    );
    return data;
  },

  async getRiskDistribution(range?: DateRangeParams): Promise<readonly RiskDistributionPoint[]> {
    const { data } = await apiClient.get<readonly RiskDistributionPoint[]>(
      '/admin/analytics/risk-distribution',
      { params: cleanParams(range) },
    );
    return data;
  },

  async getTrend(days = 14): Promise<readonly AdminTrendPoint[]> {
    const { data } = await apiClient.get<readonly AdminTrendPoint[]>('/admin/analytics/trend', {
      params: { days },
    });
    return data;
  },
};
