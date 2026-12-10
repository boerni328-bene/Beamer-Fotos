package com.beamerfotos.app.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Größen beim Laden von Fotos (ohne Android, getestet in SizesTest). */
object Sizes {
    /** Längste Bildseite, die nie überschritten wird (Grafikspeicher und Zeichengrenze von Android). */
    const val MAX_SIDE = 4096

    /**
     * Zielgröße für ein Foto [w]×[h], damit es den Bereich [longSide]×[shortSide] ganz füllen kann,
     * ohne dass sehr große oder sehr breite Fotos (Panoramen) zu viel Speicher brauchen.
     * Die lange Seite bleibt höchstens doppelt so lang wie die des Bildschirms und höchstens [MAX_SIDE].
     * Nie größer als das Original, Seitenverhältnis bleibt.
     */
    fun target(w: Int, h: Int, longSide: Int, shortSide: Int): Pair<Int, Int> {
        if (w <= 0 || h <= 0) return w to h
        val big = max(w, h).toFloat()
        val small = min(w, h).toFloat()
        val cover = max(longSide / big, shortSide / small)
        val cap = min(2 * longSide, MAX_SIDE) / big
        val scale = minOf(cover, cap, 1f)
        return max(1, (w * scale).roundToInt()) to max(1, (h * scale).roundToInt())
    }
}
