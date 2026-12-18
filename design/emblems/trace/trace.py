# Traces the user's reference symbols (source.png) into SVG paths on a 100x100 grid.
import cv2, numpy as np, json, sys
im = cv2.imread('source.png', cv2.IMREAD_GRAYSCALE)
# Upscale 3x before thresholding so the traced outlines are smooth.
S = 3
big = cv2.resize(im, None, fx=S, fy=S, interpolation=cv2.INTER_CUBIC)
big = cv2.GaussianBlur(big, (5, 5), 0)
_, bw = cv2.threshold(big, 128, 255, cv2.THRESH_BINARY_INV)

# (name, x0, y0, x1, y1) in source pixels: symbol only, labels excluded.
boxes = [
    ("RedCircle", 100, 40, 320, 262), ("Arrow", 400, 40, 725, 262), ("Sparrow", 800, 40, 1115, 262),
    ("Elephant", 1185, 30, 1510, 262), ("Dolphin", 25, 340, 445, 590), ("Pineapple", 520, 340, 700, 595),
    ("Key", 850, 355, 1090, 590), ("Horse", 1200, 350, 1505, 595), ("HorseNew", 135, 670, 455, 918),
    ("Diamond", 640, 700, 890, 918), ("Star", 1095, 670, 1355, 918),
]
out = {}
for name, x0, y0, x1, y1 in boxes:
    crop = bw[y0*S:y1*S, x0*S:x1*S].copy()
    ys, xs = np.nonzero(crop)
    bx0, bx1, by0, by1 = xs.min(), xs.max(), ys.min(), ys.max()
    w, h = bx1 - bx0, by1 - by0
    k = 84.0 / max(w, h)                       # fit in 84 units, centred in 100
    ox = 50 - (bx0 + w / 2) * k; oy = 50 - (by0 + h / 2) * k
    cnts, hier = cv2.findContours(crop, cv2.RETR_CCOMP, cv2.CHAIN_APPROX_NONE)
    parts = []
    for c in cnts:
        if cv2.contourArea(c) < 30 * S * S: continue
        c = cv2.approxPolyDP(c, 1.2, True)[:, 0, :]
        pts = [(x * k + ox, y * k + oy) for x, y in c]
        parts.append("M" + " L".join(f"{x:.1f},{y:.1f}" for x, y in pts) + " Z")
    out[name] = " ".join(parts)
    print(name, len(parts), "contours,", sum(p.count("L") for p in parts), "points")
json.dump(out, open('traced.json', 'w'), indent=1)
