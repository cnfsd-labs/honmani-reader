#!/usr/bin/env python3
"""Makes Honmani's soft interface sounds (app/src/main/res/raw/ui_*.wav, desktop/src/main/resources/sounds).

Own work, no samples: everything is computed. Plucked strings after Karplus and Strong (1983), tuned
like a koto (the miyako-bushi scale on D), a small singing bowl from decaying sine partials, and a
wooden tap. 16-bit mono WAV. Usage: python3 -I scripts/sounds/make_sounds.py [output directory]
"""
import math
import random
import struct
import sys
import wave

RATE = 22050

# The koto's scale, in semitones from D: D, E flat, G, A, B flat.
SCALE = (0, 1, 5, 7, 8)
D4 = 293.66


def note(step, base=D4):
    """The [step]th string of the scale above [base]; negative steps go below."""
    octave, index = divmod(step, len(SCALE))
    return base * 2 ** (octave + SCALE[index] / 12)


def pluck(freq, length, gain, brightness=0.5, damping=0.996, seed=1):
    """A plucked string: a burst of noise going round a delay line that dulls it a little each time."""
    rng = random.Random(seed)
    # The two-point average delays by half a sample; the all-pass filter makes up the fraction, for the exact pitch.
    exact = RATE / freq - 0.5
    size = int(exact)
    fraction = exact - size
    allpass = (1 - fraction) / (1 + fraction)
    line = [rng.uniform(-1, 1) for _ in range(size)]
    # A softer plectrum: the noise is smoothed before it starts.
    for _ in range(int((1 - brightness) * 8)):
        line = [(line[i] + line[i - 1]) / 2 for i in range(size)]
    mean = sum(line) / size
    peak = max(abs(v - mean) for v in line)
    line = [(v - mean) / peak for v in line]
    count = int(RATE * length)
    out = []
    at = 0
    last_in = last_out = previous = 0.0
    for i in range(count):
        value = line[at]
        average = damping * (value + previous) / 2
        previous = value
        tuned = allpass * average + last_in - allpass * last_out
        last_in, last_out = average, tuned
        line[at] = tuned
        at = (at + 1) % size
        attack = min(1.0, i / (RATE * 0.002))
        release = min(1.0, (count - i) / (RATE * 0.06))
        out.append(gain * attack * release * value)
    return out


def bowl(freq, length, gain):
    """A small singing bowl: a few partials, each a slightly detuned pair that beats, the high ones gone first."""
    partials = ((1.0, 1.0, 1.0), (2.71, 0.42, 1.9), (5.15, 0.16, 3.4), (8.2, 0.05, 6.0))
    out = []
    count = int(RATE * length)
    for i in range(count):
        t = i / RATE
        value = 0.0
        for multiple, level, speed in partials:
            f = freq * multiple
            value += level * math.exp(-3.2 * speed * t / length) * (math.sin(2 * math.pi * f * t) + 0.5 * math.sin(2 * math.pi * (f + 1.7) * t)) / 1.5
        out.append(gain * min(1.0, t / 0.004) * min(1.0, (count - i) / (RATE * 0.1)) * value)
    return out


def wood(freq, gain):
    """A tap on wood: two short, quickly dying partials."""
    out = []
    for i in range(int(RATE * 0.09)):
        t = i / RATE
        out.append(gain * min(1.0, t / 0.0015) * (math.sin(2 * math.pi * freq * t) * math.exp(-55 * t) + 0.4 * math.sin(2 * math.pi * freq * 2.6 * t) * math.exp(-110 * t)))
    return out


def mix(*notes):
    """Notes as (start seconds, samples), added into one clip."""
    end = max(int(start * RATE) + len(samples) for start, samples in notes)
    out = [0.0] * end
    for start, samples in notes:
        offset = int(start * RATE)
        for i, value in enumerate(samples):
            out[offset + i] += value
    return out


def save(path, samples):
    peak = max(1.0, max(abs(v) for v in samples))
    with wave.open(path, "wb") as f:
        f.setnchannels(1)
        f.setsampwidth(2)
        f.setframerate(RATE)
        f.writeframes(b"".join(struct.pack("<h", int(v / peak * 32000)) for v in samples))


def main(out):
    # Got it: two rising strings, short: it sounds dozens of times in a session.
    save(f"{out}/ui_got_it.wav", mix((0.0, pluck(note(3), 0.22, 0.28, 0.4, 0.994)), (0.08, pluck(note(5), 0.4, 0.34, 0.45, 0.996))))
    # Forgot: one low, dull string; no reproach.
    save(f"{out}/ui_forgot.wav", pluck(note(-2), 0.4, 0.3, 0.1, 0.982))
    # Session finished: up the scale to the octave and let ring.
    climb = [(i * 0.085, pluck(note(s), 0.9, 0.24 + 0.02 * i, 0.5, 0.996, seed=i + 1)) for i, s in enumerate((0, 2, 3, 5, 7))]
    save(f"{out}/ui_session_done.wav", mix(*climb))
    # Milestone, a finished book: the bowl.
    save(f"{out}/ui_milestone.wav", bowl(587.33, 2.2, 0.32))
    # Level up: a glissando over the strings (a koto's sararin) into the bowl.
    run = [(i * 0.055 + 0.0012 * i * i, pluck(note(i), 1.0, 0.15 + 0.012 * i, 0.55, 0.996, seed=i + 1)) for i in range(11)]
    save(f"{out}/ui_level_up.wav", mix(*run, (0.72, bowl(587.33, 2.2, 0.26)), (0.74, pluck(note(10), 1.4, 0.2, 0.5, 0.997))))
    # Mark (bookmark, highlight): a tap on wood.
    save(f"{out}/ui_mark.wav", wood(740.0, 0.3))
    # Confirm (star, mark learned, add to Anki): one light, high string.
    save(f"{out}/ui_confirm.wav", pluck(note(8), 0.45, 0.34, 0.5, 0.998))


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "app/src/main/res/raw")
