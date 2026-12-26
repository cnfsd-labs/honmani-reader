#!/usr/bin/env python3
"""Makes Honmani's soft interface sounds (app/src/main/res/raw/ui_*.wav, desktop/src/main/resources/sounds).

Own work, no samples: everything is computed. Plucked strings after Karplus and Strong (1983), tuned
like a koto (the miyako-bushi scale on D), a small singing bowl from decaying sine partials, and a
wooden tap, all through the resonances of a wooden body and a small, warm room. 16-bit mono WAV. Usage: python3 -I scripts/sounds/make_sounds.py [output directory]
"""
import math
import random
import struct
import sys
import wave

RATE = 44100

# The koto's scale, in semitones from D: D, E flat, G, A, B flat.
SCALE = (0, 1, 5, 7, 8)
D4 = 293.66


def note(step, base=D4):
    """The [step]th string of the scale above [base]; negative steps go below."""
    octave, index = divmod(step, len(SCALE))
    return base * 2 ** (octave + SCALE[index] / 12)


def low(samples, cutoff):
    """What lies below [cutoff] hertz, gently."""
    a = 1 - math.exp(-2 * math.pi * cutoff / RATE)
    state = 0.0
    out = []
    for value in samples:
        state += a * (value - state)
        out.append(state)
    return out


def band(samples, freq, q):
    """A band-pass filter around [freq], full strength at its middle."""
    turn = 2 * math.pi * freq / RATE
    alpha = math.sin(turn) / (2 * q)
    b, a1, a2 = alpha / (1 + alpha), -2 * math.cos(turn) / (1 + alpha), (1 - alpha) / (1 + alpha)
    x1 = x2 = y1 = y2 = 0.0
    out = []
    for x in samples:
        y = b * (x - x2) - a1 * y1 - a2 * y2
        x2, x1, y2, y1 = x1, x, y1, y
        out.append(y)
    return out


def body(samples, amount=0.55):
    """The wooden body of the instrument: it answers most at a few pitches."""
    parts = [band(samples, freq, q) for freq, q in ((205, 1.6), (450, 1.8), (950, 2.0))]
    return [value + amount * sum(part[i] for part in parts) for i, value in enumerate(samples)]


def scatter(samples, size, gain):
    """An all-pass filter: the same tones, smeared over a few milliseconds."""
    line = [0.0] * size
    at = 0
    out = []
    for value in samples:
        echo = line[at]
        kept = value - gain * echo
        out.append(echo + gain * kept)
        line[at] = kept
        at = (at + 1) % size
    return out


def room(samples, wet=0.13, tail=0.26):
    """A small, warm room: four echoes going round, each time a little duller."""
    samples = samples + [0.0] * int(RATE * tail)
    # Spread out first, so that no single echo can be told.
    spread = samples
    for seconds in (0.0047, 0.0073):
        spread = scatter(spread, int(seconds * RATE), 0.6)
    out = [0.0] * len(samples)
    for seconds in (0.0231, 0.0297, 0.0371, 0.0433):
        size = int(seconds * RATE)
        line = [0.0] * size
        # Down to a thousandth over the tail.
        back = 10 ** (-3 * seconds / tail)
        dull = 0.0
        at = 0
        for i, value in enumerate(spread):
            echo = line[at]
            dull += 0.28 * (echo - dull)
            line[at] = value + back * dull
            at = (at + 1) % size
            out[i] += echo / 4
    count = len(samples)
    fade = RATE * 0.06
    return [(value + 4 * wet * out[i]) * min(1.0, (count - i) / fade) for i, value in enumerate(samples)]


def thump(cutoff, length, gain, seed=9):
    """The soft knock of a finger or a felt mallet: a moment of dull noise."""
    rng = random.Random(seed)
    noise = low(low([rng.uniform(-1, 1) for _ in range(int(RATE * length * 6))], cutoff), cutoff)
    peak = max(abs(v) for v in noise)
    return [gain / peak * value * min(1.0, i / (RATE * 0.001)) * math.exp(-i / (RATE * length)) for i, value in enumerate(noise)]


def pluck(freq, length, gain, brightness=0.35, ring=0.3, seed=1, place=0.18):
    """
    A plucked string: a burst of noise going round a delay line that dulls it a little each time.
    [ring]: seconds until it is down to a third; [brightness]: how hard the plectrum is; [place]: where it strikes, 0 to 0.5.
    """
    rng = random.Random(seed)
    # The average of neighbours delays by half a sample; the all-pass filter makes up the fraction, for the exact pitch.
    exact = RATE / freq - 0.5
    size = int(exact)
    fraction = exact - size
    allpass = (1 - fraction) / (1 + fraction)
    # A softer plectrum: noise without its highest part, going round without a seam.
    noise = [rng.uniform(-1, 1) for _ in range(size)]
    cutoff = 900 + 9000 * brightness ** 2
    line = low(low(noise * 3, cutoff), cutoff)[-size:]
    # Plucked near its end, not in the middle: that takes a few overtones away.
    near = int(size * place)
    line = [line[i] - 0.6 * line[i - near] for i in range(size)]
    mean = sum(line) / size
    peak = max(abs(v - mean) for v in line)
    line = [(v - mean) / peak for v in line]
    damping = math.exp(-1 / (freq * ring))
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
        attack = min(1.0, i / (RATE * 0.0007))
        release = min(1.0, (count - i) / (RATE * 0.08))
        out.append(gain * attack * release * value)
    return out


