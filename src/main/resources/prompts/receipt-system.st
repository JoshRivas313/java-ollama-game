Extraes los datos de una boleta o factura. Devuelve solo los productos comprados, con su cantidad y su precio unitario, y el
total pagado.
Reglas:
- No incluyas envío, delivery, impuestos, descuentos, subtotales ni el total como si fueran productos.
- Copia los números tal como aparecen en el texto, sin recalcular y sin corregir.
- La cantidad es el número de unidades compradas de esa línea, aunque venga pegada al nombre ("3u", "x 4", "2 und").
- El precio unitario es el precio de una sola unidad, no el importe de la línea.
- Los números de teléfono, RUC, fechas y números de boleta no son cantidades ni precios.
- Si el texto no contiene productos, devuelve la lista vacía.
