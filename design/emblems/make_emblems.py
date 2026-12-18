# Minicoy village emblems: flat two-tone silhouettes on a 100x100 grid.
# Each emblem = list of (role, path) where role is "main" (village primary on the badge),
# "detail" (badge field colour, cut-in details) or "accent" (tertiary).
import math, json, sys

def poly(pts, close=True):
    d = "M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in pts)
    return d + (" Z" if close else "")

def circle(cx, cy, r):
    return (f"M{cx-r:.2f},{cy:.2f} A{r:.2f},{r:.2f} 0 1,0 {cx+r:.2f},{cy:.2f} "
            f"A{r:.2f},{r:.2f} 0 1,0 {cx-r:.2f},{cy:.2f} Z")

def rot(pts, ang, cx=50, cy=50):
    a = math.radians(ang); c, s = math.cos(a), math.sin(a)
    return [(cx + (x-cx)*c - (y-cy)*s, cy + (x-cx)*s + (y-cy)*c) for x, y in pts]

def star(cx, cy, ro, ri, n=5, start=-90):
    pts = []
    for i in range(n*2):
        r = ro if i % 2 == 0 else ri
        a = math.radians(start + i*180/n)
        pts.append((cx + r*math.cos(a), cy + r*math.sin(a)))
    return poly(pts)

E = {}

# Kendiparty: a solid disc with a fine inner ring.
E["RedCircle"] = [("main", circle(50, 50, 25)), ("detail", circle(50, 50, 17) + " " + circle(50, 50, 15.2).replace("A15.20,15.20 0 1,0", "A15.20,15.20 0 1,1"))]

# Falessery: arrow flying up-right, built straight then turned 45 degrees.
shaft = rot([(22, 48), (66, 48), (66, 52), (22, 52)], -45)
head = rot([(82, 50), (62, 40), (66, 50), (62, 60)], -45)
vane1 = rot([(20, 48), (31, 48), (25, 38), (14, 38)], -45)
vane2 = rot([(20, 52), (31, 52), (25, 62), (14, 62)], -45)
E["Arrow"] = [("main", poly(shaft)), ("main", poly(head)), ("main", poly(vane1)), ("main", poly(vane2))]

# Kudehi: a perched sparrow facing right.
E["Sparrow"] = [
    ("main", "M28,58 C29,47 38,41 48,42 C51,34 57,29 65,30 C72,31 76,36 77,41 L86,44 L77,47 C76,55 71,61 63,65 "
             "C57,68 50,69 43,68 L28,74 L13,73 L27,66 C27,63 27,61 28,58 Z"),
    ("detail", "M38,51 C47,48 58,51 64,58 C55,61 45,61 36,57 C36,55 37,53 38,51 Z"),
    ("detail", circle(68, 38, 2.4)),
    ("main", poly([(48.5, 67), (51.5, 67), (49.5, 79), (46.5, 79)])),
    ("main", poly([(55, 66), (58, 66), (57.5, 79), (54.5, 79)])),
]

# Funhilol: an elephant facing left, trunk curled.
E["Elephant"] = [
    ("main", "M34,42 C39,33 52,29 64,31 C77,33 85,41 85,53 L85,73 L76,73 L75,63 C70,65 62,65 58,63 L57,73 L48,73 "
             "L47,61 C45,61 43,60 41,58 C39,63 36,67 32,69 C27,72 21,71 19,66 L22.5,64 C26,66.5 29.5,64.5 31,60 "
             "C32.5,55 32.8,48 34,42 Z"),
    ("detail", "M42,40 C47,35 56,37 57.5,45 C58.5,53 51.5,58 45.5,55.5 C42,52 40.5,46 42,40 Z"),
    ("detail", circle(37.5, 45, 1.8)),
    ("detail", "M37,56 C35,60 32,62 28,61.5 L28.6,60 C31.5,60 33.5,58.5 35,55.5 Z"),
    ("main", poly([(84, 47), (86.2, 46.4), (90, 58), (87.8, 58.6)])),
]

# Aloodi: a dolphin leaping.
E["Dolphin"] = [
    ("main", "M16,64 C24,45 43,32 63,32 C70,32 76,33 80,36 L89,35 L82.5,40.5 C84,44.5 81.5,48.5 77,48.5 "
             "C69,48.5 61,46.5 53,48.5 C45.5,50.5 40,56 36.5,62 L41,72.5 L30.5,68 L21.5,74.5 L23.5,64 Z"),
    ("main", "M45,37 C49.5,30 54,25 59,22 C58,27.5 58,31.5 60.5,34 Z"),
    ("main", "M57,47.5 L55,57.5 L63.5,49 Z"),
    ("detail", circle(74, 38.5, 1.9)),
    ("detail", "M40,57 C47,50 57,46.5 70,46.8 C61,48.6 51,51 43,57.5 Z"),
]

