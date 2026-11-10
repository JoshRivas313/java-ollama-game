"""Offline U2NETP inference. No downloader, web API, or GPU provider is used here."""
import argparse
import sys
from pathlib import Path


def remove(model, source, destination):
    import numpy as np
    import onnxruntime as ort
    from PIL import Image, ImageChops, ImageOps

    Image.MAX_IMAGE_PIXELS = 12_000_000
    with Image.open(source) as opened:
        if opened.width * opened.height > 12_000_000:
            raise ValueError("Image exceeds pixel limit")
        image = ImageOps.exif_transpose(opened).convert("RGBA")
    rgb = image.convert("RGB").resize((320, 320), Image.Resampling.LANCZOS)
    values = np.asarray(rgb, dtype=np.float32)
    values /= max(float(values.max()), 1.0)
    values = (values - np.array([.485, .456, .406], dtype=np.float32)) / np.array([.229, .224, .225], dtype=np.float32)
    tensor = values.transpose(2, 0, 1)[None].astype(np.float32)
    options = ort.SessionOptions()
    options.intra_op_num_threads = 4
    session = ort.InferenceSession(str(model), sess_options=options, providers=["CPUExecutionProvider"])
    prediction = session.run(None, {session.get_inputs()[0].name: tensor})[0][0, 0]
    span = float(prediction.max() - prediction.min())
    if not np.isfinite(prediction).all() or span < 1e-6:
        raise ValueError("Model did not identify a foreground")
    alpha = np.clip((prediction - prediction.min()) / span * 255, 0, 255).astype(np.uint8)
    mask = Image.fromarray(alpha).resize(image.size, Image.Resampling.LANCZOS)
    image.putalpha(ImageChops.multiply(image.getchannel("A"), mask))
    image.info.clear()
    image.save(destination, format="PNG")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    for name in ("model", "input", "output"):
        parser.add_argument("--" + name, required=True, type=Path)
    args = parser.parse_args()
    try:
        if not args.model.is_file():
            sys.exit(3)
        remove(args.model, args.input, args.output)
    except ImportError:
        sys.exit(3)
    except Exception:
        sys.exit(2)
