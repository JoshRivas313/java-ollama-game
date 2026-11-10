package com.localagent.application.dto;

/** Estilos de dibujo ofrecidos por la interfaz. */
public enum ImageStyle {
    ILLUSTRATION("Ilustración: una escena clara con un protagonista, fondo sencillo y proporciones coherentes."),
    ICON("Icono: un solo objeto centrado, silueta reconocible, sin texto, con amplio margen y sin detalles pequeños."),
    DIAGRAM("Diagrama: hasta cuatro bloques alineados, conectores claros y etiquetas breves; sin elementos superpuestos.");

    private final String instruction;
    ImageStyle(String instruction) { this.instruction = instruction; }
    public String instruction() { return instruction; }
}
