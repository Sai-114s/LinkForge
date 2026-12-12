import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { BarChart3, Copy, ExternalLink, Pencil, Search, Trash2, X } from 'lucide-react';
import { urlService } from '../services/urlService';
import type { UrlDetailsResponse } from '../types/api';
import { copyToClipboard, extractErrorMessage, formatDateTime } from '../utils/format';
import { useToast } from '../hooks/useToast';
import { Button } from '../components/Button';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { ErrorState } from '../components/ErrorState';
import { Input } from '../components/Input';
import { Loading } from '../components/Loading';

export function LinksPage() {
  const [links, setLinks] = useState<UrlDetailsResponse[]>([]);
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [editingLink, setEditingLink] = useState<UrlDetailsResponse | null>(null);
  const [editActive, setEditActive] = useState(true);
  const [editExpiresAt, setEditExpiresAt] = useState('');
  const [savingEdit, setSavingEdit] = useState(false);

  const [deletingCode, setDeletingCode] = useState<string | null>(null);
  const [confirmingDelete, setConfirmingDelete] = useState(false);

  const { showToast } = useToast();

  const loadLinks = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await urlService.list({
        page,
        size: 10,
        sortBy: 'createdAt',
        sortDir: 'desc',
        search: search.trim() || undefined,
      });
      setLinks(data.content);
      setTotalPages(data.totalPages);
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to load links'));
    } finally {
      setLoading(false);
    }
  }, [page, search]);

  useEffect(() => {
    void loadLinks();
  }, [loadLinks]);

  const openEditModal = (item: UrlDetailsResponse) => {
    setEditingLink(item);
    setEditActive(item.active);
    setEditExpiresAt(item.expiresAt ? item.expiresAt.slice(0, 16) : '');
  };

  const handleSaveEdit = async (e: FormEvent) => {
    e.preventDefault();
    if (!editingLink) {
      return;
    }
    setSavingEdit(true);
    try {
      await urlService.update(editingLink.shortCode, {
        active: editActive,
        expiresAt: editExpiresAt ? `${editExpiresAt}:00` : undefined,
        clearExpiration: !editExpiresAt && editingLink.expiresAt !== null,
      });
      showToast(`Updated ${editingLink.shortCode}`, 'success');
      setEditingLink(null);
      await loadLinks();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Failed to update link'), 'error');
    } finally {
      setSavingEdit(false);
    }
  };

  const handleConfirmDelete = async () => {
    if (!deletingCode) {
      return;
    }
    setConfirmingDelete(true);
    try {
      await urlService.remove(deletingCode);
      showToast(`Deleted ${deletingCode}`, 'success');
      setDeletingCode(null);
      await loadLinks();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Failed to delete link'), 'error');
    } finally {
      setConfirmingDelete(false);
    }
  };

  const copyUrl = async (shortUrl: string) => {
    await copyToClipboard(shortUrl);
    showToast('Copied to clipboard', 'success');
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">My Links</h1>
          <p className="mt-1 text-sm text-slate-500">Search, edit, or delete your shortened URLs.</p>
        </div>

        <div className="relative w-full sm:w-72">
          <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400" />
          <Input
            placeholder="Search by code or URL..."
            className="pl-9"
            value={search}
            onChange={(e) => {
              setPage(0);
              setSearch(e.target.value);
            }}
          />
        </div>
      </div>

      <Card>
        {loading && <Loading label="Loading links..." />}
        {!loading && error && <ErrorState message={error} onRetry={loadLinks} />}
        {!loading && !error && links.length === 0 && (
          <EmptyState
            title="No matching links"
            description={search ? 'Try clearing your search filter.' : 'Create a link from the Dashboard.'}
          />
        )}
        {!loading && !error && links.length > 0 && (
          <>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[680px] text-left text-sm">
                <thead>
                  <tr className="border-b border-slate-200 text-xs font-semibold tracking-wide text-slate-500 uppercase">
                    <th className="pb-3 pr-4">Short URL</th>
                    <th className="pb-3 pr-4">Original URL</th>
                    <th className="pb-3 pr-4">Created</th>
                    <th className="pb-3 pr-4">Clicks</th>
                    <th className="pb-3 pr-4">Status</th>
                    <th className="pb-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {links.map((item) => (
                    <tr key={item.shortCode} className="hover:bg-slate-50/70">
                      <td className="py-3.5 pr-4 whitespace-nowrap">
                        <a
                          href={item.shortUrl}
                          target="_blank"
                          rel="noreferrer"
                          className="inline-flex items-center gap-1 font-semibold text-indigo-600 hover:underline"
                        >
                          {item.shortCode}
                          <ExternalLink className="h-3.5 w-3.5" />
                        </a>
                      </td>
                      <td className="max-w-xs py-3.5 pr-4">
                        <p className="truncate text-slate-600" title={item.originalUrl}>
                          {item.originalUrl}
                        </p>
                      </td>
                      <td className="py-3.5 pr-4 whitespace-nowrap text-xs text-slate-500">
                        {formatDateTime(item.createdAt)}
                      </td>
                      <td className="py-3.5 pr-4 whitespace-nowrap font-medium text-slate-900">
                        {item.clickCount}
                      </td>
                      <td className="py-3.5 pr-4 whitespace-nowrap">
                        <span
                          className={`rounded-full px-2.5 py-0.5 text-xs font-medium ${
                            item.active
                              ? 'bg-emerald-50 text-emerald-700'
                              : 'bg-slate-100 text-slate-600'
                          }`}
                        >
                          {item.active ? 'Active' : 'Inactive'}
                        </span>
                      </td>
                      <td className="py-3.5 text-right whitespace-nowrap">
                        <div className="inline-flex items-center gap-1.5">
                          <Button
                            variant="secondary"
                            size="sm"
                            onClick={() => void copyUrl(item.shortUrl)}
                            title="Copy short URL"
                          >
                            <Copy className="h-3.5 w-3.5" />
                          </Button>
                          <Button
                            variant="secondary"
                            size="sm"
                            onClick={() => openEditModal(item)}
                            title="Edit link"
                          >
                            <Pencil className="h-3.5 w-3.5" />
                          </Button>
                          <Link to={`/analytics/${item.shortCode}`} title="View analytics">
                            <Button variant="ghost" size="sm">
                              <BarChart3 className="h-3.5 w-3.5" />
                            </Button>
                          </Link>
                          <Button
                            variant="danger"
                            size="sm"
                            onClick={() => setDeletingCode(item.shortCode)}
                            title="Delete link"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </Button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            {totalPages > 1 && (
              <div className="mt-6 flex items-center justify-between border-t border-slate-100 pt-4">
                <Button
                  variant="secondary"
                  size="sm"
                  disabled={page === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  Previous
                </Button>
                <span className="text-xs text-slate-500">
                  Page {page + 1} of {totalPages}
                </span>
                <Button
                  variant="secondary"
                  size="sm"
                  disabled={page + 1 >= totalPages}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                </Button>
              </div>
            )}
          </>
        )}
      </Card>

      {/* Edit Modal */}
      {editingLink && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4">
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
            <div className="flex items-center justify-between">
              <h2 className="text-lg font-semibold text-slate-900">Edit {editingLink.shortCode}</h2>
              <button
                type="button"
                onClick={() => setEditingLink(null)}
                className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <form onSubmit={handleSaveEdit} className="mt-4 space-y-4">
              <label className="flex items-center gap-2.5 text-sm font-medium text-slate-700">
                <input
                  type="checkbox"
                  checked={editActive}
                  onChange={(e) => setEditActive(e.target.checked)}
                  className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
                />
                Link is active
              </label>

              <Input
                label="Expiration date (optional)"
                type="datetime-local"
                value={editExpiresAt}
                onChange={(e) => setEditExpiresAt(e.target.value)}
                hint="Leave blank to remove expiration."
              />

              <div className="flex justify-end gap-2 pt-2">
                <Button type="button" variant="secondary" onClick={() => setEditingLink(null)}>
                  Cancel
                </Button>
                <Button type="submit" loading={savingEdit}>
                  Save changes
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Delete Confirmation Dialog */}
      {deletingCode && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4">
          <div className="w-full max-w-sm rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
            <h2 className="text-lg font-semibold text-slate-900">Delete {deletingCode}?</h2>
            <p className="mt-2 text-sm text-slate-600">
              This will permanently remove the short link and its click analytics. This action cannot be undone.
            </p>
            <div className="mt-5 flex justify-end gap-2">
              <Button type="button" variant="secondary" onClick={() => setDeletingCode(null)}>
                Cancel
              </Button>
              <Button
                type="button"
                variant="danger"
                loading={confirmingDelete}
                onClick={() => void handleConfirmDelete()}
              >
                Delete
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
