"""Generate Gongmu's offline vertical motion-comic clips.

Each clip is a 9:16, 12-second Ken Burns motion of an original poster, paired
with a short, procedurally composed ambient cue. The files are intentionally
bundled in res/raw so the Watch feed works without a network connection.

Requires: Python 3.12+, numpy, imageio-ffmpeg, Pillow (optional), and ffmpeg
with libx264 + AAC (the binary bundled by imageio-ffmpeg works).
"""

from __future__ import annotations

import math
import subprocess
import tempfile
import wave
from pathlib import Path

import imageio_ffmpeg
import numpy as np

ROOT = Path(__file__).resolve().parent.parent
POSTERS = ROOT / "artwork" / "posters"
OUT_DIR = ROOT / "app" / "src" / "main" / "res" / "raw"
FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()

DURATION = 12.0
WIDTH, HEIGHT = 540, 960
FPS = 24
SR = 44100

# root is a MIDI note. The arpeggio is a list of semitone offsets from root.
CLIPS = [
    {
        "key": "fog",
        "poster": "fog-changan.png",
        "root": 50,
        "pad": [0, 7, 12, 15],
        "arp": [12, 19, 15, 17, 22, 19, 15, 12, 12, 15, 19, 22, 19, 15, 12, 7],
        "step": 0.75,
        "mood": "night",
        "pan": (-16, 12),
    },
    {
        "key": "sunset",
        "poster": "sunset-space.png",
        "root": 48,
        "pad": [0, 7, 12, 16],
        "arp": [12, 19, 16, 12, 14, 19, 16, 12, 12, 16, 19, 24, 19, 16, 14, 12],
        "step": 0.75,
        "mood": "warm",
        "pan": (0, -20),
    },
    {
        "key": "cat",
        "poster": "cat-room.png",
        "root": 53,
        "pad": [0, 7, 12, 16],
        "arp": [12, 16, 19, 24, 21, 19, 16, 19, 24, 26, 24, 19, 16, 19, 21, 24, 19, 16, 12, 16, 19, 24, 21, 19],
        "step": 0.5,
        "mood": "playful",
        "pan": (8, -4),
    },
    {
        "key": "heart",
        "poster": "cyber-heart.png",
        "root": 45,
        "pad": [0, 7, 12, 15],
        "arp": [12, 19, 15, 12, 22, 19, 15, 10, 12, 19, 15, 17, 22, 19, 15, 12],
        "step": 0.75,
        "mood": "pulse",
        "pan": (-10, 16),
    },
    {
        "key": "midnight",
        "poster": "midnight-letter.png",
        "root": 52,
        "pad": [0, 7, 12, 15],
        "arp": [12, 19, 16, 12, 19, 22, 19, 15, 12, 15, 19, 16, 24, 19, 15, 12],
        "step": 0.75,
        "mood": "night",
        "pan": (12, -10),
    },
    {
        "key": "summer",
        "poster": "summer-sea.png",
        "root": 55,
        "pad": [0, 7, 12, 16],
        "arp": [12, 19, 16, 23, 21, 19, 16, 12, 14, 19, 21, 24, 23, 19, 16, 12],
        "step": 0.75,
        "mood": "warm",
        "pan": (10, 8),
    },
    {
        "key": "inn",
        "poster": "mountain-inn.png",
        "root": 50,
        "pad": [0, 7, 12, 14],
        "arp": [12, 14, 19, 16, 21, 19, 16, 14, 12, 16, 19, 21, 24, 21, 19, 16],
        "step": 0.75,
        "mood": "warm",
        "pan": (-8, 14),
    },
    {
        "key": "moon",
        "poster": "paper-moon.png",
        "root": 57,
        "pad": [0, 7, 12, 16],
        "arp": [12, 19, 16, 21, 19, 24, 21, 19, 16, 19, 12, 16, 19, 24, 19, 16],
        "step": 0.75,
        "mood": "lullaby",
        "pan": (0, 0),
    },
    # ---- Episode 2 variants: same original posters, alternate camera drift and score ----
    {
        "key": "fog_ep2",
        "poster": "fog-changan.png",
        "root": 52,
        "pad": [0, 7, 12, 15],
        "arp": [12, 19, 15, 17, 22, 19, 15, 12, 17, 19, 22, 24, 22, 19, 15, 12],
        "step": 0.75,
        "mood": "night",
        "pan": (18, -10),
    },
    {
        "key": "sunset_ep2",
        "poster": "sunset-space.png",
        "root": 50,
        "pad": [0, 7, 12, 16],
        "arp": [12, 16, 19, 24, 19, 16, 14, 12, 12, 19, 16, 14, 19, 24, 19, 16],
        "step": 0.75,
        "mood": "warm",
        "pan": (-10, 14),
    },
    {
        "key": "cat_ep2",
        "poster": "cat-room.png",
        "root": 55,
        "pad": [0, 7, 12, 16],
        "arp": [19, 24, 21, 19, 16, 19, 24, 26, 24, 21, 19, 16, 19, 21, 24, 19, 16, 19, 21, 24, 26, 24, 21, 19],
        "step": 0.5,
        "mood": "playful",
        "pan": (-4, 8),
    },
    {
        "key": "heart_ep2",
        "poster": "cyber-heart.png",
        "root": 47,
        "pad": [0, 7, 12, 15],
        "arp": [12, 15, 19, 22, 19, 15, 12, 10, 12, 17, 19, 22, 24, 22, 19, 15],
        "step": 0.75,
        "mood": "pulse",
        "pan": (12, -10),
    },
    {
        "key": "midnight_ep2",
        "poster": "midnight-letter.png",
        "root": 54,
        "pad": [0, 7, 12, 15],
        "arp": [12, 19, 16, 12, 19, 22, 19, 15, 17, 19, 22, 24, 22, 19, 16, 12],
        "step": 0.75,
        "mood": "night",
        "pan": (-14, 10),
    },
    {
        "key": "summer_ep2",
        "poster": "summer-sea.png",
        "root": 57,
        "pad": [0, 7, 12, 16],
        "arp": [12, 16, 19, 23, 21, 19, 16, 14, 12, 19, 21, 24, 23, 19, 16, 12],
        "step": 0.75,
        "mood": "warm",
        "pan": (-8, -6),
    },
    {
        "key": "inn_ep2",
        "poster": "mountain-inn.png",
        "root": 52,
        "pad": [0, 7, 12, 14],
        "arp": [14, 19, 16, 21, 19, 16, 14, 12, 16, 19, 21, 24, 21, 19, 16, 12],
        "step": 0.75,
        "mood": "warm",
        "pan": (12, -8),
    },
    {
        "key": "moon_ep2",
        "poster": "paper-moon.png",
        "root": 59,
        "pad": [0, 7, 12, 16],
        "arp": [12, 19, 16, 21, 19, 24, 21, 19, 16, 19, 12, 16, 19, 24, 19, 16],
        "step": 0.75,
        "mood": "lullaby",
        "pan": (8, 0),
    },
]


