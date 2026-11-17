package com.localagent.image.service;

import com.localagent.image.model.InvalidImageException;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Convierte lo que escribió el modelo en un SVG SEGURO. Un SVG puede llevar scripts, manejadores de eventos, hojas de estilo y
 * referencias a recursos externos; lo que genera un modelo no es de fiar (puede copiar texto malicioso de la petición o
 * equivocarse), así que no se "limpia": se RECONSTRUYE solo con elementos y atributos de una lista blanca, y todo lo demás se
 * descarta. El resultado se muestra siempre dentro de una etiqueta img, donde el navegador además no ejecuta scripts: son dos
 * barreras independientes.
 *
 * <p>Es código determinista, sin el modelo ni frameworks, y se prueba con ejemplos hostiles.
 */
public final class SvgSanitizer {

    /** Tamaño máximo del SVG resultante: un dibujo sencillo ocupa 1-3 KB. */
    static final int MAX_CHARS = 40_000;
    static final int MAX_ELEMENTS = 400;
    static final int MAX_DEPTH = 12;
    private static final int MAX_TEXT = 120;

    private static final Set<String> ELEMENTS = Set.of("svg", "g", "defs", "rect", "circle", "ellipse", "line", "polyline",
            "polygon", "path", "text", "tspan", "title", "desc", "linearGradient", "radialGradient", "stop");

    private static final Set<String> ATTRIBUTES = Set.of("x", "y", "width", "height", "cx", "cy", "r", "rx", "ry", "x1", "y1",
            "x2", "y2", "points", "d", "fill", "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin", "stroke-dasharray",
            "opacity", "fill-opacity", "stroke-opacity", "transform", "font-size", "font-family", "font-weight", "text-anchor",
            "dominant-baseline", "viewBox", "preserveAspectRatio", "id", "offset", "stop-color", "stop-opacity", "gradientUnits",
            "fx", "fy", "dx", "dy");

    /**
     * Propiedades de presentación que un modelo suele escribir dentro de style="..." (sobre todo stop-color en los degradados).
     * Se aceptan como ATRIBUTOS de la lista blanca: el style entero nunca se copia.
     */
    private static final Set<String> STYLE_PROPS = Set.of("fill", "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin",
            "stroke-dasharray", "opacity", "fill-opacity", "stroke-opacity", "font-size", "font-family", "font-weight",
            "text-anchor", "stop-color", "stop-opacity");

    /** Un valor de atributo solo puede usar caracteres de un dibujo: nada de comillas dobles, ángulos, barras, dos puntos ni punto y coma. */
    private static final Pattern PLAIN_VALUE = Pattern.compile("^[\\p{L}\\p{N} .,#%()\\-+_']*$");
    private static final Pattern LOCAL_URL = Pattern.compile("^url\\(#[A-Za-z0-9_-]{1,40}\\)$");
    private static final Pattern SVG_BLOCK = Pattern.compile("<svg\\b.*?</svg\\s*>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private SvgSanitizer() {
    }

    /**
     * @param svg     el dibujo seguro
     * @param removed cuántos elementos o atributos se descartaron por no estar permitidos
     * @param shapes  cuántas formas dibuja (rect, circle, ellipse, line, polyline, polygon, path, text)
     */
    public record Result(String svg, int removed, int shapes) {
    }

    /** @throws InvalidImageException si el texto no contiene un SVG utilizable */
    public static Result sanitize(String modelText) {
        String raw = extractSvg(modelText);
        Document doc = parse(raw);
        Element root = doc.getDocumentElement();
        if (!"svg".equals(root.getLocalName() != null ? root.getLocalName() : root.getNodeName())) {
            throw new InvalidImageException("El modelo no devolvió un dibujo SVG.");
        }
        Builder b = new Builder();
        b.element(root, 0, true);
        if (b.elements == 0 || b.drawn == 0) {
            throw new InvalidImageException("El modelo devolvió un dibujo vacío. Prueba con una descripción más concreta.");
        }
        String out = b.out.toString();
        if (out.length() > MAX_CHARS) {
            throw new InvalidImageException("El dibujo es demasiado complejo. Prueba con una descripción más simple.");
        }
        return new Result(out, b.removed, b.drawn);
    }

    private static String extractSvg(String text) {
        if (text == null || text.isBlank()) {
            throw new InvalidImageException("El modelo no devolvió nada.");
        }
        Matcher m = SVG_BLOCK.matcher(text);
        if (!m.find()) {
            throw new InvalidImageException("El modelo no devolvió un dibujo SVG. Prueba con otra descripción.");
        }
        return m.group();
    }

