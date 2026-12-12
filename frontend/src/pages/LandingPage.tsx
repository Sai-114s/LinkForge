import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowRight, BarChart3, Link2, ShieldCheck, Zap } from 'lucide-react';
import { useAuth } from '../hooks/useAuth';
import { Button } from '../components/Button';

export function LandingPage() {
  const { isAuthenticated } = useAuth();
  const [heroUrl, setHeroUrl] = useState('');
  const navigate = useNavigate();

  const handleHeroShorten = (e: FormEvent) => {
    e.preventDefault();
    const trimmed = heroUrl.trim();
    if (!trimmed) {
      return;
    }
    if (isAuthenticated) {
      navigate('/dashboard', { state: { prefillUrl: trimmed } });
    } else {
      navigate('/login', {
        state: {
          from: { pathname: '/dashboard' },
          prefillUrl: trimmed,
        },
      });
    }
  };

  return (
    <div className="flex min-h-screen flex-col bg-white text-slate-900">
      <header className="mx-auto flex w-full max-w-6xl items-center justify-between px-6 py-5">
        <Link to="/" className="flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-indigo-600 text-white shadow-xs">
            <Zap className="h-5 w-5" />
          </div>
          <span className="text-xl font-bold tracking-tight">LinkForge</span>
        </Link>

        <div className="flex items-center gap-3">
          {isAuthenticated ? (
            <Link to="/dashboard">
              <Button>Go to Dashboard</Button>
            </Link>
          ) : (
            <>
              <Link to="/login">
                <Button variant="ghost">Sign in</Button>
              </Link>
              <Link to="/register">
                <Button>Get started</Button>
              </Link>
            </>
          )}
        </div>
      </header>

      <main className="mx-auto w-full max-w-6xl flex-1 px-6 pt-14 pb-24">
        <div className="mx-auto max-w-3xl text-center">
          <span className="inline-flex items-center gap-1.5 rounded-full bg-indigo-50 px-3.5 py-1 text-xs font-semibold text-indigo-700">
            URL Shortener &amp; Click Analytics
          </span>
          <h1 className="mt-6 text-4xl font-bold tracking-tight text-slate-900 sm:text-5xl">
            Shorten links, control access, and track every click.
          </h1>
          <p className="mt-5 text-lg text-slate-600">
            LinkForge pairs fast Redis-cached redirects with PostgreSQL persistence, link expiration controls, and private user dashboards.
          </p>

          <form
            onSubmit={handleHeroShorten}
            className="mx-auto mt-8 flex max-w-2xl flex-col gap-3 rounded-2xl border border-slate-200 bg-white p-2.5 shadow-md sm:flex-row sm:items-center"
          >
            <div className="flex flex-1 items-center gap-2.5 px-3">
              <Link2 className="h-5 w-5 shrink-0 text-slate-400" />
              <input
                type="url"
                required
                placeholder="Paste a long URL (https://example.com/products/electronics)"
                value={heroUrl}
                onChange={(e) => setHeroUrl(e.target.value)}
                className="w-full bg-transparent py-2 text-sm text-slate-900 placeholder:text-slate-400 focus:outline-none sm:text-base"
              />
            </div>
            <Button type="submit" size="lg" className="shrink-0">
              Shorten URL
              <ArrowRight className="h-4 w-4" />
            </Button>
          </form>

          {!isAuthenticated && (
            <p className="mt-3 text-xs text-slate-500">
              Sign in or create a free account to save and manage your shortened links.
            </p>
          )}
        </div>

        <div className="mt-20 grid gap-6 sm:grid-cols-3">
          <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs transition-shadow hover:shadow-md">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
              <Zap className="h-5 w-5" />
            </div>
            <h2 className="mt-4 text-base font-semibold">Redis Cache-Aside Redirects</h2>
            <p className="mt-2 text-sm text-slate-600">
              Sub-millisecond lookups in Redis with automatic PostgreSQL fallback and expiration-aware TTLs.
            </p>
          </div>

          <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs transition-shadow hover:shadow-md">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-blue-50 text-blue-600">
              <BarChart3 className="h-5 w-5" />
            </div>
            <h2 className="mt-4 text-base font-semibold">Accurate Click Analytics</h2>
            <p className="mt-2 text-sm text-slate-600">
              Every successful redirect increments total clicks and records timestamped click events.
            </p>
          </div>

          <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs transition-shadow hover:shadow-md">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
              <ShieldCheck className="h-5 w-5" />
            </div>
            <h2 className="mt-4 text-base font-semibold">Private User Workspaces</h2>
            <p className="mt-2 text-sm text-slate-600">
              JWT-authenticated endpoints ensure only you can manage, deactivate, or delete your links.
            </p>
          </div>
        </div>
      </main>

      <footer className="border-t border-slate-200 bg-slate-50">
        <div className="mx-auto flex max-w-6xl flex-col items-center justify-between gap-4 px-6 py-8 text-sm text-slate-500 sm:flex-row">
          <div className="flex items-center gap-2">
            <Zap className="h-4 w-4 text-indigo-600" />
            <span className="font-semibold text-slate-800">LinkForge</span>
            <span>· URL Shortener &amp; Analytics Platform</span>
          </div>
          <div className="flex items-center gap-6">
            <Link to="/login" className="hover:text-slate-900">
              Sign in
            </Link>
            <Link to="/register" className="hover:text-slate-900">
              Register
            </Link>
          </div>
        </div>
      </footer>
    </div>
  );
}