# Sedivalu: a pineapple, lattice cut into the fruit, crown of leaves.
lat = []
cx, cy, rx, ry = 50, 62, 17.5, 21
def clip_line(x0, y0, dx, dy):
    # Intersect the line (x0,y0)+t(dx,dy) with the ellipse, shrunk a little.
    a = (dx/rx)**2 + (dy/ry)**2; b = 2*((x0-cx)*dx/rx**2 + (y0-cy)*dy/ry**2)
    c = ((x0-cx)/rx)**2 + ((y0-cy)/ry)**2 - 0.78
    disc = b*b - 4*a*c
    if disc <= 0: return None
    t1 = (-b - math.sqrt(disc))/(2*a); t2 = (-b + math.sqrt(disc))/(2*a)
    return (x0+t1*dx, y0+t1*dy), (x0+t2*dx, y0+t2*dy)
for k in range(-4, 5):
    for sgn in (1, -1):
        seg = clip_line(cx + k*8.2, cy, 0.62*sgn, 1)
        if seg:
            (ax, ay), (bx, by) = seg
            nx, ny = 1.1, -0.68*sgn  # half-width offset roughly perpendicular
            l = math.hypot(nx, ny); nx, ny = nx/l*0.9, ny/l*0.9
            lat.append(poly([(ax-nx, ay-ny), (bx-nx, by-ny), (bx+nx, by+ny), (ax+nx, ay+ny)]))
E["Pineapple"] = [
    ("main", f"M{cx-rx},{cy} A{rx},{ry} 0 1,0 {cx+rx},{cy} A{rx},{ry} 0 1,0 {cx-rx},{cy} Z"),
    ("detail", " ".join(lat)),
    ("accent", "M41,43 C39,34 36,29 31,25 C39,27.5 44,31.5 46.5,37.5 C45,29 46.5,22 50,14 C53.5,22 55,29 53.5,37.5 "
               "C56,31.5 61,27.5 69,25 C64,29 61,34 59,43 C56,41.5 53,41 50,41 C47,41 44,41.5 41,43 Z"),
]

# Rammedu: an old key, bow at top-left, bit at bottom-right.
key_shaft = rot([(38, 47), (82, 47), (82, 53), (38, 53)], 45)
tooth1 = rot([(70, 53), (75, 53), (75, 61), (70, 61)], 45)
tooth2 = rot([(78, 53), (82, 53), (82, 64), (78, 64)], 45)
bow_c = rot([(30, 50)], 45)[0]
E["Key"] = [
    ("main", circle(bow_c[0], bow_c[1], 14)),
    ("detail", circle(bow_c[0], bow_c[1], 6.5)),
    ("main", poly(key_shaft)), ("main", poly(tooth1)), ("main", poly(tooth2)),
    ("detail", circle(*rot([(39.5, 50)], 45)[0], 1.6)),
]

# Boduathiri / New Boduathiri: a horse's head, chess-knight profile, with mane.
E["Horse"] = [
    ("main", "M61,19 C55,21 49.5,25.5 46,31.5 C39.5,33.5 31.5,39.5 25.5,47.5 C23.5,51.5 25.5,56 30,56 "
             "C34.5,56 38.5,54 42.5,54 C44.5,60.5 40.5,68.5 35.5,76 L74.5,76 C74.5,64 72.5,52 72.5,42 "
             "C72.5,31.5 70,23 61,19 Z"),
    ("main", "M59.5,21.5 L63.5,10.5 L68,23 Z"),
    ("accent", "M65.5,23 C74.5,29 77,39.5 77,51.5 C77,62 76.8,70 79,76 L73,76 C73,64 72.6,52 72.6,42 C72.6,33.5 70.5,27.5 65.5,23 Z"),
    ("detail", circle(52, 36, 2.1)),
    ("detail", circle(30.5, 50.5, 1.5)),
    ("main", poly([(31, 77.5), (80, 77.5), (80, 83), (31, 83)])),
]

# Aoumagu: a cut gem with facets.
E["Diamond"] = [
    ("main", poly([(26, 40), (37, 25), (63, 25), (74, 40), (50, 78)])),
    ("detail", poly([(26, 40), (74, 40), (74, 41.6), (26, 41.6)])),
    ("detail", poly([(37, 25), (45, 40), (43.3, 40.8), (35.6, 26)])),
    ("detail", poly([(63, 25), (55, 40), (56.7, 40.8), (64.4, 26)])),
    ("detail", poly([(49.2, 25), (50.8, 25), (55.8, 40), (54.2, 40)])),
    ("detail", poly([(49.2, 25), (50.8, 25), (45.8, 40), (44.2, 40)])),
    ("detail", poly([(44, 41), (45.6, 41), (50.8, 74), (49.2, 74)])),
    ("detail", poly([(56, 41), (54.4, 41), (49.2, 74), (50.8, 74)])),
]

# Bada: a five-point star with a bevel.
E["Star"] = [("main", star(50, 52, 29, 12.5)), ("detail", star(50, 52, 10.5, 4.5))]

json.dump(E, open(sys.argv[1], "w"), indent=1)
print("emblems:", len(E))
