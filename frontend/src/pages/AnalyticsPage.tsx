import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, Calendar, Clock, Copy, ExternalLink, MousePointerClick, TrendingUp } from 'lucide-react';
import {
  Area,
  AreaChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { urlService } from '../services/urlService';
import type { UrlAnalyticsResponse } from '../types/api';
import { copyToClipboard, extractErrorMessage, formatDateTime } from '../utils/format';
import { useToast } from '../hooks/useToast';
import { Button } from '../components/Button';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { ErrorState } from '../components/ErrorState';
import { Loading } from '../components/Loading';

const DATE_RANGES = [7, 14, 30, 90] as const;

export function AnalyticsPage() {
  const { shortCode } = useParams<{ shortCode: string }>();
  const [days, setDays] = useState<number>(30);
  const [analytics, setAnalytics] = useState<UrlAnalyticsResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const { showToast } = useToast();

  const loadAnalytics = useCallback(async () => {
    if (!shortCode) {
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const data = await urlService.getAnalytics(shortCode, days);
      setAnalytics(data);
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load analytics'));
    } finally {
      setLoading(false);
    }
  }, [shortCode, days]);

  useEffect(() => {
    void loadAnalytics();
  }, [loadAnalytics]);

  const copyShortUrl = async () => {
    if (!analytics) {
      return;
    }
    await copyToClipboard(analytics.shortUrl);
    showToast('Short URL copied to clipboard', 'success');
  };

  if (loading) {
    return <Loading label="Loading analytics..." />;
  }

  if (error || !analytics) {
    return <ErrorState message={error ?? 'Analytics not found'} onRetry={loadAnalytics} />;
  }

  const todayIso = new Date().toISOString().slice(0, 10);
  const clicksToday = analytics.dailyClicks.find((d) => d.date === todayIso)?.clicks ?? 0;

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-start">
        <div className="flex items-start gap-3">
          <Link to="/links">
            <Button variant="ghost" size="sm">
              <ArrowLeft className="h-4 w-4" />
              Back
            </Button>
          </Link>
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-2xl font-bold text-slate-900">Analytics · {analytics.shortCode}</h1>
              <Button variant="secondary" size="sm" onClick={() => void copyShortUrl()}>
                <Copy className="h-3.5 w-3.5" />
                Copy Short URL
              </Button>
            </div>
            <p className="mt-1 text-xs font-medium text-indigo-600">{analytics.shortUrl}</p>
            <a
              href={analytics.originalUrl}
              target="_blank"
              rel="noreferrer"
              className="mt-0.5 inline-flex max-w-xl items-center gap-1 truncate text-sm text-slate-600 hover:underline"
            >
              {analytics.originalUrl}
              <ExternalLink className="h-3.5 w-3.5 shrink-0" />
            </a>
          </div>
        </div>

        <div className="flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white p-1">
          {DATE_RANGES.map((range) => (
            <button
              key={range}
              type="button"
              onClick={() => setDays(range)}
              className={`rounded-md px-2.5 py-1 text-xs font-medium transition-colors ${
                days === range
                  ? 'bg-indigo-600 text-white'
                  : 'text-slate-600 hover:bg-slate-100'
              }`}
            >
              {range}d
            </button>
          ))}
        </div>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card>
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
              <MousePointerClick className="h-5 w-5" />
            </div>
            <div>
              <p className="text-xs font-medium text-slate-500">Total Clicks</p>
              <p className="text-2xl font-bold text-slate-900">{analytics.totalClicks}</p>
            </div>
          </div>
        </Card>

        <Card>
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-emerald-50 text-emerald-600">
              <TrendingUp className="h-5 w-5" />
            </div>
            <div>
              <p className="text-xs font-medium text-slate-500">Clicks Today</p>
              <p className="text-2xl font-bold text-slate-900">{clicksToday}</p>
            </div>
          </div>
        </Card>

        <Card>
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-blue-50 text-blue-600">
              <Calendar className="h-5 w-5" />
            </div>
            <div>
              <p className="text-xs font-medium text-slate-500">Created At</p>
              <p className="text-sm font-semibold text-slate-900">{formatDateTime(analytics.createdAt)}</p>
            </div>
          </div>
        </Card>

        <Card>
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-slate-100 text-slate-600">
              <Clock className="h-5 w-5" />
            </div>
            <div>
              <p className="text-xs font-medium text-slate-500">Last Clicked</p>
              <p className="text-sm font-semibold text-slate-900">
                {formatDateTime(analytics.lastClickedAt)}
              </p>
            </div>
          </div>
        </Card>
      </div>

      <Card
        title={`Daily Clicks (Last ${days} Days)`}
        description="Verified redirect events grouped by calendar date."
      >
        {analytics.dailyClicks.length === 0 ? (
          <EmptyState
            title="No clicks recorded in this period"
            description="Share your short URL to start seeing daily click activity."
          />
        ) : (
          <div className="h-72 w-full">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={analytics.dailyClicks} margin={{ top: 10, right: 20, left: 0, bottom: 5 }}>
                <defs>
                  <linearGradient id="clicksGradient" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#4f46e5" stopOpacity={0.25} />
                    <stop offset="95%" stopColor="#4f46e5" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                <XAxis dataKey="date" stroke="#64748b" fontSize={12} />
                <YAxis allowDecimals={false} stroke="#64748b" fontSize={12} />
                <Tooltip />
                <Area
                  type="monotone"
                  dataKey="clicks"
                  stroke="#4f46e5"
                  strokeWidth={2}
                  fill="url(#clicksGradient)"
                />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        )}
      </Card>
    </div>
  );
}
