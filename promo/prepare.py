"""Builds the narration track and caption timings for the Fudoshin ad.

The voice is either one take of the whole script (VOICE), kept exactly as recorded, or
narration/01.wav ... 10.wav (one line each, VOICE = None), trimmed and laid out with gaps. Writes:
  build/narration.wav  the full voice track
  build/timing.txt     line and caption-chunk times, read by FudoshinAd.java

For one take, Whisper finds when each word is spoken (cached next to the audio as <name>_words.tsv),
and each caption break is moved to the silent gap the voice leaves there.
Caption chunks of separate lines split at sentence pauses found in the audio.

With --captions-only it writes build/timing-captions.txt instead, for the silent cut: no voice, and
each caption stays up long enough to read.
Run:  python -I promo/prepare.py [--captions-only]
"""
import difflib
import os
import re
import subprocess
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
SR = 48000
FRAME = 0.01  # seconds per loudness frame

# Captions for each line, split where the voice pauses.
CHUNKS = {
    1: ["You pick up your phone to check one thing.", "And an hour is gone."],
    2: ["Fudoshin helps you take that time back."],
    3: ["Give any app a daily limit.", "When time's up, it's blocked until midnight."],
    4: ["Block apps on a schedule,", "like every night from ten to seven.",
        "Lock a rule, and it can only get stricter."],
    5: ["Need to focus? Start a cold turkey.", "Block chosen apps, or everything but the essentials,",
        "for minutes, hours or days.", "Once it starts, it can't be stopped."],
    6: ["The adult filter blocks adult sites in every browser,", "and keeps SafeSearch on."],
    7: ["While protection is on, Fudoshin can't be uninstalled or switched off.",
        "Not even by you, in a weak moment."],
    8: ["Real emergency? You get two exits a month.", "Each one pauses your app rules for fifteen minutes."],
    9: ["No account.", "No ads.", "No internet access.", "Everything stays on your phone."],
    10: ["Fudoshin.", "An immovable mind.", "Free on Android."],
}
VOICE = "narration/elevenlabs/lauren.mp3"  # one take of the whole script, or None for 01.wav ... 10.wav
# Which pause (by order within the line) each caption break falls on, checked by ear against the audio.
BREAKS = {1: [0], 3: [0], 4: [0, 1], 5: [2, 4, 5], 6: [1], 7: [2], 8: [3], 9: [0, 1, 2], 10: [0, 1]}
LEAD = 0.45  # silence before the first line
GAP_AFTER = {1: 0.75, 2: 0.65, 3: 0.95, 4: 0.6, 5: 1.25, 6: 0.55, 7: 0.75, 8: 1.0, 9: 0.75}
TAIL = 2.4  # end card hold after the last line
MAX_PAUSE, KEEP_PAUSE = 1.0, 0.6  # pauses inside a line longer than this are shortened
# Silent cut: a caption is up for (characters / READ_CPS + READ_EXTRA) seconds, at least READ_MIN.
READ_CPS, READ_EXTRA, READ_MIN, READ_GAP = 16.0, 0.4, 1.3, 0.45


def load(i):
    return load_file(os.path.join(HERE, "narration", f"{i:02d}.wav"))


def load_file(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-ac", "1", "-ar", str(SR), "-f", "s16le", "-"],
                         capture_output=True, check=True).stdout
    return np.frombuffer(raw, dtype=np.int16).astype(np.float32) / 32768.0


def speech(x, min_pause=0.12):
    """Start and end of speech, and the pauses inside it, in seconds."""
    fr = int(SR * FRAME)
    n = len(x) // fr
    rms = np.sqrt((x[: n * fr].reshape(n, fr) ** 2).mean(axis=1))
    on = 20 * np.log10(rms + 1e-9) > -42
    # Speech runs from the first to the last stretch of 12+ loud frames, so a click or breath doesn't count.
    runs = np.flatnonzero(np.convolve(on.astype(int), np.ones(12, dtype=int), "valid") == 12)
    s, e = int(runs[0]), int(runs[-1]) + 12
    pauses, run = [], None
    for k in range(s, e):
        if not on[k]:
            run = k if run is None else run
        else:
            if run is not None and k - run >= round(min_pause / FRAME):
                pauses.append((run * FRAME, k * FRAME))
            run = None
    return s * FRAME, e * FRAME, pauses


