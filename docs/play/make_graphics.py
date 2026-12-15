"""Draws the Google Play icon and feature graphic from the held-ring geometry.

Run from anywhere: python docs/play/make_graphics.py (needs Pillow).
"""
import math
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = str(Path(__file__).resolve().parents[2]).replace('\\', '/')
FONTS = ROOT + '/app/src/main/res/font/'
OUT = ROOT + '/docs/play/'
INK, PAPER, GREY = (0x11, 0x11, 0x11), (0xF2, 0xF2, 0xF2), (0xA8, 0xA8, 0xA8)
SS = 4  # supersampling

def held_ring(draw, cx, cy, unit, color):
    """Ring of stroke-centre radius 17 and stroke 6 (inner 14, outer 20), 288 degrees clockwise
    from 12 o'clock with straight (radial) ends, around a dot of radius 5. `unit` = px per dp."""
    start, sweep, steps = -90.0, 288.0, 720
    angles = [math.radians(start + sweep * i / steps) for i in range(steps + 1)]
    outer = [(cx + 20 * unit * math.cos(a), cy + 20 * unit * math.sin(a)) for a in angles]
    inner = [(cx + 14 * unit * math.cos(a), cy + 14 * unit * math.sin(a)) for a in reversed(angles)]
    draw.polygon(outer + inner, fill=color)
    r = 5 * unit
    draw.ellipse([cx - r, cy - r, cx + r, cy + r], fill=color)

# 512x512 icon: the launcher's visible 72dp square, full bleed (Play adds the rounding).
size = 512 * SS
img = Image.new('RGB', (size, size), INK)
held_ring(ImageDraw.Draw(img), size / 2, size / 2, size / 72, (255, 255, 255))  # as on the launcher
img.resize((512, 512), Image.LANCZOS).save(OUT + 'icon-512.png', optimize=True)

# 1024x500 feature graphic: ring, then the wordmark over one line of text.
W, H = 1024 * SS, 500 * SS
img = Image.new('RGB', (W, H), INK)
d = ImageDraw.Draw(img)
mark = ImageFont.truetype(FONTS + 'jetbrains_mono_bold.ttf', 80 * SS)
body = ImageFont.truetype(FONTS + 'inter_regular.otf', 30 * SS)
word, tracking = 'FUDOSHIN', 0.24 * 80 * SS
tagline = 'Block distracting apps and adult sites.'
word_w = sum(mark.getlength(c) for c in word) + tracking * (len(word) - 1)
tag_w = body.getlength(tagline)
ring_d, gap = 200 * SS, 72 * SS
text_w = max(word_w, tag_w)
left = (W - (ring_d + gap + text_w)) / 2
cy = H / 2
held_ring(d, left + ring_d / 2, cy, ring_d / 40, PAPER)
# Cap height of the wordmark and x-height-ish block of the tagline, centred together on the ring.
cap = mark.getbbox('H', anchor='ls')
cap_h = -cap[1]
line_gap = 30 * SS
tag_box = body.getbbox(tagline, anchor='ls')
tag_h = -tag_box[1]
block = cap_h + line_gap + tag_h
x = left + ring_d + gap
base1 = cy - block / 2 + cap_h
for c in word:
    d.text((x, base1), c, font=mark, fill=PAPER, anchor='ls')
    x += mark.getlength(c) + tracking
d.text((left + ring_d + gap, base1 + line_gap + tag_h), tagline, font=body, fill=GREY, anchor='ls')
img.resize((1024, 500), Image.LANCZOS).save(OUT + 'feature-graphic-1024x500.png', optimize=True)
print('done', round(left / SS), 'px side margin')
