"""Bounded, edge-preserving paper finish for existing native model atlases.

Keeps authored ink, emissive pixels, UV borders, alpha and animation/geometry
records intact. A texture-hash manifest makes repeated runs idempotent without
adding nonstandard metadata to the Blockbench documents. Requires Pillow.
"""
import argparse
import base64
import hashlib
import io
import json
import math
from pathlib import Path
import re

# Keep manifest and pose checks usable with the standard library alone.
ROOT = Path(__file__).resolve().parents[2]
MODELS = ROOT / "src/main/resources/assets/fpe/bbmodels"
MANIFEST = Path(__file__).with_name("surface_finish_manifest.json")
VERSION = 1
PROTECTED = re.compile(
    r"eye|iris|pupil|mouth|teeth|tooth|face|head|skull|jaw|snout|cheek|brow|lip|nose|"
    r"badge|text|label|goggle|glass|pend|buckle|gem|panel|button|symbol|"
    r"spark|muzzle|blade|edge|claw|finger|digit|nail|compass|ruler|stitch|bandage",
    re.IGNORECASE,
)


def digest(source):
    return hashlib.sha256(source.encode("utf-8")).hexdigest()


def layout_digest(model):
    # A new face/UV may turn a previously plain surface into an authored detail.
    layout = [(e.get("name"), e.get("faces")) for e in model["elements"]]
    glow = [t.get("source") for t in model["textures"] if t.get("name") == "glow"]
    return digest(json.dumps([layout, glow], sort_keys=True))


def decode(source):
    from PIL import Image

    return Image.open(io.BytesIO(base64.b64decode(source.split(",", 1)[1]))).convert("RGBA")


def masks(model, size, texture_index):
    from PIL import Image, ImageChops, ImageDraw

    surface = Image.new("L", size)
    protected = Image.new("L", size)
    sd, pd = ImageDraw.Draw(surface), ImageDraw.Draw(protected)
    for element in model["elements"]:
        locked = bool(PROTECTED.search(element.get("name", "")))
        for face in element.get("faces", {}).values():
            if str(face.get("texture")) not in (str(texture_index), "#" + str(texture_index)):
                continue
            uv = face.get("uv")
            if not uv or len(uv) != 4:
                continue
            x0, x1 = sorted((uv[0], uv[2]))
            y0, y1 = sorted((uv[1], uv[3]))
            box = (math.floor(x0), math.floor(y0), math.ceil(x1) - 1, math.ceil(y1) - 1)
            if locked:
                pd.rectangle(box, fill=255)
            elif box[2] - box[0] >= 3 and box[3] - box[1] >= 3:
                # Leave the full one-texel border untouched; never bleed across UV islands.
                sd.rectangle((box[0] + 1, box[1] + 1, box[2] - 1, box[3] - 1), fill=255)
    return ImageChops.subtract(surface, protected), protected


def finish(model):
    from PIL import Image, ImageChops, ImageFilter

    texture_index = next(i for i, t in enumerate(model["textures"]) if t.get("name") != "glow")
    texture = model["textures"][texture_index]
    original = decode(texture["source"])
    eligible, protected = masks(model, original.size, texture_index)
    for layer in model["textures"]:
        if layer.get("name") == "glow":
            glow = decode(layer["source"])
            if glow.size != original.size:
                raise ValueError("Emissive and color atlas sizes differ")
            rgb = glow.split()[:3]
            emissive = ImageChops.lighter(ImageChops.lighter(rgb[0], rgb[1]), rgb[2]).point(lambda x: 255 if x else 0)
            eligible = ImageChops.subtract(eligible, emissive)
    rgb = original.convert("RGB")
    median = rgb.filter(ImageFilter.MedianFilter(3))
    difference = ImageChops.difference(rgb, median).split()
    maximum = ImageChops.lighter(ImageChops.lighter(difference[0], difference[1]), difference[2])
    # Only low-contrast grain is changed. Ink edges and deliberate high-contrast marks stay sharp.
    low_contrast = maximum.point(lambda x: 255 if x <= 12 else 0)
    eligible = ImageChops.multiply(eligible, low_contrast)
    smoothed = Image.blend(rgb, median, .65)
    result = Image.composite(smoothed, rgb, eligible).convert("RGBA")
    result.putalpha(original.getchannel("A"))
    delta = ImageChops.difference(result.convert("RGB"), rgb)
    bands = delta.split()
    changed = ImageChops.lighter(ImageChops.lighter(bands[0], bands[1]), bands[2]).point(lambda x: 255 if x else 0)
    count = changed.histogram()[255]
    assert ImageChops.multiply(changed, protected).getbbox() is None, "An authored facial/detail UV was modified"
    assert result.getchannel("A").tobytes() == original.getchannel("A").tobytes()
    max_delta = max(max(i for i, n in enumerate(b.histogram()) if n) for b in delta.split())
    # .65 of a <=12 delta, rounded to a byte, is bounded by eight channel values.
    assert all(not any(b.histogram()[9:]) for b in delta.split()), "Surface correction exceeded its color bound"
    if count:
        output = io.BytesIO()
        result.save(output, format="PNG", optimize=True)
        texture["source"] = "data:image/png;base64," + base64.b64encode(output.getvalue()).decode("ascii")
    return {"changed_pixels": count, "max_channel_delta": max_delta, "protected_detail_pixels": protected.histogram()[255]}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("names", nargs="*", help="Default: every native character model")
    args = parser.parse_args()
    manifest = json.loads(MANIFEST.read_text()) if MANIFEST.exists() else {"version": VERSION, "models": {}}
    if manifest["version"] != VERSION:
        raise ValueError("Unknown surface finish manifest version")
    paths = [MODELS / (name + ".bbmodel") for name in args.names] if args.names else sorted(MODELS.glob("*.bbmodel"))
    for path in paths:
        model = json.loads(path.read_text(encoding="utf-8"))
        texture = next(t for t in model["textures"] if t.get("name") != "glow")
        source_hash = digest(texture["source"])
        layout_hash = layout_digest(model)
        previous = manifest["models"].get(path.stem, {})
        if previous.get("finished_texture_sha256") == source_hash:
            if previous.get("layout_sha256", layout_hash) != layout_hash:
                raise ValueError(path.stem + ": UV/detail layout changed; regenerate the original atlas before finishing again")
            previous["layout_sha256"] = layout_hash
            MANIFEST.write_text(json.dumps(manifest, indent=2) + "\n")
            print(path.stem, "already finished", flush=True)
            continue
        stats = finish(model)
        texture = next(t for t in model["textures"] if t.get("name") != "glow")
        manifest["models"][path.stem] = {"original_texture_sha256": source_hash, "finished_texture_sha256": digest(texture["source"]), "layout_sha256": layout_hash, **stats}
        if stats["changed_pixels"]:
            path.write_text(json.dumps(model, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
        MANIFEST.write_text(json.dumps(manifest, indent=2) + "\n")
        print(path.stem, stats, flush=True)


if __name__ == "__main__":
    main()
