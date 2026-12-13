import '@testing-library/jest-dom';
import { act, render, screen } from '@testing-library/react';
import TaxInvoiceNotice from './TaxInvoiceNotice';
import { taxInvoiceApi } from '../services/taxInvoiceApi';

jest.mock('react-router-dom', () => ({ useNavigate: () => jest.fn() }));
jest.mock('../services/taxInvoiceApi', () => ({ taxInvoiceApi: { unread: jest.fn() } }));

afterEach(() => jest.useRealTimers());

test('refreshes the unread count after a read and ignores an older poll response', async () => {
  jest.useFakeTimers();
  let resolvePoll;
  const pendingPoll = new Promise((resolve) => { resolvePoll = resolve; });
  taxInvoiceApi.unread.mockResolvedValueOnce({ count: 7 })
    .mockReturnValueOnce(pendingPoll)
    .mockResolvedValueOnce({ count: 6 });

  await act(async () => {
    render(<TaxInvoiceNotice />);
  });
  expect(screen.getByRole('button', { name: 'Yêu cầu hóa đơn thuế: 7 chưa đọc' })).toBeInTheDocument();

  act(() => jest.advanceTimersByTime(30000));
  expect(taxInvoiceApi.unread).toHaveBeenCalledTimes(2);

  await act(async () => {
    window.dispatchEvent(new Event('tax-invoice-read'));
  });
  expect(screen.getByRole('button', { name: 'Yêu cầu hóa đơn thuế: 6 chưa đọc' })).toBeInTheDocument();

  await act(async () => {
    resolvePoll({ count: 7 });
  });
  expect(screen.getByRole('button', { name: 'Yêu cầu hóa đơn thuế: 6 chưa đọc' })).toBeInTheDocument();
});