    /** XML sin DOCTYPE ni entidades externas: cierra XXE y los ataques de expansión de entidades. */
    private static Document parse(String xml) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            f.setNamespaceAware(true);
            DocumentBuilder builder = f.newDocumentBuilder();
            builder.setErrorHandler(null);
            return builder.parse(new InputSource(new StringReader(xml)));
        } catch (Exception e) {
            throw new InvalidImageException("El dibujo del modelo no es un SVG válido. Prueba con otra descripción.");
        }
    }

    private static final class Builder {
        final StringBuilder out = new StringBuilder();
        int elements;
        int drawn;
        int removed;
        /** Dentro de defs hay piezas que se definen pero no se dibujan (degradados, formas para reutilizar): no cuentan como dibujadas. */
        int inDefs;

        /** Pasa a atributos las declaraciones de presentación seguras de un style; lo demás se descarta y se cuenta. */
        void styleToAttributes(String style, java.util.Map<String, String> kept) {
            for (String declaration : style.split(";")) {
                if (declaration.isBlank()) {
                    continue;
                }
                int colon = declaration.indexOf(':');
                String prop = colon < 0 ? "" : declaration.substring(0, colon).strip().toLowerCase(Locale.ROOT);
                String value = colon < 0 ? "" : declaration.substring(colon + 1).strip();
                if (STYLE_PROPS.contains(prop) && safeValue(value)) {
                    kept.put(prop, value);   // el style pesa más que el atributo
                } else {
                    removed++;
                }
            }
        }

        void element(Element e, int depth, boolean root) {
            String name = e.getLocalName() != null ? e.getLocalName() : e.getNodeName();
            if (!ELEMENTS.contains(name) || depth > MAX_DEPTH || ++elements > MAX_ELEMENTS) {
                removed++;   // se descarta con todo lo que contiene
                return;
            }
            boolean isDefs = name.equals("defs");
            if (isDefs) {
                inDefs++;
            }
            if (inDefs == 0 && Set.of("rect", "circle", "ellipse", "line", "polyline", "polygon", "path", "text").contains(name)) {
                drawn++;
            }
            out.append('<').append(name);
            if (root) {
                out.append(" xmlns=\"http://www.w3.org/2000/svg\"");
            }
            // Los atributos se juntan primero (el style, que en CSS pesa más que el atributo, los puede sobrescribir) y se
            // escriben al final: así nunca sale un atributo repetido.
            java.util.Map<String, String> kept = new java.util.TreeMap<>();
            NamedNodeMap attrs = e.getAttributes();
            List<String> names = new ArrayList<>();
            for (int i = 0; i < attrs.getLength(); i++) {
                names.add(((Attr) attrs.item(i)).getName());
            }
            for (String attrName : names) {
                String value = e.getAttribute(attrName);
                if (attrName.equals("style")) {
                    styleToAttributes(value, kept);
                    continue;
                }
                if (root && (attrName.equals("width") || attrName.equals("height") || attrName.startsWith("xmlns"))) {
                    continue;   // el tamaño lo decide quien lo muestra; el espacio de nombres se pone fijo
                }
                if (!ATTRIBUTES.contains(attrName) || !safeValue(value)) {
                    removed++;
                    continue;
                }
                kept.putIfAbsent(attrName, value);
            }
            if (root) {
                kept.putIfAbsent("viewBox", "0 0 400 300");
            }
            kept.forEach((k, v) -> out.append(' ').append(k).append("=\"").append(escape(v)).append('"'));
            out.append('>');
            for (Node child = e.getFirstChild(); child != null; child = child.getNextSibling()) {
                if (child.getNodeType() == Node.ELEMENT_NODE) {
                    element((Element) child, depth + 1, false);
                } else if (child.getNodeType() == Node.TEXT_NODE && Set.of("text", "tspan", "title", "desc").contains(name)) {
                    String t = child.getNodeValue().replaceAll("[\\p{Cntrl}&&[^\\n]]", "").strip();
                    if (!t.isEmpty()) {
                        out.append(escape(t.length() > MAX_TEXT ? t.substring(0, MAX_TEXT) : t));
                    }
                }
            }
            out.append("</").append(name).append('>');
            if (isDefs) {
                inDefs--;
            }
        }
    }

    /**
     * Un valor es seguro si solo usa caracteres de dibujo y no puede cargar nada: se aceptan referencias url(#id) a un
     * degradado del mismo dibujo, y se rechaza cualquier otra url(), esquemas como javascript: o data:, y expresiones.
     */
    static boolean safeValue(String value) {
        if (value == null || value.length() > 1000) {
            return false;
        }
        String v = value.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        if (v.contains("javascript:") || v.contains("data:") || v.contains("vbscript:") || v.contains("expression(") || v.contains("//")) {
            return false;
        }
        if (v.contains("url(") && !LOCAL_URL.matcher(value.strip()).matches()) {
            return false;
        }
        return PLAIN_VALUE.matcher(value).matches();
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