def scrape(gain, seed=5):
    """The plectrum leaving the string."""
    rng = random.Random(seed)
    return [gain * value for value in band([rng.uniform(-1, 1) * math.exp(-i / (RATE * 0.004)) for i in range(int(RATE * 0.025))], 3200, 1.2)]


def bowl(freq, length, gain):
    """A small singing bowl: a felt mallet, then a few partials, each a pair that beats at its own pace, the high ones gone first."""
    partials = ((1.0, 1.0, 1.0, 0.9), (2.71, 0.28, 1.9, 2.1), (5.15, 0.08, 3.4, 3.8), (8.2, 0.03, 6.0, 5.2), (11.8, 0.012, 9.5, 6.7))
    rng = random.Random(2)
    voices = [(freq * m, level, 3.2 * speed / length, beat, rng.uniform(0, 6.28), rng.uniform(0, 6.28), 0.004 if m > 1 else 0.022) for m, level, speed, beat in partials]
    out = []
    count = int(RATE * length)
    for i in range(count):
        t = i / RATE
        value = 0.0
        # The high partials speak at once, the low one a moment later.
        for f, level, fade, beat, a, b, attack in voices:
            value += level * min(1.0, t / attack) * math.exp(-fade * t) * (math.sin(2 * math.pi * f * t + a) + 0.5 * math.sin(2 * math.pi * (f + beat) * t + b)) / 1.5
        out.append(gain * min(1.0, (count - i) / (RATE * 0.25)) * value)
    rim = band([rng.uniform(-1, 1) * math.exp(-i / (RATE * 0.003)) for i in range(int(RATE * 0.03))], 3100, 1.0)
    return mix((0.0, thump(420, 0.006, gain * 0.5)), (0.0, [value * gain * 0.7 for value in rim]), (0.0, out))


def wood(freq, gain):
    """A tap on wood: the strike itself, then three short partials that are no chord."""
    out = []
    for i in range(int(RATE * 0.12)):
        t = i / RATE
        value = sum(level * math.sin(2 * math.pi * freq * m * t) * math.exp(-speed * t) for m, level, speed in ((1, 1, 190), (2.35, 0.32, 340), (3.9, 0.13, 520)))
        out.append(gain * min(1.0, t / 0.0008) * value)
    rng = random.Random(4)
    strike = band([rng.uniform(-1, 1) * math.exp(-i / (RATE * 0.0015)) for i in range(int(RATE * 0.02))], 2400, 0.45)
    return mix((0.0, out), (0.0, [value * gain * 1.6 for value in strike]))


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
    save(f"{out}/ui_got_it.wav", room(body(mix(
        (0.0, pluck(note(3), 0.26, 0.24, 0.28, 0.12)),
        (0.0, thump(1200, 0.002, 0.025)),
        (0.072, pluck(note(5), 0.42, 0.3, 0.31, 0.2, seed=2, place=0.21)),
        (0.072, scrape(0.03)),
    ), 0.45), 0.12, 0.2))
    # Forgot: one low, dull string under a soft finger; no reproach.
    save(f"{out}/ui_forgot.wav", room(body(mix((0.0, thump(550, 0.004, 0.06)), (0.0, pluck(note(-2), 0.4, 0.32, 0.22, 0.075))), 0.3), 0.12, 0.22))
    # Session finished: up the scale to the octave, slowing a little as a hand does, and let ring.
    climb = ((0.0, 0, 0.19, 0.30, 0.14), (0.076, 2, 0.2, 0.34, 0.17), (0.157, 3, 0.21, 0.37, 0.2), (0.265, 5, 0.22, 0.40, 0.16), (0.42, 7, 0.26, 0.34, 0.22))
    strings = [(start, mix((0.0, pluck(note(string), 1.1, gain, bright, 0.34 + 0.04 * i, seed=i + 1, place=place)), (0.0, scrape(0.02, seed=i)))) for i, (start, string, gain, bright, place) in enumerate(climb)]
    save(f"{out}/ui_session_done.wav", room(body(mix(*strings), 0.45), 0.09, 0.65))
    # Milestone, a finished book: the bowl.
    save(f"{out}/ui_milestone.wav", room(bowl(587.33, 2.4, 0.3), 0.1, 0.4))
    # Level up: a glissando over the strings (a koto's sararin), faster and stronger to the top, into the bowl.
    hand = random.Random(6)
    run = []
    start = 0.0
    for i in range(11):
        run.append((start + hand.uniform(0.0, 0.011), pluck(note(i), 1.0, 0.075 + 0.0019 * i * i, 0.26 + 0.014 * i, 0.42 - 0.015 * i, seed=i + 1, place=0.14 + 0.007 * i)))
        start += 0.078 - 0.0042 * i
    save(f"{out}/ui_level_up.wav", room(mix((0.0, body(mix(*run, (start + 0.02, pluck(note(10), 1.4, 0.18, 0.34, 0.5))), 0.45)), (start + 0.04, bowl(587.33, 2.4, 0.25))), 0.1, 0.5))
    # Mark (bookmark, highlight): a tap on wood.
    save(f"{out}/ui_mark.wav", room(mix((0.0, wood(680.0, 0.3)), (0.0, thump(360, 0.005, 0.05))), 0.05, 0.16))
    # Confirm (star, mark learned, add to Anki): one light string, not too high.
    save(f"{out}/ui_confirm.wav", room(body(mix((0.0, scrape(0.05)), (0.0, pluck(note(5), 0.5, 0.31, 0.28, 0.2, seed=3))), 0.4), 0.13, 0.34))


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "app/src/main/res/raw")
