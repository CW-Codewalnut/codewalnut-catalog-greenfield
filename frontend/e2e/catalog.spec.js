import { test, expect } from '@playwright/test';

async function signIn(page, username = 'viewer', password = 'ViewerDemo123!') {
  await page.getByLabel('Username').fill(username);
  await page.getByLabel('Password').fill(password);
  await page.getByRole('button', { name: 'Sign in' }).click();
}

async function loginToken(request, username, password) {
  const response = await request.post('/api/auth/login', {
    data: { username, password }
  });
  expect(response.ok()).toBeTruthy();
  return (await response.json()).accessToken;
}

async function setProductActive(request, token, id, active) {
  const response = await request.patch(`/api/products/${id}/visibility`, {
    headers: { Authorization: `Bearer ${token}` },
    data: { active }
  });
  expect(response.status()).toBe(204);
}

function searchResponse(items, page = 0, total = items.length, totalPages = total ? 1 : 0) {
  return { items, page, size: 20, total, totalPages };
}

test('viewer can search, filter and paginate results against the local API', async ({ page, request }) => {
  const adminToken = await loginToken(request, 'admin', 'AdminDemo123!');
  await setProductActive(request, adminToken, 'FIX-001', true);
  await page.goto('/');
  await signIn(page);
  await page.getByLabel('Name prefix').fill('alpha');
  await page.getByLabel('Category').selectOption('TOOLS');
  await expect(page.getByText('3 products found')).toBeVisible();
  await expect(page.getByText('Alpha Drill').first()).toBeVisible();
  await expect(page.getByRole('button', { name: 'Hide Alpha Drill' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Next' })).toBeEnabled();
  await page.getByRole('button', { name: 'Next' }).click();
  await expect(page.getByText('Alpha Driver')).toBeVisible();
  await expect(page.getByText('Page 2 of 2')).toBeVisible();

  await page.getByLabel('Category').selectOption('OFFICE');
  await expect(page.getByText('Alpha Notebook')).toBeVisible();
  await expect(page.getByText('Page 1 of 1')).toBeVisible();
});

test('invalid credentials show an error and do not enter the catalog', async ({ page }) => {
  await page.goto('/');
  await signIn(page, 'viewer', 'incorrect');
  await expect(page.getByRole('alert')).toHaveText('Invalid username or password');
  await expect(page.getByRole('heading', { name: 'Sign in to continue' })).toBeVisible();
});

test('admin can hide a product and viewer has no hide action', async ({ page, request }) => {
  const adminToken = await loginToken(request, 'admin', 'AdminDemo123!');
  await setProductActive(request, adminToken, 'FIX-001', true);
  await page.goto('/');
  await signIn(page);
  await page.getByLabel('Name prefix').fill('alpha');
  await page.getByLabel('Category').selectOption('TOOLS');
  await expect(page.getByText('Alpha Drill').first()).toBeVisible();
  await expect(page.getByRole('button', { name: 'Hide Alpha Drill' })).toHaveCount(0);

  await page.getByRole('button', { name: 'Sign out' }).click();
  await signIn(page, 'admin', 'AdminDemo123!');
  await page.getByLabel('Name prefix').fill('alpha');
  await page.getByLabel('Category').selectOption('TOOLS');

  try {
    await expect(page.getByText('3 products found')).toBeVisible();
    const firstDrill = page.getByRole('row').filter({ hasText: 'FIX-001' });
    await firstDrill.getByRole('button', { name: 'Hide Alpha Drill' }).click();
    await expect(page.getByText('2 products found')).toBeVisible();
    await expect(page.getByText('FIX-001')).toHaveCount(0);
  } finally {
    await setProductActive(request, adminToken, 'FIX-001', true);
  }
});

test('debounces typing and keeps the newest search when an older response is delayed', async ({ page }) => {
  const searchedQueries = [];
  await page.route('**/api/products/search*', async (route) => {
    const query = new URL(route.request().url()).searchParams.get('q');
    searchedQueries.push(query);

    if (query === 'alpha') {
      await new Promise((resolve) => setTimeout(resolve, 700));
      try {
        await route.fulfill({
          json: searchResponse([{
            id: 'OLD',
            name: 'Old Result',
            category: 'TOOLS',
            priceCents: 100
          }])
        });
      } catch {
        // The UI should abort this response when the user enters a newer query.
      }
      return;
    }

    await route.fulfill({
      json: query === 'alpha d'
        ? searchResponse([{
          id: 'FIX-003',
          name: 'Alpha Driver',
          category: 'TOOLS',
          priceCents: 9000
        }])
        : searchResponse([])
    });
  });

  await page.goto('/');
  await signIn(page);
  const input = page.getByLabel('Name prefix');
  await input.pressSequentially('alpha', { delay: 35 });
  await page.waitForRequest((request) =>
    request.url().includes('/api/products/search') &&
    new URL(request.url()).searchParams.get('q') === 'alpha'
  );
  await input.fill('alpha d');
  await expect(page.getByText('Alpha Driver')).toBeVisible();
  await page.waitForTimeout(800);
  await expect(page.getByText('Alpha Driver')).toBeVisible();
  await expect(page.getByText('Old Result')).toHaveCount(0);
  expect(searchedQueries.filter((query) => query && query.length < 5)).toEqual([]);
});

test('a search 401 clears the session and prompts for sign-in', async ({ page }) => {
  await page.route('**/api/products/search*', async (route) => {
    await route.fulfill({ status: 401, json: { detail: 'Unauthorized' } });
  });

  await page.goto('/');
  await signIn(page);
  await expect(page.getByText('Your session expired. Please sign in again.')).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Sign in to continue' })).toBeVisible();
});