def midi(note: float) -> float:
    return 440.0 * (2.0 ** ((note - 69) / 12.0))


def make_audio(clip: dict) -> np.ndarray:
    """Return a stereo float32 array with a gentle, clip-specific ambience."""
    n = int(SR * DURATION)
    t = np.arange(n, dtype=np.float64) / SR
    root = clip["root"]
    step = clip["step"]
    mood = clip["mood"]
    rng = np.random.default_rng(root * 97 + 13)
    left = np.zeros(n, dtype=np.float64)
    right = np.zeros(n, dtype=np.float64)

    # Soft evolving pad.
    for i, semitone in enumerate(clip["pad"]):
        freq = midi(root + semitone)
        detune = 1.0 + (i - 1.5) * 0.0009
        mod = 0.72 + 0.28 * np.sin(2 * math.pi * (0.055 + i * 0.011) * t + i * 0.8)
        tone = np.sin(2 * math.pi * freq * detune * t + i * 0.7)
        tone += 0.22 * np.sin(2 * math.pi * freq * 2.003 * t + i)
        weight = 0.19 / (1.0 + i * 0.5)
        left += tone * mod * weight * (1.0 + 0.08 * i)
        right += tone * mod * weight * (1.0 - 0.05 * i)
    sub = np.sin(2 * math.pi * midi(root - 12) * t) * 0.11
    left += sub
    right += sub

    # Music-box / pluck arpeggio with soft panning.
    count = int(DURATION / step)
    for i in range(count):
        start = i * step
        start_idx = int(start * SR)
        length = min(int(2.4 * SR), n - start_idx)
        if length <= 0:
            continue
        tt = np.arange(length) / SR
        freq = midi(root + clip["arp"][i % len(clip["arp"])])
        if mood == "lullaby":
            env = np.minimum(1.0, tt * 120) * np.exp(-2.8 * tt)
            wave_ = np.sin(2 * math.pi * freq * tt) + 0.28 * np.sin(2 * math.pi * 2 * freq * tt)
            gain = 0.15
        elif mood == "playful":
            env = np.minimum(1.0, tt * 180) * np.exp(-5.0 * tt)
            wave_ = np.sin(2 * math.pi * freq * tt) + 0.42 * np.sin(2 * math.pi * 2 * freq * tt)
            wave_ += 0.12 * np.sin(2 * math.pi * 3 * freq * tt)
            gain = 0.16
        elif mood == "pulse":
            env = np.minimum(1.0, tt * 90) * np.exp(-4.0 * tt)
            wave_ = np.sin(2 * math.pi * freq * tt) + 0.3 * np.sign(np.sin(2 * math.pi * 0.5 * freq * tt)) * 0.25
            gain = 0.14
        else:
            env = np.minimum(1.0, tt * 85) * np.exp(-3.2 * tt)
            wave_ = np.sin(2 * math.pi * freq * tt) + 0.3 * np.sin(2 * math.pi * 2 * freq * tt)
            gain = 0.145
        note = wave_ * env * gain
        pan = [0.34, 0.5, 0.66][i % 3]
        left[start_idx:start_idx + length] += note * math.sqrt(1.0 - pan)
        right[start_idx:start_idx + length] += note * math.sqrt(pan)

    # Low mechanical heartbeat for the cyber clip.
    if mood == "pulse":
        for i in range(12):
            start = i * 1.0
            start_idx = int(start * SR)
            length = min(int(0.22 * SR), n - start_idx)
            tt = np.arange(length) / SR
            freq = 68 - 32 * tt
            thump = np.sin(2 * math.pi * np.cumsum(freq) / SR) * np.exp(-15 * tt) * 0.2
            left[start_idx:start_idx + length] += thump
            right[start_idx:start_idx + length] += thump

    # Very quiet air texture, slightly different in each channel.
    noise_l = rng.normal(0.0, 1.0, n)
    noise_r = rng.normal(0.0, 1.0, n)
    kernel = np.exp(-np.arange(180) / 32.0)
    kernel /= kernel.sum()
    air_l = np.convolve(noise_l, kernel, mode="same")
    air_r = np.convolve(noise_r, kernel, mode="same")
    left += air_l * 0.018
    right += air_r * 0.018

    # Global fades keep looping gentle in the app.
    fade_in = np.minimum(1.0, t / 0.6)
    fade_out = np.minimum(1.0, (DURATION - t) / 1.1)
    fade = np.clip(fade_in * fade_out, 0.0, 1.0)
    stereo = np.stack([left * fade, right * fade], axis=1)
    peak = float(np.max(np.abs(stereo)))
    if peak > 0:
        stereo *= 0.64 / peak
    return stereo.astype(np.float32)


