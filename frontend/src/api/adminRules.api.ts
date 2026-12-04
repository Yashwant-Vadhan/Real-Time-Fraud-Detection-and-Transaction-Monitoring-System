import type {
  ClassificationThresholdsView,
  RuleCode,
  RulesOverviewResponse,
  UpdateRuleRequest,
  UpdateRuleResponse,
  UpdateThresholdsRequest,
} from '../types';
import { apiClient } from './client';

export const adminRulesApi = {
  async getAll(): Promise<RulesOverviewResponse> {
    const { data } = await apiClient.get<RulesOverviewResponse>('/admin/rules');
    return data;
  },

  async updateRule(ruleCode: RuleCode, request: UpdateRuleRequest): Promise<UpdateRuleResponse> {
    const { data } = await apiClient.put<UpdateRuleResponse>(`/admin/rules/${ruleCode}`, request);
    return data;
  },

  async updateThresholds(request: UpdateThresholdsRequest): Promise<ClassificationThresholdsView> {
    const { data } = await apiClient.put<ClassificationThresholdsView>(
      '/admin/classification-thresholds',
      request,
    );
    return data;
  },
};
