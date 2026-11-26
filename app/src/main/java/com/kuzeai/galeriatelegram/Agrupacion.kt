package com.kuzeai.galeriatelegram

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Fotos y videos de un mismo día, en el mismo orden en que vienen en la lista. */
internal class GrupoDia(val dia: LocalDate, val items: List<ItemGaleria>)

internal fun diaDe(segundos: Int): LocalDate =
    Instant.ofEpochSecond(segundos.toLong()).atZone(ZoneId.systemDefault()).toLocalDate()

/** Agrupa por día respetando el orden de aparición (la galería viene de lo más nuevo a lo más viejo). */
internal fun agruparPorDia(lista: List<ItemGaleria>): List<GrupoDia> {
    val mapa = LinkedHashMap<LocalDate, ArrayList<ItemGaleria>>()
    for (x in lista) mapa.getOrPut(diaDe(x.fecha)) { ArrayList() }.add(x)
    return mapa.map { (dia, items) -> GrupoDia(dia, items) }
}

/** «Hoy», «Ayer» o «Miércoles 12 de noviembre» (con el año si no es el actual). */
internal fun tituloDia(dia: LocalDate, hoy: LocalDate = LocalDate.now()): String {
    if (dia == hoy) return "Hoy"
    if (dia == hoy.minusDays(1)) return "Ayer"
    val patron = if (dia.year == hoy.year) "EEEE d 'de' MMMM" else "EEEE d 'de' MMMM 'de' yyyy"
    return dia.format(DateTimeFormatter.ofPattern(patron, Locale("es")))
        .replaceFirstChar { it.uppercase() }
}

/** «Noviembre 2026»: lo que muestra la barra al arrastrarla. */
internal fun etiquetaMes(dia: LocalDate): String =
    dia.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale("es")))
        .replaceFirstChar { it.uppercase() }
