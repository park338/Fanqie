import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';

afterEach(() => vi.unstubAllGlobals());

it('shows login before loading any private business data and reports wrong credentials', async () => {
  const fetchMock = vi.fn(() => Promise.resolve(new Response(JSON.stringify({ message: '请先登录' }), { status: 401 })));
  vi.stubGlobal('fetch', fetchMock);
  render(<App />);
  await screen.findByRole('button', { name: '登录' });
  expect(fetchMock.mock.calls).toHaveLength(1);
  const user = userEvent.setup();
  await user.type(screen.getByLabelText('用户名'), 'student');
  await user.type(screen.getByLabelText('密码', { exact: true }), 'wrongpass');
  await user.click(screen.getByRole('button', { name: '登录' }));
  await screen.findByRole('alert');
  expect(screen.queryByText('25:00')).not.toBeInTheDocument();
});
