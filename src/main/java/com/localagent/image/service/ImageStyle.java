package com.localagent.image.service;

/** Estilos de dibujo ofrecidos por la interfaz. */
public enum ImageStyle {
    ILLUSTRATION("Ilustración: una escena clara con un protagonista, fondo sencillo y proporciones coherentes."),
    CHARACTER("Personaje de videojuego: usa viewBox=\"0 0 300 300\" (cuadrado) en lugar del indicado antes; de frente, cuerpo entero y centrado, "
            + "una silueta grande y clara (cabeza, cuerpo, brazos y piernas), ojos visibles y un rasgo u objeto que lo distinga; sin suelo, cielo ni fondo; "
            + "como mucho 6 colores sólidos."),
    ICON("Icono: un solo objeto centrado, silueta reconocible, sin texto, con amplio margen y sin detalles pequeños."),
    DIAGRAM("Diagrama: hasta cuatro bloques alineados, conectores claros y etiquetas breves; sin elementos superpuestos.");

    private final String instruction;
    ImageStyle(String instruction) { this.instruction = instruction; }
    public String instruction() { return instruction; }
}
