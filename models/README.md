# Modelo de recorte local

Ejecuta `python scripts/prepare_background.py` desde la raíz del repositorio para descargar `u2netp.onnx` y verificar su suma. No se incluye en Git. La aplicación nunca lo descarga al recibir una foto.

Fuente del modelo: [U²-Net](https://github.com/xuebinqin/U-2-Net) (Apache-2.0). Distribución ONNX: [rembg](https://github.com/danielgatis/rembg/releases/tag/v0.0.0). El archivo esperado tiene la suma MD5 `8e83ca70e441ab06c318d82300c84806`, publicada por el distribuidor. Esta comprobación verifica coincidencia con ese archivo, no la autenticidad criptográfica del distribuidor.
