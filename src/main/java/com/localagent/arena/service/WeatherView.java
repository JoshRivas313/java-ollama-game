package com.localagent.arena.service;

import com.localagent.arena.model.Weather;

/** El clima de la ronda, como lo muestra la pantalla y lo lee Gemma. */
public record WeatherView(String key, String label, String effect) {

    public static WeatherView of(Weather w) {
        return new WeatherView(w.key(), w.label(), w.effect());
    }
}
