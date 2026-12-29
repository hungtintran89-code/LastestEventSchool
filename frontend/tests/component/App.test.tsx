import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import App from '../../src/app/App';

const JSON_HEADERS = { 'Content-Type': 'application/json' };

it('renders the feed shell and the successful connection state', async () => {
  vi.stubGlobal(
    'fetch',
    vi
      .fn()
      .mockResolvedValue(
        new Response('{"status":"UP"}', { headers: JSON_HEADERS }),
      ),
  );
  render(<App />);
  expect(
    screen.getByRole('heading', { name: 'Thông báo mới nhất' }),
  ).toBeInTheDocument();
  expect(await screen.findByText('Máy chủ đã sẵn sàng.')).toBeInTheDocument();
  expect(
    screen.getByText('Thông báo sẽ xuất hiện khi nguồn dữ liệu được kết nối.'),
  ).toBeInTheDocument();
});

it('lets the user retry a failed connection', async () => {
  const fetchMock = vi
    .fn()
    .mockRejectedValueOnce(new TypeError('offline'))
    .mockResolvedValueOnce(
      new Response('{"status":"UP"}', { headers: JSON_HEADERS }),
    );
  vi.stubGlobal('fetch', fetchMock);
  render(<App />);
  await screen.findByText('Chưa kết nối được máy chủ. Bạn có thể thử lại.');
  fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }));
  await screen.findByText('Máy chủ đã sẵn sàng.');
  expect(fetchMock).toHaveBeenCalledTimes(2);
});

it('cancels the request when the component unmounts', async () => {
  const fetchMock = vi.fn().mockReturnValue(new Promise(() => {}));
  vi.stubGlobal('fetch', fetchMock);
  const view = render(<App />);
  await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
  const options = fetchMock.mock.calls[0]?.[1] as RequestInit;
  view.unmount();
  expect(options.signal?.aborted).toBe(true);
});
