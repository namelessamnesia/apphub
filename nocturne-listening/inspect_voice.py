"""Inspect emulator WAVs locally, without sending passages or audio to a service.

Run with Python 3.11 and numpy. Example:
  python nocturne-listening/inspect_voice.py screens/*.wav
This is technical triage. Always audition the recordings to assess delivery, stress
and pronunciation. Pitch estimates are approximate, especially for creaky speech.
"""
import sys
import wave
from pathlib import Path

import numpy as np


def f0_estimates(signal, hz):
    """Normalized autocorrelation over 48 ms voiced windows. Reject noisy windows."""
    hop = hz // 50
    length = round(hz * 0.048)
    low = hz // 380
    high = hz // 68
    floor = max(0.006, np.abs(signal).max() * 0.03)
    for start in range(0, len(signal) - length, hop):
        window = signal[start:start + length]
        window = window - window.mean()
        if np.mean(window ** 2) < floor * floor:
            continue
        coef = np.correlate(window, window, "full")[length-1:length+high]
        power = np.r_[0., np.cumsum(window * window)]
        scale = power[length-np.arange(len(coef))] + power[-1] - power[:len(coef)]
        corr = 2 * coef / np.maximum(scale, 1e-9)
        peaks = np.where((corr[1:-1] >= corr[:-2]) & (corr[1:-1] > corr[2:]))[0] + 1
        peaks = peaks[(peaks >= low) & (peaks <= high)]
        if peaks.size:
            good = peaks[corr[peaks] >= max(0.62, 0.92 * corr[peaks].max())]
            if good.size:
                yield hz / good[0]


def inspect(path):
    with wave.open(str(path), "rb") as src:
        if src.getsampwidth() != 2 or src.getnchannels() != 1:
            raise ValueError(f"{path} must be mono PCM16")
        sr = src.getframerate()
        x = np.frombuffer(src.readframes(src.getnframes()), dtype="<i2") / 32768.
    hop = sr // 100
    if len(x) < hop or np.abs(x).max() < 0.001:
        raise ValueError(f"{path} is empty or silent")
    rms = np.sqrt(np.mean(x[:len(x)//hop*hop].reshape(-1, hop)**2, axis=1))
    quiet = rms < max(0.002, rms.max() * 0.015)
    runs = np.flatnonzero(np.diff(np.r_[False, quiet, False])).reshape(-1, 2)
    gaps = [str(round((b-a)*hop*1000/sr)) for a,b in runs if a and b < len(rms) and b-a >= 15]
    pitch = list(f0_estimates(x, sr))
    band = '/'.join(str(round(p)) for p in np.percentile(pitch, [10, 50, 90])) if pitch else '-'
    clips = int((np.abs(x) >= 32767/32768).sum())
    print(path.name, round(len(x)/sr, 2), clips, band, ','.join(gaps) or '-', sep='\t')


if __name__ == '__main__':
    print("WAV\tseconds\tfull_scale_samples\tF0_Hz_p10/p50/p90\tgaps_ms")
    for arg in sys.argv[1:]:
        inspect(Path(arg))
