import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { BarChart3, Copy, ExternalLink, Flame, Link2, MousePointerClick } from 'lucide-react';
import { urlService } from '../services/urlService';
import type { UrlDetailsResponse } from '../types/api';
import { copyToClipboard, extractErrorMessage, formatDateTime } from '../utils/format';
import { useAuth } from '../hooks/useAuth';
import { useToast } from '../hooks/useToast';
import { Button } from '../components/Button';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { ErrorState } from '../components/ErrorState';
import { Input } from '../components/Input';
import { Loading } from '../components/Loading';

export function DashboardPage() {
  const { user } = useAuth();
  const location = useLocation();
  const prefillUrl = (location.state as { prefillUrl?: string } | null)?.prefillUrl ?? '';

  const [originalUrl, setOriginalUrl] = useState(prefillUrl);
  const [creating, setCreating] = useState(false);
  const [recentLinks, setRecentLinks] = useState<UrlDetailsResponse[]>([]);
  const [popularLinks, setPopularLinks] = useState<UrlDetailsResponse[]>([]);
  const [totalLinks, setTotalLinks] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const { showToast } = useToast();

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [recentPage, popularPage] = await Promise.all([
        urlService.list({ page: 0, size: 10, sortBy: 'createdAt', sortDir: 'desc' }),
        urlService.list({ page: 0, size: 5, sortBy: 'clickCount', sortDir: 'desc' }),
      ]);
      setRecentLinks(recentPage.content);
      setPopularLinks(popularPage.content);
      setTotalLinks(recentPage.totalElements);
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load dashboard data'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadDashboard();
  }, [loadDashboard]);

  const handleCreate = async (e: FormEvent) => {
    e.preventDefault();
    setCreating(true);
    try {
      const created = await urlService.create({ originalUrl });
      setOriginalUrl('');
      showToast(`Short URL created: ${created.shortCode}`, 'success');
      await loadDashboard();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Failed to shorten URL'), 'error');
    } finally {
      setCreating(false);
    }
  };

  const copyUrl = async (shortUrl: string) => {
    await copyToClipboard(shortUrl);
    showToast('Short URL copied to clipboard', 'success');
  };

  const totalClicks = recentLinks.reduce((sum, item) => sum + item.clickCount, 0);
  const activeCount = recentLinks.filter((item) => item.active).length;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">
          Welcome back{user?.name ? `, ${user.name}` : ''}
        </h1>
        <p className="mt-1 text-sm text-slate-500">
          Create short links and monitor your recent and top-performing URLs.
        </p>
      </div>

      <Card title="Quick Shorten" description="Enter an HTTP or HTTPS URL to generate a short link.">
        <form onSubmit={handleCreate} className="flex flex-col gap-3 sm:flex-row sm:items-start">
          <div className="flex-1">
            <Input
              type="url"
              required
              placeholder="https://example.com/products/electronics"
              value={originalUrl}
              onChange={(e) => setOriginalUrl(e.target.value)}
            />
          </div>
          <Button type="submit" loading={creating} className="shrink-0">
            Shorten URL
          </Button>
        </form>
      </Card>

      <div className="grid gap-4 sm:grid-cols-3">
        <Card>
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
              <Link2 className="h-5 w-5" />
            </div>
            <div>
              <p className="text-xs font-medium text-slate-500">Total Shortened URLs</p>
              <p className="text-2xl font-bold text-slate-900">{totalLinks}</p>
            </div>
          </div>
        </Card>

        <Card>
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-blue-50 text-blue-600">
              <MousePointerClick className="h-5 w-5" />
            </div>
            <div>
              <p className="text-xs font-medium text-slate-500">Total Clicks</p>
              <p className="text-2xl font-bold text-slate-900">{totalClicks}</p>
            </div>
          </div>
        </Card>

        <Card>
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-emerald-50 text-emerald-600">
              <BarChart3 className="h-5 w-5" />
            </div>
            <div>
              <p className="text-xs font-medium text-slate-500">Active Links</p>
              <p className="text-2xl font-bold text-slate-900">{activeCount}</p>
            </div>
          </div>
        </Card>
      </div>

      {loading && <Loading label="Loading your dashboard..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadDashboard} />}
      {!loading && !error && recentLinks.length === 0 && (
        <EmptyState
          title="No links yet"
          description="Shorten your first URL above to start tracking clicks."
        />
      )}

      {!loading && !error && recentLinks.length > 0 && (
        <div className="grid gap-6 lg:grid-cols-2">
          <Card
            title="Recent Links"
            action={
              <Link to="/links" className="text-sm font-medium text-indigo-600 hover:text-indigo-700">
                View all
              </Link>
            }
          >
            <div className="divide-y divide-slate-100">
              {recentLinks.slice(0, 5).map((item) => (
                <div
                  key={item.shortCode}
                  className="flex flex-col justify-between gap-2 py-3 first:pt-0 last:pb-0 sm:flex-row sm:items-center"
                >
                  <div className="min-w-0">
                    <a
                      href={item.shortUrl}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1 text-sm font-semibold text-indigo-600 hover:underline"
                    >
                      {item.shortCode}
                      <ExternalLink className="h-3.5 w-3.5" />
                    </a>
                    <p className="truncate text-xs text-slate-500">{item.originalUrl}</p>
                    <p className="text-xs text-slate-400">
                      {formatDateTime(item.createdAt)} · {item.clickCount} clicks
                    </p>
                  </div>
                  <div className="flex items-center gap-1.5">
                    <Button variant="secondary" size="sm" onClick={() => void copyUrl(item.shortUrl)}>
                      <Copy className="h-3.5 w-3.5" />
                    </Button>
                    <Link to={`/analytics/${item.shortCode}`}>
                      <Button variant="ghost" size="sm">
                        <BarChart3 className="h-3.5 w-3.5" />
                      </Button>
                    </Link>
                  </div>
                </div>
              ))}
            </div>
          </Card>

          <Card
            title="Popular Links"
            action={<Flame className="h-4 w-4 text-amber-500" />}
          >
            <div className="divide-y divide-slate-100">
              {popularLinks.map((item) => (
                <div
                  key={item.shortCode}
                  className="flex flex-col justify-between gap-2 py-3 first:pt-0 last:pb-0 sm:flex-row sm:items-center"
                >
                  <div className="min-w-0">
                    <a
                      href={item.shortUrl}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1 text-sm font-semibold text-indigo-600 hover:underline"
                    >
                      {item.shortCode}
                      <ExternalLink className="h-3.5 w-3.5" />
                    </a>
                    <p className="truncate text-xs text-slate-500">{item.originalUrl}</p>
                  </div>
                  <div className="flex items-center gap-2">
                    <span className="rounded-full bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-700">
                      {item.clickCount} clicks
                    </span>
                    <Link to={`/analytics/${item.shortCode}`}>
                      <Button variant="ghost" size="sm">
                        <BarChart3 className="h-3.5 w-3.5" />
                      </Button>
                    </Link>
                  </div>
                </div>
              ))}
            </div>
          </Card>
        </div>
      )}
    </div>
  );
}
