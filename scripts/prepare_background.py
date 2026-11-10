"""One-time explicit model download. The application never runs this script."""
import hashlib
from pathlib import Path
import urllib.request

target = Path(__file__).resolve().parent.parent / "models" / "u2netp.onnx"
expected = "8e83ca70e441ab06c318d82300c84806"
if target.is_file() and hashlib.md5(target.read_bytes()).hexdigest() == expected:
    print("Modelo local ya preparado:", target)
else:
    url = "https://github.com/danielgatis/rembg/releases/download/v0.0.0/u2netp.onnx"
    with urllib.request.urlopen(url, timeout=120) as response:
        data = response.read(10 * 1024 * 1024)
    if hashlib.md5(data).hexdigest() != expected:
        raise RuntimeError("El modelo descargado no coincide con la suma publicada. No se guardó.")
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(data)
    print("Modelo descargado y verificado:", target)
