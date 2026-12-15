package com.regtime.domain.metricas

import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.ResumenJornadaEntity
import com.regtime.data.repo.DaySnapshotRepository

/** CU-10: métricas leídas de la base local (no de la nube), sobre los días ya cerrados. */
data class Metricas(
    val dias: Int,
    val diasCerrados: Int,
    val rutinasCumplidas: Int,
    val checkinsATiempo: Int,
    val diasModoEstricto: Int,
    val tareasVerificadas: Int,
    val tareasTotales: Int,
    val minutosFoco: Int,
    val retosAprobados: Int,
    val strikes: Int,
    val manipulaciones: Int,
    /** Sin strikes ni manipulaciones. */
    val diasLimpios: Int,
    /** null si ningún día tiene estadísticas de uso. */
    val minutosEntretenimiento: Int?,
    /** Del más reciente al más antiguo. */
    val resumenes: List<ResumenJornadaEntity>,
)

class MetricasService(private val db: AppDatabase, private val repo: DaySnapshotRepository, private val resumen: ResumenService) {

  /** Últimos [dias] días lógicos cerrados (hoy aún no cuenta). Cierra antes los días pendientes. */
  suspend fun metricas(dias: Int): Metricas {
    require(dias in 1..366) { "Rango inválido" }
    resumen.cerrarDiasPendientes()
    val hoy = repo.resolverDia().fecha
    val r = db.resumenes().desde(hoy.minusDays(dias.toLong())).filter { it.fechaLogica < hoy }
    val entretenimiento = r.mapNotNull { it.minutosEntretenimiento }
    return Metricas(
        dias = dias,
        diasCerrados = r.size,
        rutinasCumplidas = r.count { it.rutinaOk },
        checkinsATiempo = r.count { it.checkinATiempo },
        diasModoEstricto = r.count { it.modoEstricto },
        tareasVerificadas = r.sumOf { it.tareasVerificadas },
        tareasTotales = r.sumOf { it.tareasTotales },
        minutosFoco = r.sumOf { it.minutosFoco },
        retosAprobados = r.sumOf { it.retosAprobados },
        strikes = r.sumOf { it.strikes },
        manipulaciones = r.sumOf { it.manipulaciones },
        diasLimpios = r.count { it.strikes == 0 && it.manipulaciones == 0 },
        minutosEntretenimiento = if (entretenimiento.isEmpty()) null else entretenimiento.sum(),
        resumenes = r,
    )
  }
}
