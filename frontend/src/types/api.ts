export interface UserResponse {
  id: number;
  name: string;
  email: string;
  createdAt: string | null;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserResponse;
}

export interface RegisterRequest {
  name: string;
  email: string;
  password: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface CreateUrlRequest {
  originalUrl: string;
  expiresAt?: string | null;
}

export interface CreateUrlResponse {
  shortCode: string;
  shortUrl: string;
  originalUrl: string;
  createdAt: string;
  expiresAt: string | null;
}

export interface UpdateUrlRequest {
  active?: boolean;
  expiresAt?: string | null;
  clearExpiration?: boolean;
}

export interface UrlDetailsResponse {
  shortCode: string;
  shortUrl: string;
  originalUrl: string;
  createdAt: string;
  expiresAt: string | null;
  clickCount: number;
  active: boolean;
}

export interface DailyClickCount {
  date: string;
  clicks: number;
}

export interface UrlAnalyticsResponse {
  shortCode: string;
  shortUrl: string;
  originalUrl: string;
  totalClicks: number;
  createdAt: string;
  lastClickedAt: string | null;
  dailyClicks: DailyClickCount[];
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
  validationErrors?: Record<string, string>;
}