def write_wav(path: Path, stereo: np.ndarray) -> None:
    mono = np.clip(stereo * 32767.0, -32768, 32767).astype("<i2")
    with wave.open(str(path), "wb") as fh:
        fh.setnchannels(2)
        fh.setsampwidth(2)
        fh.setframerate(SR)
        fh.writeframes(mono.tobytes())


def render(clip: dict, work: Path) -> Path:
    poster = POSTERS / clip["poster"]
    if not poster.exists():
        raise FileNotFoundError(f"Missing poster: {poster}")
    audio = work / f"{clip['key']}.wav"
    silent_video = work / f"{clip['key']}_video.mp4"
    final = OUT_DIR / f"watch_{clip['key']}.mp4"
    write_wav(audio, make_audio(clip))

    frames = int(DURATION * FPS)
    pan_x, pan_y = clip["pan"]
    # Single still -> zoompan produces the full 288-frame clip.
    # The gentle drift and grain keep the image alive without a heavy animation.
    vf = (
        "scale=1080:1920:force_original_aspect_ratio=increase,"
        "crop=1080:1920,"
        f"zoompan=z='1.035+0.065*on/{frames - 1}':"
        f"x='iw/2-(iw/zoom/2)+({pan_x})*on/{frames - 1}':"
        f"y='ih/2-(ih/zoom/2)+({pan_y})*on/{frames - 1}':"
        f"d={frames}:s={WIDTH}x{HEIGHT}:fps={FPS},"
        "eq=saturation=1.065:contrast=1.025:brightness=-0.012,"
        "noise=alls=3:allf=t+u,"
        "format=yuv420p"
    )
    subprocess.run(
        [
            FFMPEG, "-y", "-hide_banner", "-loglevel", "error",
            "-i", str(poster),
            "-vf", vf,
            "-frames:v", str(frames),
            "-an", "-c:v", "libx264", "-preset", "medium", "-crf", "25",
            "-pix_fmt", "yuv420p", "-movflags", "+faststart",
            str(silent_video),
        ],
        check=True,
    )
    subprocess.run(
        [
            FFMPEG, "-y", "-hide_banner", "-loglevel", "error",
            "-i", str(silent_video), "-i", str(audio),
            "-map", "0:v:0", "-map", "1:a:0",
            "-c:v", "copy", "-c:a", "aac", "-b:a", "112k",
            "-t", str(DURATION), "-shortest", "-movflags", "+faststart",
            str(final),
        ],
        check=True,
    )
    return final


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="gongmu-clips-") as temp:
        work = Path(temp)
        for clip in CLIPS:
            target = render(clip, work)
            print(f"{target.name}: {target.stat().st_size / 1024:.1f} KB")


if __name__ == "__main__":
    main()
