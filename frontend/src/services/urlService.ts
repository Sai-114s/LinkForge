import { apiClient } from './apiClient';
import type {
  CreateUrlRequest,
  CreateUrlResponse,
  PageResponse,
  UpdateUrlRequest,
  UrlAnalyticsResponse,
  UrlDetailsResponse,
} from '../types/api';

export interface ListUrlsParams {
  page?: number;
  size?: number;
  sortBy?: string;
  sortDir?: 'asc' | 'desc';
  search?: string;
}

export const urlService = {
  async list(params: ListUrlsParams = {}): Promise<PageResponse<UrlDetailsResponse>> {
    const { data } = await apiClient.get<PageResponse<UrlDetailsResponse>>('/api/v1/urls', {
      params,
    });
    return data;
  },

  async create(payload: CreateUrlRequest): Promise<CreateUrlResponse> {
    const { data } = await apiClient.post<CreateUrlResponse>('/api/v1/urls', payload);
    return data;
  },

  async getDetails(shortCode: string): Promise<UrlDetailsResponse> {
    const { data } = await apiClient.get<UrlDetailsResponse>(`/api/v1/urls/${shortCode}`);
    return data;
  },

  async update(shortCode: string, payload: UpdateUrlRequest): Promise<UrlDetailsResponse> {
    const { data } = await apiClient.patch<UrlDetailsResponse>(`/api/v1/urls/${shortCode}`, payload);
    return data;
  },

  async remove(shortCode: string): Promise<void> {
    await apiClient.delete(`/api/v1/urls/${shortCode}`);
  },

  async getAnalytics(shortCode: string, days = 30): Promise<UrlAnalyticsResponse> {
    const { data } = await apiClient.get<UrlAnalyticsResponse>(`/api/v1/urls/${shortCode}/analytics`, {
      params: { days },
    });
    return data;
  },
};
