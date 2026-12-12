import { useNavigate } from 'react-router-dom';
import { LogOut, Shield } from 'lucide-react';
import { useAuth } from '../hooks/useAuth';
import { useToast } from '../hooks/useToast';
import { formatDateTime } from '../utils/format';
import { Button } from '../components/Button';
import { Card } from '../components/Card';

export function SettingsPage() {
  const { user, logout } = useAuth();
  const { showToast } = useToast();
  const navigate = useNavigate();

  const handleLogout = async () => {
    await logout();
    showToast('Signed out', 'info');
    navigate('/login');
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Settings</h1>
        <p className="mt-1 text-sm text-slate-500">Manage your LinkForge account and session.</p>
      </div>

      <Card title="Account Profile">
        <dl className="grid gap-4 sm:grid-cols-3">
          <div>
            <dt className="text-xs font-medium text-slate-500">Name</dt>
            <dd className="mt-1 text-sm font-semibold text-slate-900">{user?.name ?? '—'}</dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-slate-500">Email</dt>
            <dd className="mt-1 text-sm font-semibold text-slate-900">{user?.email ?? '—'}</dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-slate-500">Account Created</dt>
            <dd className="mt-1 text-sm font-semibold text-slate-900">
              {formatDateTime(user?.createdAt ?? null)}
            </dd>
          </div>
        </dl>
      </Card>

      <Card title="Security & Session">
        <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
          <div className="flex items-start gap-3">
            <Shield className="mt-0.5 h-5 w-5 text-indigo-600" />
            <p className="text-sm text-slate-600">
              Your short-lived JWT access token is stored strictly in memory and cleared on sign out or page reload.
            </p>
          </div>
          <Button variant="danger" size="sm" onClick={handleLogout} className="shrink-0">
            <LogOut className="h-4 w-4" />
            Sign out
          </Button>
        </div>
      </Card>
    </div>
  );
}
