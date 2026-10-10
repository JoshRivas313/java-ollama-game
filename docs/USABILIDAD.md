# Pruebas de usabilidad

Tres rondas con la página real y el modelo real: escritorio antes de las imágenes, escritorio después y teléfono. Lo que se puede
medir se midió con código dentro del navegador; lo demás se hizo como tarea (escribir una pregunta, leer una boleta, dibujar,
cancelar). Todo está en la columna "medido"; lo que no se pudo probar está al final.

## Cómo se midió

- **Contraste** (WCAG 1.4.3): texto frente al fondo efectivo de cada elemento visible, en tema oscuro y claro. Mínimo 4,5:1 (3:1 en
  texto grande).
- **Objetivos de pulsación** (WCAG 2.5.8): mínimo 24 px; 44 px recomendado en táctil. Se ignoran los controles de paneles cerrados.
- **Estructura**: un `h1`, referencias (`header`, `main`, `aside`), etiquetas en todos los campos, identificadores únicos, enlace
  para saltar al contenido, regiones `aria-live`, sin bloqueo de zoom.
- **Teclado**: orden de tabulación frente al orden visual, foco visible, Ctrl+Enter.
- **Diseño**: desbordes horizontales, letra menor de 12 px, campos con letra menor de 16 px (zoom automático de iOS), separación entre
  objetivos táctiles, tablas dentro de su caja.
- **Red**: ningún recurso externo (la página debe funcionar sin internet).
- **Tareas con el modelo**: tiempo hasta que la pantalla reacciona, hacia dónde va el foco, qué se anuncia, qué se ve sin desplazarse.

## Ronda 1 · escritorio, antes de las imágenes (1280×800)

| Medida | Resultado |
|---|---|
| Contraste | ningún par bajo el mínimo en oscuro ni en claro |
| Estructura | 1 `h1`, etiquetas completas, sin ids repetidos, enlace de salto, `lang="es"` |
| Orden de tabulación | lógico, sin saltos hacia arriba |
| Reacción al enviar | la espera aparece en **0 ms**, con el botón bloqueado y "Cancelar" |
| Pregunta de ejemplo de punta a punta | 8,9 s; el foco pasa al resultado |
| Leer una boleta de ejemplo | 12,3 s |
| Recursos externos | ninguno; carga de 46 ms |

**Defectos y arreglos**

- El resultado de la boleta quedaba **fuera de la pantalla** y sin foco → ahora se desplaza hasta él y lo enfoca.
- Con el panel de boletas abierto, la respuesta quedaba empujada hacia abajo → un solo panel abierto a la vez.
- El cuadro de pregunta anulaba el contorno de foco → ahora usa el mismo contorno que los demás controles.
- El anuncio para lectores de pantalla leía la respuesta completa → se recorta a 140 caracteres.
- Casilla "thinking mode" de 20 a 24 px.
- Desplegables de 32 a 44 px (cambio hecho por otra sesión que trabajaba a la vez).

## Ronda 2 · escritorio, con las imágenes (1280×800)

| Medida | Resultado |
|---|---|
| Contraste mínimo | **5,4:1** en oscuro y **6,2:1** en claro |
| Objetivos menores de 24 px | **ninguno** (en la ronda 1 había uno) |
| Desbordes | ninguno, con cualquiera de los tres paneles abiertos |
| Paneles abiertos a la vez | uno |

**Escenario crítico: cancelar un dibujo y preguntar.** El modelo sigue dibujando en el servidor, así que la pregunta recibe "el modelo
está ocupado". Antes decía "reintenta en unos segundos", que engaña (pueden ser dos minutos) → ahora dice "Cancelaste un dibujo
hace N s. El modelo termina de dibujarlo y puede tardar hasta 2 minutos".

## Ronda móvil (375×812 con táctil, 320×568 y 812×375 apaisado)

| Medida | Resultado |
|---|---|
| Desbordes horizontales | **ninguno** a 320, 375 ni apaisado, con ningún panel abierto |
| Letra menor de 12 px | ninguna |
| Tabla de datos | cabe en su caja (303 px en 303 px) |
| Objetivos pegados (< 8 px) | ninguno |
| Objetivos menores de 44 px | solo la casilla "thinking mode" (24 px) y el campo de modelo (33 px); sus etiquetas ya son de 44 px |
| Dibujo en el teléfono | 343×258 px dentro del ancho; botones de 44 px de alto |

**Defectos y arreglos**

- La respuesta quedaba **debajo de la pantalla** (en 1438 de 812), detrás de Decisión y Datos → en un teléfono va primero (a 172 px) y
  el registro técnico queda debajo.
- Los campos de texto de 14 px provocan zoom en iOS al enfocar → 16 px en pantallas estrechas.
- Encabezado de 144 px (cuatro filas) → 88 px, con el botón de tema junto a los indicadores.

## Lo que no se probó

- **Dispositivos reales.** Todo el teléfono es emulación en el navegador integrado: no hay táctil real, ni la barra de direcciones que
  cambia el alto, ni Safari de verdad (el zoom de iOS es una regla conocida, no algo que se haya observado).
- **Lectores de pantalla reales** (NVDA, VoiceOver). Se comprobaron etiquetas, regiones y anuncios, pero no cómo suenan.
- **Micrófono real**, ruido y acento: la voz solo se probó con voz sintética; el navegador integrado bloquea el micrófono.
- **Zoom al 200 %**, modo de alto contraste y navegadores distintos de Chromium.
- **Personas reales**: son mediciones y tareas hechas por quien programó la página, no una prueba con usuarios.
