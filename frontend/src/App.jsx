import { useEffect, useRef, useState } from 'react';
import './App.css';

const PAGE_SIZE = 20;
const CATEGORIES = ['TOOLS', 'OFFICE', 'ELECTRONICS'];
const currency = new Intl.NumberFormat('en-US', {
  style: 'currency',
  currency: 'USD'
});

async function responseError(response) {
  try {
    const body = await response.json();
    return body.detail || body.message || body.error || `Request failed (${response.status}).`;
  } catch {
    return `Request failed (${response.status}).`;
  }
}

export default function App() {
  const [credentials, setCredentials] = useState({ username: '', password: '' });
  const [session, setSession] = useState(null);
  const [loginError, setLoginError] = useState('');
  const [loginNotice, setLoginNotice] = useState('');
  const [loggingIn, setLoggingIn] = useState(false);

  const [query, setQuery] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [category, setCategory] = useState('');
  const [page, setPage] = useState(0);
  const [searchResult, setSearchResult] = useState(null);
  const [searchLoading, setSearchLoading] = useState(false);
  const [searchError, setSearchError] = useState('');
  const [actionError, setActionError] = useState('');
  const [actionNotice, setActionNotice] = useState('');
  const [hidingId, setHidingId] = useState(null);
  const [refreshKey, setRefreshKey] = useState(0);
  const searchRequest = useRef({ id: 0, controller: null });

  function invalidateSearch() {
    searchRequest.current.id += 1;
    searchRequest.current.controller?.abort();
    searchRequest.current.controller = null;
    setSearchLoading(false);
  }

  function expireSession(message) {
    invalidateSearch();
    setSession(null);
    setSearchResult(null);
    setSearchError('');
    setLoginNotice(message);
    setLoginError('');
  }

  useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedQuery(query), 300);
    return () => window.clearTimeout(timer);
  }, [query]);

  useEffect(() => {
    if (!session || query !== debouncedQuery) return undefined;

    const controller = new AbortController();
    const requestId = searchRequest.current.id + 1;
    searchRequest.current.controller?.abort();
    searchRequest.current = { id: requestId, controller };
    setSearchLoading(true);
    setSearchError('');

    const params = new URLSearchParams({
      q: debouncedQuery,
      category,
      page: String(page),
      size: String(PAGE_SIZE)
    });

    async function loadResults() {
      try {
        const response = await fetch(`/api/products/search?${params}`, {
          headers: { Authorization: `Bearer ${session.accessToken}` },
          signal: controller.signal
        });

        if (response.status === 401) {
          if (searchRequest.current.id === requestId) {
            expireSession('Your session expired. Please sign in again.');
          }
          return;
        }
        if (!response.ok) {
          throw new Error(await responseError(response));
        }

        const data = await response.json();
        if (!data || !Array.isArray(data.items)) {
          throw new Error('The search service returned an invalid response.');
        }
        if (searchRequest.current.id === requestId) {
          setSearchResult(data);
        }
      } catch (error) {
        if (error.name !== 'AbortError' && searchRequest.current.id === requestId) {
          setSearchError(error.message || 'Unable to load products.');
        }
      } finally {
        if (searchRequest.current.id === requestId) {
          setSearchLoading(false);
          searchRequest.current.controller = null;
        }
      }
    }

    loadResults();

    return () => {
      controller.abort();
      if (searchRequest.current.id === requestId) {
        searchRequest.current.id += 1;
        searchRequest.current.controller = null;
      }
    };
  }, [session, query, debouncedQuery, category, page, refreshKey]);

  async function handleLogin(event) {
    event.preventDefault();
    setLoginError('');
    setLoginNotice('');
    setLoggingIn(true);

    try {
      const response = await fetch('/api/auth/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          username: credentials.username.trim(),
          password: credentials.password
        })
      });

      if (!response.ok) {
        throw new Error(await responseError(response));
      }

      const data = await response.json();
      if (!data.accessToken || !data.role) {
        throw new Error('The sign-in service returned an invalid response.');
      }
      setSession({ accessToken: data.accessToken, role: data.role });
      setCredentials({ username: '', password: '' });
      setSearchResult(null);
      setPage(0);
    } catch (error) {
      setLoginError(error.message || 'Unable to sign in. Please try again.');
    } finally {
      setLoggingIn(false);
    }
  }

  function handleSignOut() {
    invalidateSearch();
    setSession(null);
    setSearchResult(null);
    setQuery('');
    setDebouncedQuery('');
    setCategory('');
    setPage(0);
    setSearchError('');
    setActionError('');
    setActionNotice('');
    setLoginError('');
    setLoginNotice('You have signed out.');
  }

  function handleQueryChange(event) {
    invalidateSearch();
    setSearchResult(null);
    setSearchError('');
    setQuery(event.target.value);
    setPage(0);
  }

  function handleCategoryChange(event) {
    invalidateSearch();
    setSearchResult(null);
    setSearchError('');
    setCategory(event.target.value);
    setPage(0);
  }

  function changePage(nextPage) {
    invalidateSearch();
    setSearchResult(null);
    setSearchError('');
    setPage(nextPage);
  }

  async function hideProduct(product) {
    if (!session || session.role !== 'ADMIN') return;

    setHidingId(product.id);
    setActionError('');
    setActionNotice('');
    try {
      const response = await fetch(
        `/api/products/${encodeURIComponent(product.id)}/visibility`,
        {
          method: 'PATCH',
          headers: {
            Authorization: `Bearer ${session.accessToken}`,
            'Content-Type': 'application/json'
          },
          body: JSON.stringify({ active: false })
        }
      );

      if (response.status === 401) {
        expireSession('Your session expired. Please sign in again.');
        return;
      }
      if (!response.ok) {
        throw new Error(await responseError(response));
      }

      setActionNotice(`${product.name} was hidden.`);
      setRefreshKey((current) => current + 1);
    } catch (error) {
      setActionError(error.message || `Unable to hide ${product.name}.`);
    } finally {
      setHidingId(null);
    }
  }

  return (
    <main className="app-shell min-vh-100">
      <header className="app-header">
        <div className="container d-flex align-items-center justify-content-between gap-3 py-3">
          <a className="brand-link" href="/" aria-label="Catalog Search home">
            <span className="brand-mark" aria-hidden="true">C</span>
            <span>
              <span className="brand-name d-block">Catalog</span>
              <span className="brand-caption d-block">Product search</span>
            </span>
          </a>
          {session && (
            <div className="d-flex align-items-center gap-3">
              <span className="role-badge">{session.role}</span>
              <button className="btn btn-sm btn-outline-secondary" onClick={handleSignOut}>
                Sign out
              </button>
            </div>
          )}
        </div>
      </header>

      <div className="container app-content py-4 py-lg-5">
        {!session ? (
          <section className="auth-card card border-0 shadow-sm mx-auto" aria-labelledby="sign-in-title">
            <div className="card-body p-4 p-md-5">
              <p className="eyebrow mb-2">SEARCHHUB CATALOG</p>
              <h1 id="sign-in-title" className="h3 mb-2">Sign in to continue</h1>
              <p className="text-secondary mb-4">Use your catalog account to search products.</p>

              {loginNotice && <div className="alert alert-info" role="status">{loginNotice}</div>}
              {loginError && <div className="alert alert-danger" role="alert">{loginError}</div>}

              <form onSubmit={handleLogin}>
                <div className="mb-3">
                  <label className="form-label" htmlFor="username">Username</label>
                  <input
                    className="form-control"
                    id="username"
                    name="username"
                    autoComplete="username"
                    value={credentials.username}
                    onChange={(event) => setCredentials({ ...credentials, username: event.target.value })}
                    required
                  />
                </div>
                <div className="mb-4">
                  <label className="form-label" htmlFor="password">Password</label>
                  <input
                    className="form-control"
                    id="password"
                    name="password"
                    type="password"
                    autoComplete="current-password"
                    value={credentials.password}
                    onChange={(event) => setCredentials({ ...credentials, password: event.target.value })}
                    required
                  />
                </div>
                <button className="btn btn-primary w-100" type="submit" disabled={loggingIn}>
                  {loggingIn ? 'Signing in…' : 'Sign in'}
                </button>
                {loggingIn && <p className="small text-secondary mt-3 mb-0" role="status">Authenticating…</p>}
              </form>
            </div>
          </section>
        ) : (
          <section aria-labelledby="catalog-title">
            <div className="page-heading mb-4">
              <p className="eyebrow mb-2">PRODUCT CATALOG</p>
              <h1 id="catalog-title" className="display-6 fw-semibold mb-2">Find a product</h1>
              <p className="text-secondary mb-0">Search active products by name prefix or category.</p>
            </div>

            <div className="card border-0 shadow-sm mb-4">
              <div className="card-body p-3 p-md-4">
                <div className="row g-3 align-items-start">
                  <div className="col-12 col-md-8">
                    <label className="form-label" htmlFor="product-query">Name</label>
                    <input
                      id="product-query"
                      className="form-control"
                      type="search"
                      value={query}
                      onChange={handleQueryChange}
                      placeholder="Start typing a product name"
                      aria-describedby="prefix-help"
                    />
                    <div id="prefix-help" className="form-text">Search matches from the beginning of a name.</div>
                  </div>
                  <div className="col-12 col-md-4">
                    <label className="form-label" htmlFor="category-filter">Category</label>
                    <select
                      id="category-filter"
                      className="form-select"
                      value={category}
                      onChange={handleCategoryChange}
                    >
                      <option value="">All categories</option>
                      {CATEGORIES.map((item) => <option key={item} value={item}>{item}</option>)}
                    </select>
                  </div>
                </div>
              </div>
            </div>

            <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
              <div>
                <h2 className="h5 mb-1">Search results</h2>
                {searchResult && (
                  <p className="text-secondary small mb-0">
                    {searchResult.total.toLocaleString()} {searchResult.total === 1 ? 'product' : 'products'} found
                  </p>
                )}
              </div>
              {(searchLoading || query !== debouncedQuery) && (
                <span className="small text-secondary" role="status" aria-live="polite">
                  {query !== debouncedQuery ? 'Waiting to search…' : 'Loading products…'}
                </span>
              )}
            </div>

            {searchError && <div className="alert alert-danger" role="alert">{searchError}</div>}
            {actionError && <div className="alert alert-danger" role="alert">{actionError}</div>}
            {actionNotice && <div className="alert alert-success" role="status">{actionNotice}</div>}

            {searchResult && searchResult.items.length > 0 && (
              <>
                <div className="table-responsive card border-0 shadow-sm">
                  <table className="table table-hover align-middle mb-0">
                    <thead className="table-light">
                      <tr>
                        <th scope="col">Product</th>
                        <th scope="col">Category</th>
                        <th scope="col" className="text-end">Price</th>
                        {session.role === 'ADMIN' && <th scope="col" className="text-end">Actions</th>}
                      </tr>
                    </thead>
                    <tbody>
                      {searchResult.items.map((product) => (
                        <tr key={product.id}>
                          <th scope="row">
                            <span className="d-block">{product.name}</span>
                            <span className="small text-secondary">{product.id}</span>
                          </th>
                          <td>{product.category}</td>
                          <td className="text-end text-nowrap">{currency.format(product.priceCents / 100)}</td>
                          {session.role === 'ADMIN' && (
                            <td className="text-end">
                              <button
                                className="btn btn-sm btn-outline-danger"
                                onClick={() => hideProduct(product)}
                                disabled={hidingId === product.id}
                                aria-label={`Hide ${product.name}`}
                              >
                                {hidingId === product.id ? 'Hiding…' : 'Hide'}
                              </button>
                            </td>
                          )}
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <nav className="d-flex justify-content-between align-items-center gap-3 mt-3" aria-label="Search result pages">
                  <button
                    className="btn btn-outline-secondary"
                    onClick={() => changePage(page - 1)}
                    disabled={page === 0 || searchLoading}
                  >
                    Previous
                  </button>
                  <span className="small text-secondary" aria-live="polite">
                    Page {searchResult.totalPages === 0 ? 0 : page + 1} of {searchResult.totalPages}
                  </span>
                  <button
                    className="btn btn-outline-secondary"
                    onClick={() => changePage(page + 1)}
                    disabled={page + 1 >= searchResult.totalPages || searchLoading}
                  >
                    Next
                  </button>
                </nav>
              </>
            )}

            {searchResult && searchResult.items.length === 0 && !searchLoading && !searchError && (
              <div className="empty-state card border-0 shadow-sm text-center p-4 p-md-5">
                <h3 className="h5">No products found</h3>
                <p className="text-secondary mb-0">Try a different name prefix or category.</p>
              </div>
            )}
          </section>
        )}
      </div>
    </main>
  );
}
