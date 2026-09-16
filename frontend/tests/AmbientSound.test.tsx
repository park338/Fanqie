import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import AmbientSound from '../src/AmbientSound';

let play: ReturnType<typeof vi.spyOn>;

beforeEach(() => {
  localStorage.clear();
  play = vi.spyOn(HTMLMediaElement.prototype, 'play');
  vi.spyOn(HTMLMediaElement.prototype, 'pause').mockImplementation(() => undefined);
  play.mockResolvedValue(undefined);
});

afterEach(() => {
  vi.restoreAllMocks();
  localStorage.clear();
});

it('waits for an explicit play action before starting the selected ambient sound', async () => {
  render(<AmbientSound />);
  const user = userEvent.setup();
  const audio = screen.getByLabelText('环境音播放器');

  expect(audio).not.toHaveAttribute('autoplay');
  expect(play).not.toHaveBeenCalled();

  await user.click(screen.getByRole('button', { name: '播放环境音' }));

  await waitFor(() => expect(play).toHaveBeenCalledTimes(1));
  expect(screen.getByRole('button', { name: '暂停环境音' })).toBeInTheDocument();
});

it('switches tracks and remembers the selected track and volume', async () => {
  const firstRender = render(<AmbientSound />);
  const user = userEvent.setup();
  const audio = screen.getByLabelText('环境音播放器');

  await user.selectOptions(screen.getByLabelText('环境音类型'), 'office');
  expect(audio).toHaveAttribute('src', '/audio/office.mp3');

  fireEvent.change(screen.getByRole('slider', { name: '环境音音量' }), { target: { value: '0.7' } });
  expect(audio).toHaveProperty('volume', 0.7);

  firstRender.unmount();
  render(<AmbientSound />);
  expect(screen.getByLabelText('环境音类型')).toHaveValue('office');
  expect(screen.getByRole('slider', { name: '环境音音量' })).toHaveValue('0.7');
});

it('explains when the browser cannot start the selected sound', async () => {
  play.mockRejectedValueOnce(new Error('playback blocked'));
  render(<AmbientSound />);
  const user = userEvent.setup();

  await user.click(screen.getByRole('button', { name: '播放环境音' }));

  expect(await screen.findByRole('alert')).toHaveTextContent('环境音暂时无法播放');
  expect(screen.getByRole('button', { name: '播放环境音' })).toBeInTheDocument();
});