def whisper_words(path):
    """(start, end, word) for each spoken word, from Whisper, cached as <name>_words.tsv."""
    cache = os.path.splitext(path)[0] + "_words.tsv"
    if not os.path.exists(cache):
        import whisper
        r = whisper.load_model("medium").transcribe(
            path, language="en", word_timestamps=True, condition_on_previous_text=False,
            initial_prompt="Fudoshin. SafeSearch. Cold turkey.")
        with open(cache, "w", encoding="utf-8", newline="\n") as f:
            for seg in r["segments"]:
                for w in seg["words"]:
                    f.write(f"{w['start']:.2f}\t{w['end']:.2f}\t{w['word'].strip()}\n")
    rows = [ln.split("\t") for ln in open(cache, encoding="utf-8").read().splitlines() if ln]
    return [(float(a), float(b), w) for a, b, w in rows]


NUMBERS = {"2": "two", "7": "seven", "10": "ten", "15": "fifteen"}


def norm(word):
    w = re.sub(r"[^a-z0-9']", "", word.lower().replace("\u2019", "'"))
    return NUMBERS.get(w, w)


def single_take():
    """Timing for one take of the whole script: the audio is used as recorded, with no gaps added."""
    path = os.path.join(HERE, VOICE)
    x = load_file(path)
    s, e, pauses = speech(x, min_pause=0.08)
    heard = whisper_words(path)

    # Match the script's words to the words Whisper heard, then time each caption chunk.
    script = [(i, k, w) for i in range(1, 11) for k, c in enumerate(CHUNKS[i]) for w in c.split()]
    times = [None] * len(script)
    sm = difflib.SequenceMatcher(None, [norm(w) for _, _, w in script], [norm(w) for _, _, w in heard],
                                 autojunk=False)
    for op, i1, i2, j1, j2 in sm.get_opcodes():
        if op == "equal":
            for d in range(i2 - i1):
                times[i1 + d] = heard[j1 + d][:2]
        elif op == "replace":  # e.g. "Fudoshin" heard as "Fudo Shin": share the heard span out evenly
            a, b = heard[j1][0], heard[j2 - 1][1]
            for d in range(i2 - i1):
                times[i1 + d] = (a + (b - a) * d / (i2 - i1), a + (b - a) * (d + 1) / (i2 - i1))
    for n, t in enumerate(times):
        assert t is not None, f"Whisper didn't hear the word '{script[n][2]}' in line {script[n][0]}"
    unmatched = len(script) - sum(b.size for b in sm.get_matching_blocks())
    print(f"{len(script)} script words, {unmatched} not matched word for word")

    chunks = []  # [line, k, text, start, end] in script order
    n = 0
    for i in range(1, 11):
        for k, c in enumerate(CHUNKS[i]):
            m = len(c.split())
            chunks.append([i, k, c, times[n][0], times[n + m - 1][1]])
            n += m
    # Move each break to the silent gap the voice leaves there (Whisper's word edges are approximate).
    chunks[0][3], chunks[-1][4] = s, e
    for a, b in zip(chunks, chunks[1:]):
        near = [p for p in pauses if p[1] > a[4] - 0.2 and p[0] < b[3] + 0.2]
        if near:
            p0, p1 = max(near, key=lambda p: p[1] - p[0])
            a[4], b[3] = p0, p1
        else:
            print(f"no pause found before: {b[2]}")

    rows = []
    for i in range(1, 11):
        cs = [c for c in chunks if c[0] == i]
        start, end = cs[0][3] + LEAD, cs[-1][4] + LEAD
        rows.append(f"line\t{i}\t{start:.3f}\t{end:.3f}")
        bounds = [start] + [LEAD + (a[4] + b[3]) / 2 for a, b in zip(cs, cs[1:])] + [end]
        for k, c in enumerate(cs):
            rows.append(f"chunk\t{i}\t{bounds[k]:.3f}\t{bounds[k + 1]:.3f}\t{c[2]}")
        print(f"line {i:2d}: {start:6.2f}-{end:6.2f}  ({end - start:.2f}s)")
    total = LEAD + e + TAIL
    track = np.zeros(int(total * SR), dtype=np.float32)
    seg = x[: int((e + 0.25) * SR)].copy()
    fade = int(0.012 * SR)
    seg[:fade] *= np.linspace(0, 1, fade)
    seg[-fade:] *= np.linspace(1, 0, fade)
    track[int(LEAD * SR): int(LEAD * SR) + len(seg)] = seg
    return total, track, rows


