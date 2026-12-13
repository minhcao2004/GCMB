import { act, render } from '@testing-library/react';
import { authApi } from '../../auth/services/authApi';
import { foodOrderApi } from '../services/foodOrderApi';
import ReceptionOrderSound from './ReceptionOrderSound';

let mockPath;
jest.mock('react-router-dom', () => ({ useLocation: () => ({ pathname: mockPath }) }));
jest.mock('../../auth/services/authApi', () => ({ authApi: { me: jest.fn() } }));
jest.mock('../services/foodOrderApi', () => ({ foodOrderApi: { staffOrders: jest.fn() } }));

const originalAudio = window.AudioContext;
const originalWebkit = window.webkitAudioContext;

function audio(state) {
  const oscillator = { frequency: { setValueAtTime: jest.fn() }, connect: jest.fn(), start: jest.fn(), stop: jest.fn() };
  const gain = { gain: { setValueAtTime: jest.fn(), exponentialRampToValueAtTime: jest.fn() }, connect: jest.fn() };
  return { state, currentTime: 1, destination: {}, createOscillator: jest.fn(() => oscillator),
    createGain: jest.fn(() => gain), resume: jest.fn().mockResolvedValue(), close: jest.fn().mockResolvedValue(), oscillator };
}

async function flush() { await act(async () => {}); }
async function poll() { await act(async () => { jest.advanceTimersByTime(5000); }); }

beforeEach(() => {
  jest.useFakeTimers();
  jest.resetAllMocks();
  mockPath = '/le-tan/booking';
  authApi.me.mockResolvedValue({ role: 'RECEPTIONIST' });
  foodOrderApi.staffOrders.mockResolvedValue([]);
});

afterEach(() => {
  jest.useRealTimers();
  window.AudioContext = originalAudio;
  window.webkitAudioContext = originalWebkit;
});

test('signals newly pending orders once and stops polling when the reception view closes', async () => {
  const context = audio('running');
  window.AudioContext = jest.fn(() => context);
  foodOrderApi.staffOrders.mockResolvedValueOnce([{ id: 'existing' }])
    .mockRejectedValueOnce(new Error('offline'))
    .mockResolvedValue([{ id: 'existing' }, { id: 'new' }]);
  const view = render(<ReceptionOrderSound />);
  await flush();
  expect(context.createOscillator).not.toHaveBeenCalled();
  await poll();
  expect(context.createOscillator).not.toHaveBeenCalled();
  await poll();
  expect(context.createOscillator).toHaveBeenCalledTimes(3);
  expect(context.oscillator.frequency.setValueAtTime.mock.calls.map(([value]) => value)).toEqual([880, 660, 880]);
  await poll();
  expect(context.createOscillator).toHaveBeenCalledTimes(3);
  view.unmount();
  await poll();
  expect(foodOrderApi.staffOrders).toHaveBeenCalledTimes(4);
  expect(context.close).toHaveBeenCalledTimes(1);
});

test('defers the chime until audio resumes after a user interaction', async () => {
  const context = audio('suspended');
  window.AudioContext = undefined;
  window.webkitAudioContext = jest.fn(() => context);
  context.resume.mockRejectedValueOnce(new Error('autoplay blocked')).mockImplementation(async () => { context.state = 'running'; });
  foodOrderApi.staffOrders.mockResolvedValueOnce([]).mockResolvedValue([{ id: 'new' }]);
  render(<ReceptionOrderSound />);
  await flush();
  await poll();
  expect(context.createOscillator).not.toHaveBeenCalled();
  await act(async () => document.dispatchEvent(new Event('pointerdown')));
  expect(context.resume).toHaveBeenCalledTimes(2);
  expect(context.createOscillator).toHaveBeenCalledTimes(3);
});

test('does not overlap slow polls and ignores results after unmounting', async () => {
  const context = audio('running');
  window.AudioContext = jest.fn(() => context);
  let resolve;
  foodOrderApi.staffOrders.mockImplementation(() => new Promise((done) => { resolve = done; }));
  const view = render(<ReceptionOrderSound />);
  await flush();
  await poll();
  expect(foodOrderApi.staffOrders).toHaveBeenCalledTimes(1);
  view.unmount();
  await act(async () => resolve([{ id: 'late' }]));
  expect(context.createOscillator).not.toHaveBeenCalled();
});

test.each([['/ke-toan', 'RECEPTIONIST'], ['/le-tan', 'ACCOUNTANT']])('does not poll on %s for %s', async (path, role) => {
  mockPath = path;
  authApi.me.mockResolvedValue({ role });
  render(<ReceptionOrderSound />);
  await flush();
  await poll();
  expect(foodOrderApi.staffOrders).not.toHaveBeenCalled();
});
