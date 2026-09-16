import { useEffect, useRef, useState } from 'react';
import { Headphones, Pause, Play, Volume2, VolumeX } from 'lucide-react';

const tracks = [
  { id: 'rain', name: '轻雨', src: '/audio/rain.mp3' },
  { id: 'office', name: '办公室环境', src: '/audio/office.mp3' },
  { id: 'typing', name: '键盘打字', src: '/audio/typing.mp3' }
];
const preferenceKey = 'fanqie:ambient-sound';
const defaultVolume = 0.4;

function readPreferences() {
  try {
    const value = JSON.parse(localStorage.getItem(preferenceKey) ?? '{}') as { trackId?: unknown; volume?: unknown };
    return {
      trackId: tracks.some(track => track.id === value.trackId) ? value.trackId as string : tracks[0].id,
      volume: typeof value.volume === 'number' && Number.isFinite(value.volume)
        ? Math.min(1, Math.max(0, value.volume))
        : defaultVolume
    };
  } catch {
    return { trackId: tracks[0].id, volume: defaultVolume };
  }
}

export default function AmbientSound() {
  const audio = useRef<HTMLAudioElement>(null);
  const [trackId, setTrackId] = useState(() => readPreferences().trackId);
  const [volume, setVolume] = useState(() => readPreferences().volume);
  const [playing, setPlaying] = useState(false);
  const [error, setError] = useState('');
  const track = tracks.find(value => value.id === trackId) ?? tracks[0];

  useEffect(() => {
    if (audio.current) audio.current.volume = volume;
    try {
      localStorage.setItem(preferenceKey, JSON.stringify({ trackId, volume }));
    } catch {
      // Audio preferences are optional when storage is unavailable.
    }
  }, [trackId, volume]);

  async function togglePlayback() {
    if (!audio.current) return;
    setError('');
    if (playing) {
      audio.current.pause();
      setPlaying(false);
      return;
    }
    try {
      await audio.current.play();
      setPlaying(true);
    } catch {
      setError('环境音暂时无法播放');
      setPlaying(false);
    }
  }

  return <section className="ambient-sound" aria-labelledby="ambient-sound-title">
    <h3 id="ambient-sound-title"><Headphones size={15} />环境音</h3>
    <label htmlFor="ambient-sound-track">环境音类型</label>
    <select
      id="ambient-sound-track"
      value={track.id}
      onChange={event => {
        audio.current?.pause();
        setTrackId(event.target.value);
        setPlaying(false);
        setError('');
      }}
    >
      {tracks.map(value => <option key={value.id} value={value.id}>{value.name}</option>)}
    </select>
    <audio ref={audio} aria-label="环境音播放器" src={track.src} loop preload="metadata" onError={() => setError('环境音文件加载失败')} />
    <div className="ambient-sound-volume">
      <label htmlFor="ambient-sound-volume-input">
        <span>环境音音量</span>
        <output>{Math.round(volume * 100)}%</output>
      </label>
      <div className="ambient-sound-volume-control">
        {volume === 0 ? <VolumeX size={15} aria-hidden="true" /> : <Volume2 size={15} aria-hidden="true" />}
        <input
          id="ambient-sound-volume-input"
          type="range"
          min="0"
          max="1"
          step="0.05"
          value={volume}
          aria-label="环境音音量"
          onChange={event => {
            const next = Number(event.target.value);
            setVolume(next);
            if (audio.current) audio.current.volume = next;
          }}
        />
      </div>
    </div>
    <button
      className="command compact ambient-sound-toggle"
      type="button"
      aria-label={playing ? '暂停环境音' : '播放环境音'}
      onClick={() => void togglePlayback()}
    >
      {playing ? <Pause size={15} /> : <Play size={15} />}
      {playing ? '暂停' : '播放'}
    </button>
    {error && <p className="ambient-sound-error" role="alert">{error}</p>}
  </section>;
}