def reading_timing():
    """Timing for the silent cut: captions paced for reading, with a short beat between lines."""
    t, rows = LEAD, []
    for i in range(1, 11):
        bounds = [t]
        for c in CHUNKS[i]:
            t += max(READ_MIN, len(c) / READ_CPS + READ_EXTRA)
            bounds.append(t)
        rows.append(f"line\t{i}\t{bounds[0]:.3f}\t{t:.3f}")
        for k, c in enumerate(CHUNKS[i]):
            rows.append(f"chunk\t{i}\t{bounds[k]:.3f}\t{bounds[k + 1]:.3f}\t{c}")
        print(f"line {i:2d}: {bounds[0]:6.2f}-{t:6.2f}  ({t - bounds[0]:.2f}s)")
        t += READ_GAP
    return t - READ_GAP + TAIL, rows


def write_timing(name, total, rows):
    build = os.path.join(HERE, "build")
    os.makedirs(build, exist_ok=True)
    with open(os.path.join(build, name), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join([f"total\t{total:.3f}"] + rows) + "\n")


def main():
    if "--captions-only" in sys.argv[1:]:
        total, rows = reading_timing()
        write_timing("timing-captions.txt", total, rows)
        print(f"total {total:.2f}s")
        return
    if VOICE:
        total, track, rows = single_take()
    else:
        total, track, rows = separate_lines()
    peak = np.abs(track).max()
    if peak > 0.98:
        track *= 0.98 / peak
    write_timing("timing.txt", total, rows)
    pcm = (np.clip(track, -1, 1) * 32767).astype(np.int16).tobytes()
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", "-",
                    os.path.join(HERE, "build", "narration.wav")], input=pcm, check=True)
    print(f"total {total:.2f}s")


def separate_lines():
    """Timing for one file per line: each line is trimmed and the lines are laid out with gaps."""
    track = np.zeros(int(SR * 120), dtype=np.float32)
    t = LEAD
    rows = []
    for i in range(1, 11):
        x = load(i)
        s, e, pauses = speech(x)
        a, b = max(0.0, s - 0.05), min(len(x) / SR, e + 0.10)
        # Keep [a, b], minus the middle of any long pause.
        pieces, cur = [], a
        for p0, p1 in pauses:
            if p1 - p0 > MAX_PAUSE:
                cut = (p1 - p0 - KEEP_PAUSE) / 2
                pieces.append((cur, (p0 + p1) / 2 - cut))
                cur = (p0 + p1) / 2 + cut
        pieces.append((cur, b))
        seg = np.concatenate([x[int(p0 * SR): int(p1 * SR)] for p0, p1 in pieces])

        def remap(u):
            out = 0.0
            for p0, p1 in pieces:
                if u <= p1:
                    return out + max(0.0, u - p0)
                out += p1 - p0
            return out

        fade = int(0.012 * SR)
        seg[:fade] *= np.linspace(0, 1, fade)
        seg[-fade:] *= np.linspace(1, 0, fade)
        start = t
        track[int(start * SR): int(start * SR) + len(seg)] += seg
        sp_start, sp_end = start + remap(s), start + remap(e)
        rows.append(f"line\t{i}\t{sp_start:.3f}\t{sp_end:.3f}")

        # Caption breaks sit in the middle of the pause they belong to.
        texts = CHUNKS[i]
        mids = [start + remap((p0 + p1) / 2) for p0, p1 in pauses]
        breaks = BREAKS.get(i, [])
        assert len(breaks) == len(texts) - 1, f"line {i}: {len(texts)} captions need {len(texts) - 1} breaks"
        bounds = [sp_start] + [mids[k] for k in breaks] + [sp_end]
        for k, text in enumerate(texts):
            rows.append(f"chunk\t{i}\t{bounds[k]:.3f}\t{bounds[k + 1]:.3f}\t{text}")
        print(f"line {i:2d}: {sp_start:6.2f}-{sp_end:6.2f}  ({sp_end - sp_start:.2f}s, {len(pauses)} pauses)")
        t = start + len(seg) / SR + GAP_AFTER.get(i, 0)
    total = t - GAP_AFTER.get(10, 0) + TAIL
    return total, track[: int(total * SR)], rows


if __name__ == "__main__":
    sys.exit(main())
