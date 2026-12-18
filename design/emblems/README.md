# Village emblems

These are flat, two-tone emblems for the eleven villages, drawn on a 100×100 grid.

- `make_emblems.py` generates the shapes and writes them to `emblems.json`.
- `sheet.html` and `sheet.png` show them as badges and as a background watermark.
- The app draws them from `ui/theme/EmblemArt.kt`, which is generated from `emblems.json`.

**How each badge is built:** a ring in the village's primary colour, a field in its secondary colour, and the emblem in the primary colour. Cut-in details use the field colour, and accents use the tertiary colour.

| Village | Emblem |
|---|---|
| Kendiparty | disc |
| Falessery | arrow |
| Kudehi | sparrow |
| Funhilol | elephant |
| Aloodi | dolphin |
| Sedivalu | pineapple |
| Rammedu | key |
| Boduathiri, New Boduathiri | horse head |
| Aoumagu | diamond |
| Bada | star |

## Update (1.9.2): traced from the community's symbol sheet

The emblems now come from the user's own symbol sheet (`trace/source.png`).

- `trace/trace.py` traces it with OpenCV into `trace/traced.json`, and `ui/theme/EmblemArt.kt` is generated from that file.
- Kendiparty uses a perfect circle rather than the trace.

**What moves:**
- **Sparrow:** the wing beats and the tail trims.
- **Elephant:** the legs stride, the trunk swings and the body bounces.
- **Aloodi:** the body rocks and the tail fin beats.
- **Horses:** the head nods in a gallop, the mane streams, the ears flick and speed lines dash past.
- **Arrow:** flies in, hits a target, quivers and fades.

Everything else is still. `trace/frames.png` shows sample motion frames.
