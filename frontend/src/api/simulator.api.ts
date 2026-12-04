import type {
  AutoSimulationStatusResponse,
  FraudScenarioCatalogItem,
  ScenarioRunResponse,
  SimulatorLimitsResponse,
  StartAutoSimulationRequest,
} from '../types';
import { apiClient } from './client';

export const simulatorApi = {
  async getLimits(): Promise<SimulatorLimitsResponse> {
    const { data } = await apiClient.get<SimulatorLimitsResponse>('/customer/simulator/limits');
    return data;
  },

  async startAutoSimulation(
    request: StartAutoSimulationRequest,
  ): Promise<AutoSimulationStatusResponse> {
    const { data } = await apiClient.post<AutoSimulationStatusResponse>(
      '/customer/simulator/auto/start',
      request,
    );
    return data;
  },

  async stopAutoSimulation(): Promise<AutoSimulationStatusResponse> {
    const { data } = await apiClient.post<AutoSimulationStatusResponse>(
      '/customer/simulator/auto/stop',
    );
    return data;
  },

  async getAutoSimulationStatus(): Promise<AutoSimulationStatusResponse> {
    const { data } = await apiClient.get<AutoSimulationStatusResponse>(
      '/customer/simulator/auto/status',
    );
    return data;
  },

  async listScenarios(): Promise<readonly FraudScenarioCatalogItem[]> {
    const { data } = await apiClient.get<readonly FraudScenarioCatalogItem[]>(
      '/customer/simulator/scenarios',
    );
    return data;
  },

  async runScenario(scenarioCode: string): Promise<ScenarioRunResponse> {
    const { data } = await apiClient.post<ScenarioRunResponse>(
      `/customer/simulator/scenarios/${encodeURIComponent(scenarioCode)}/run`,
    );
    return data;
  },
};
