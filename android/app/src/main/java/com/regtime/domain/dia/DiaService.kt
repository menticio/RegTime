package com.regtime.domain.dia

import androidx.room.withTransaction
import com.regtime.core.id.Uuid7
import com.regtime.core.time.DayClock
import com.regtime.core.time.Franja
import com.regtime.core.time.TimePoint
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.AppClasificadaEntity
import com.regtime.data.db.entities.CategoriaTarea
import com.regtime.data.db.entities.CheckinNocturnoEntity
import com.regtime.data.db.entities.OrigenTarea
import com.regtime.data.db.entities.OverridePerfilEntity
import com.regtime.data.db.entities.PasoRutinaEntity
import com.regtime.data.db.entities.PerfilEntity
import com.regtime.data.db.entities.RegistroRutinaEntity
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.db.entities.TipoValidacionPaso
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.data.repo.PerfilResolver
import com.regtime.domain.foto.EvaluadorLuz
import com.regtime.domain.foto.MedicionLuz
import com.regtime.domain.foto.ResultadoFoto
import com.regtime.domain.gatekeeper.CategoriaApp
import com.regtime.domain.gatekeeper.Contexto
import com.regtime.domain.gatekeeper.DaySnapshot
import com.regtime.domain.gatekeeper.EstadoPaso
import com.regtime.domain.gatekeeper.EstadoTarea
import com.regtime.domain.gatekeeper.FaseDia
import com.regtime.domain.gatekeeper.GatekeeperEngine
import com.regtime.domain.gatekeeper.ReasonCode
import java.time.LocalDate
import java.time.LocalTime
import org.json.JSONArray
import org.json.JSONObject

data class EstadoDia(
    val fechaLogica: LocalDate,
    val fase: FaseDia,
    val franja: Franja,
    val motivosSinOcio: List<ReasonCode>,
    val modoEstricto: Boolean,
    val perfilId: String,
    val perfilNombre: String,
    val pasosCompletados: Int,
    val pasosTotales: Int,
    val tareasVerificadas: Int,
    val tareasTotales: Int,
    val checkinEstaNocheHecho: Boolean,
    /** Fecha lógica para la que se registraría un check-in ahora mismo. */
    val fechaCheckinObjetivo: LocalDate,
    val concesionHastaMs: Long?,
    val contexto: Contexto,
    /** Fila 1: enfriamiento o bloqueo del día por strikes vigente (epoch ms). */
    val enfriamientoHastaMs: Long? = null,
)

data class TareaNueva(
    val titulo: String,
    val categoria: CategoriaTarea,
    val tipoValidacion: TipoValidacion,
    val requeridaParaOcio: Boolean,
    val esCritica: Boolean = false,
    val horaLimite: LocalTime? = null,
    val minutosRequeridos: Int? = null,
    /** Lista blanca del Focus Timer (package names). */
    val appsPermitidas: List<String> = emptyList(),
    /** UBICACION: zona donde se valida. */
    val zonaRequeridaId: String? = null,
)

data class PasoNuevo(
    val id: String?,
    val nombre: String,
    val tipoValidacion: TipoValidacionPaso,
    val segundosMinimos: Int?,
)

/**
 * Casos de uso del día (CU-01, CU-02, CU-03, CU-11 y la gestión de tareas). Toda validación
 * anti-trampa vive aquí, nunca en la UI (Documentation/06 §2, principio 6).
 */
class DiaService(private val db: AppDatabase, private val repo: DaySnapshotRepository) {

  companion object {
    /** Métodos de validación de tareas implementados hasta ahora; el resto llega en fases posteriores. */
    val TIPOS_TAREA_DISPONIBLES = setOf(TipoValidacion.CONFIRMACION, TipoValidacion.FOCUS_TIMER, TipoValidacion.UBICACION, TipoValidacion.FOTO)

    /** RN-08: tareas que se pueden posponer por día lógico. */
    const val CUPO_POSPOSICION = 1
    private val HORA_LIMITE_MAXIMA: LocalTime = LocalTime.of(23, 0)
  }

  // ---------- Estado ----------

  suspend fun estadoDia(): EstadoDia {
    val s: DaySnapshot = repo.snapshot()
    val dia = repo.resolverDia(s.ahora)
    return EstadoDia(
        fechaLogica = s.fechaLogica,
        fase = GatekeeperEngine.faseDelDia(s),
        franja = s.franja,
        motivosSinOcio = GatekeeperEngine.motivosSinOcio(s),
        modoEstricto = s.modoEstricto,
        perfilId = dia.perfil.id,
        perfilNombre = dia.perfil.nombre,
        pasosCompletados = s.pasosRutina.count { it.estado != EstadoPaso.PENDIENTE },
        pasosTotales = s.pasosRutina.size,
        tareasVerificadas = s.tareas.count { it.estado == EstadoTarea.VERIFICADA },
        tareasTotales = s.tareas.size,
        checkinEstaNocheHecho = s.checkinEstaNocheHecho,
        fechaCheckinObjetivo = fechaCheckinObjetivo(s),
        concesionHastaMs =
            s.concesiones.filter { !it.revocada && it.hasta.isActiveAt(s.ahora) }.maxOfOrNull { it.hasta.wallMs },
        contexto = s.contexto,
        enfriamientoHastaMs = s.enfriamiento?.takeIf { it.hasta.isActiveAt(s.ahora) }?.hasta?.wallMs,
    )
  }

  // ---------- Perfiles (CU-01) ----------

  suspend fun perfiles(): List<PerfilEntity> = db.perfiles().activos()

  suspend fun guardarPerfil(p: PerfilEntity): PerfilEntity {
    validarPerfil(p)
    val ahora = repo.resolverDia().ahora.wallMs
    return db.withTransaction {
      val otros = db.perfiles().activos().filter { it.id != p.id }
      otros.firstOrNull { it.diasSemana and p.diasSemana != 0 }?.let {
        throw ReglaException.validacion("Los días se solapan con el perfil «${it.nombre}»")
      }
      val previo = db.perfiles().porId(p.id)
      val guardado = p.copy(sync = previo?.sync?.touch(ahora) ?: SyncMeta.new(ahora))
      if (guardado.esPredeterminado) {
        otros.filter { it.esPredeterminado }.forEach {
          db.perfiles().upsert(it.copy(esPredeterminado = false, sync = it.sync.touch(ahora)))
        }
      }
      db.perfiles().upsert(guardado)
      guardado
    }
  }

  /**
   * RF-01: fuerza un perfil para el día lógico actual. Caduca sola al terminar el día porque se
   * guarda por fecha lógica. null = quitar el override.
   */
  suspend fun forzarPerfilHoy(perfilId: String?, motivo: String?) {
    val dia = repo.resolverDia()
    val ahora = dia.ahora.wallMs
    db.withTransaction {
      val previo = db.perfiles().overrideIncluyendoBorrado(dia.fecha)
      if (perfilId == null) {
        if (previo != null && previo.sync.deletedAt == null) {
          db.perfiles().upsertOverride(previo.copy(sync = previo.sync.softDelete(ahora)))
          repo.auditar(dia.ahora, dia.fecha, TipoEvento.PERFIL, "override_perfil", dia.fecha.toString(), previo.perfilId, null, "override quitado")
        }
        return@withTransaction
      }
      val perfil =
          db.perfiles().porId(perfilId)?.takeIf { it.sync.deletedAt == null }
              ?: throw ReglaException(ReglaException.NO_ENCONTRADO, "Perfil no encontrado")
      db.perfiles()
          .upsertOverride(
              OverridePerfilEntity(
                  fechaLogica = dia.fecha,
                  perfilId = perfil.id,
                  motivo = motivo?.trim()?.takeIf { it.isNotEmpty() },
                  sync = previo?.sync?.touch(ahora)?.copy(deletedAt = null) ?: SyncMeta.new(ahora)))
      repo.auditar(dia.ahora, dia.fecha, TipoEvento.PERFIL, "override_perfil", dia.fecha.toString(), dia.perfil.id, perfil.id, motivo)
    }
  }

  /** Perfil forzado hoy, si lo hay. */
  suspend fun perfilForzadoHoy(): String? = db.perfiles().override(repo.resolverDia().fecha)?.perfilId

  private fun validarPerfil(p: PerfilEntity) {
    if (p.nombre.isBlank()) throw ReglaException.validacion("El perfil necesita un nombre")
    if (p.horaLimiteNoche > HORA_LIMITE_MAXIMA) throw ReglaException.validacion("La hora límite nocturna es como máximo 23:00")
    if ((p.jornadaInicio == null) != (p.jornadaFin == null)) throw ReglaException.validacion("La jornada necesita inicio y fin")
    if ((p.ventanaOcioInicio == null) != (p.ventanaOcioFin == null)) throw ReglaException.validacion("La ventana de ocio necesita inicio y fin")
    if (p.minTareas < 1 || p.maxTareas < p.minTareas) throw ReglaException.validacion("Rango de tareas inválido")
    if (p.enfriamientoMinStrike3 !in 20..40) throw ReglaException.validacion("El enfriamiento debe estar entre 20 y 40 minutos")
    if (p.duracionConcesionMin !in 5..240) throw ReglaException.validacion("La concesión debe durar entre 5 y 240 minutos")
  }

  // ---------- Apps (RF-02) ----------

  suspend fun appsClasificadas(): List<AppClasificadaEntity> = db.apps().todas()

  suspend fun clasificarApps(apps: List<Triple<String, String, CategoriaApp>>) {
    val ahora = repo.resolverDia().ahora
    val previas = db.apps().todas().associateBy { it.packageName }
    db.apps()
        .upsertAll(
            apps.map { (pkg, etiqueta, categoria) ->
              val previa = previas[pkg]
              AppClasificadaEntity(
                  packageName = pkg,
                  etiqueta = etiqueta,
                  categoria = categoria,
                  esRiesgoVisual = previa?.esRiesgoVisual ?: false,
                  sync = previa?.sync?.touch(ahora.wallMs) ?: SyncMeta.new(ahora.wallMs),
              )
            })
  }

  /** CU-09: marca una app como de riesgo visual (sin clasificar queda NEUTRA). */
  suspend fun marcarRiesgoVisual(packageName: String, etiqueta: String, riesgo: Boolean) {
    if (packageName.isBlank()) throw ReglaException.validacion("Falta la app")
    val ahora = repo.resolverDia().ahora.wallMs
    val previa = db.apps().todas().firstOrNull { it.packageName == packageName }
    db.apps()
        .upsertAll(
            listOf(
                previa?.copy(esRiesgoVisual = riesgo, sync = previa.sync.touch(ahora))
                    ?: AppClasificadaEntity(packageName, etiqueta, CategoriaApp.NEUTRA, esRiesgoVisual = riesgo, sync = SyncMeta.new(ahora))))
  }

  // ---------- Rutina (CU-03) ----------

  data class PasoDelDia(val paso: PasoRutinaEntity, val registro: RegistroRutinaEntity?)

  suspend fun pasosDeHoy(): List<PasoDelDia> {
    val dia = repo.resolverDia()
    val registros = db.rutina().registros(dia.fecha).associateBy { it.pasoId }
    return db.rutina().pasosActivos(dia.perfil.id).map { PasoDelDia(it, registros[it.id]) }
  }

  /** Reemplaza la plantilla de rutina del perfil efectivo de hoy (los pasos quitados se desactivan). */
  suspend fun guardarPasosRutina(pasos: List<PasoNuevo>) {
    pasos.forEach {
      if (it.nombre.isBlank()) throw ReglaException.validacion("Cada paso necesita un nombre")
      if (it.tipoValidacion == TipoValidacionPaso.TEMPORIZADOR && (it.segundosMinimos ?: 0) <= 0) {
        throw ReglaException.validacion("El paso «${it.nombre}» necesita una duración")
      }
    }
    val dia = repo.resolverDia()
    val ahora = dia.ahora.wallMs
    db.withTransaction {
      val actuales = db.rutina().pasosActivos(dia.perfil.id).associateBy { it.id }
      val conservados = pasos.mapNotNull { it.id }.toSet()
      db.rutina()
          .upsertPasos(
              actuales.values.filter { it.id !in conservados }.map { it.copy(activo = false, sync = it.sync.touch(ahora)) })
      db.rutina()
          .upsertPasos(
              pasos.mapIndexed { i, nuevo ->
                val previo = nuevo.id?.let { actuales[it] }
                PasoRutinaEntity(
                    id = previo?.id ?: Uuid7.generate(ahora),
                    perfilId = dia.perfil.id,
                    orden = i + 1,
                    nombre = nuevo.nombre.trim(),
                    tipoValidacion = nuevo.tipoValidacion,
                    segundosMinimos = nuevo.segundosMinimos,
                    activo = true,
                    sync = previo?.sync?.touch(ahora) ?: SyncMeta.new(ahora),
                )
              })
    }
  }

  /** Inicia un paso con temporizador: el tiempo se mide en Kotlin con reloj monotónico. */
  suspend fun iniciarPaso(pasoId: String) {
    val (dia, paso, registro) = pasoYRegistro(pasoId)
    if (paso.tipoValidacion != TipoValidacionPaso.TEMPORIZADOR) throw ReglaException.regla("Este paso no usa temporizador")
    if (registro?.estado == EstadoPaso.COMPLETADO) throw ReglaException(ReglaException.ESTADO_INVALIDO, "El paso ya está completado")
    val inicio =
        JSONObject().put("inicio", dia.ahora.wallMs).put("inicioElapsed", dia.ahora.elapsedMs).put("boot", dia.ahora.bootCount)
    guardarRegistro(dia.fecha, dia.ahora, paso, registro, EstadoPaso.PENDIENTE, "TEMPORIZADOR_INICIADO", inicio.toString())
  }

  /**
   * Completa un paso. [alternativaTecnica] = RN-06: el usuario completó la alternativa porque el
   * método directo falló; queda PENDIENTE_VALIDACION_TECNICA y el cupo lo aplica el Gatekeeper.
   */
  suspend fun completarPaso(pasoId: String, alternativaTecnica: String?): EstadoPaso {
    val (dia, paso, registro) = pasoYRegistro(pasoId)
    if (registro?.estado == EstadoPaso.COMPLETADO) return EstadoPaso.COMPLETADO
    if (alternativaTecnica != null) {
      if (alternativaTecnica.isBlank()) throw ReglaException.validacion("Indica qué alternativa completaste")
      // RN-06: en FOTO la alternativa exige una foto fallida por poca luz (CU-03 FA-01).
      if (paso.tipoValidacion == TipoValidacionPaso.FOTO &&
          registro?.evidenciaJson?.let(::JSONObject)?.has(TareaEvidencia.CLAVE_FALLO) != true) {
        throw ReglaException.regla("La alternativa solo está disponible tras una foto con poca luz")
      }
      guardarRegistro(
          dia.fecha, dia.ahora, paso, registro, EstadoPaso.PENDIENTE_VALIDACION_TECNICA, "ALTERNATIVA", registro?.evidenciaJson, alternativaTecnica)
      return EstadoPaso.PENDIENTE_VALIDACION_TECNICA
    }
    when (paso.tipoValidacion) {
      TipoValidacionPaso.TEMPORIZADOR -> {
        val ev = registro?.evidenciaJson?.let(::JSONObject) ?: throw ReglaException.regla("Inicia el temporizador primero")
        val requerido = (paso.segundosMinimos ?: 0) * 1000L
        val transcurrido =
            if (ev.getInt("boot") == dia.ahora.bootCount) dia.ahora.elapsedMs - ev.getLong("inicioElapsed")
            else dia.ahora.wallMs - ev.getLong("inicio")
        if (transcurrido < requerido) {
          throw ReglaException.regla("Faltan ${(requerido - transcurrido + 999) / 1000} s")
        }
      }
      TipoValidacionPaso.CONFIRMACION -> Unit
      TipoValidacionPaso.FOTO -> throw ReglaException.regla("Este paso se valida con una foto")
    }
    guardarRegistro(dia.fecha, dia.ahora, paso, registro, EstadoPaso.COMPLETADO, paso.tipoValidacion.name, registro?.evidenciaJson)
    return EstadoPaso.COMPLETADO
  }

  /**
   * CU-03 con FOTO: la medición la toma la cámara nativa. Con poca luz el paso sigue pendiente y
   * queda registrado el fallo técnico, que habilita la alternativa (FA-01). Un paso en validación
   * técnica puede completarse después con una foto válida.
   */
  suspend fun completarPasoConFoto(pasoId: String, medicion: MedicionLuz): ResultadoFoto {
    val (dia, paso, registro) = pasoYRegistro(pasoId)
    if (paso.tipoValidacion != TipoValidacionPaso.FOTO) throw ReglaException.regla("Este paso no se valida con foto")
    if (registro?.estado == EstadoPaso.COMPLETADO) return ResultadoFoto.COMPLETADO
    val evidencia = (registro?.evidenciaJson?.let(::JSONObject) ?: JSONObject()).put("luminancia", medicion.luminanciaMedia)
    if (!EvaluadorLuz.suficiente(medicion)) {
      evidencia.put(TareaEvidencia.CLAVE_FALLO, dia.ahora.wallMs)
      guardarRegistro(
          dia.fecha, dia.ahora, paso, registro, registro?.estado ?: EstadoPaso.PENDIENTE, "FOTO", evidencia.toString(), registro?.motivoAlternativa)
      return ResultadoFoto.BAJA_LUZ
    }
    guardarRegistro(dia.fecha, dia.ahora, paso, registro, EstadoPaso.COMPLETADO, "FOTO", evidencia.toString())
    return ResultadoFoto.COMPLETADO
  }

  private suspend fun pasoYRegistro(pasoId: String): Triple<com.regtime.data.repo.DiaResuelto, PasoRutinaEntity, RegistroRutinaEntity?> {
    val dia = repo.resolverDia()
    val paso =
        db.rutina().pasosActivos(dia.perfil.id).firstOrNull { it.id == pasoId }
            ?: throw ReglaException(ReglaException.NO_ENCONTRADO, "Paso no encontrado")
    return Triple(dia, paso, db.rutina().registros(dia.fecha).firstOrNull { it.pasoId == pasoId })
  }

  private suspend fun guardarRegistro(
      fecha: LocalDate,
      ahora: TimePoint,
      paso: PasoRutinaEntity,
      previo: RegistroRutinaEntity?,
      estado: EstadoPaso,
      metodo: String,
      evidencia: String?,
      motivoAlternativa: String? = null,
  ) {
    val registro =
        RegistroRutinaEntity(
            id = previo?.id ?: Uuid7.generate(ahora.wallMs),
            fechaLogica = fecha,
            pasoId = paso.id,
            estado = estado,
            metodoUsado = metodo,
            motivoAlternativa = motivoAlternativa,
            evidenciaJson = evidencia,
            completadoEn =
                when {
                  estado == EstadoPaso.PENDIENTE -> null
                  previo?.estado == estado -> previo.completadoEn ?: ahora.wallMs
                  else -> ahora.wallMs
                },
            sync = previo?.sync?.touch(ahora.wallMs) ?: SyncMeta.new(ahora.wallMs),
        )
    db.rutina().upsertRegistro(registro)
    if (previo?.estado != estado) {
      repo.auditar(ahora, fecha, TipoEvento.RUTINA, "registro_rutina", registro.id, previo?.estado?.name, estado.name, motivoAlternativa)
    }
  }

  // ---------- Check-in nocturno (CU-02) ----------

  /** Por la mañana sin lista de hoy (modo estricto o primer día) se registra hoy; si no, mañana. */
  private fun fechaCheckinObjetivo(s: DaySnapshot): LocalDate =
      if (!s.listaHoyRegistrada && (s.franja == Franja.MANANA || s.franja == Franja.JORNADA)) s.fechaLogica
      else s.fechaLogica.plusDays(1)

  suspend fun registrarCheckin(tareas: List<TareaNueva>): LocalDate {
    val s = repo.snapshot()
    val dia = repo.resolverDia(s.ahora)
    val objetivo = fechaCheckinObjetivo(s)
    val perfilObjetivo =
        PerfilResolver.efectivo(db.perfiles().activos(), objetivo, db.perfiles().override(objetivo)?.perfilId)
            ?: dia.perfil
    validarTareas(tareas, perfilObjetivo, objetivo)
    validarZonas(tareas)

    val limiteHoy = DayClock.instanteLimiteNoche(dia.fecha, PerfilResolver.horario(dia.perfil), s.ahora.zone)
    val aTiempo = objetivo == dia.fecha.plusDays(1) && s.ahora.wallMs < limiteHoy
    val ahora = s.ahora.wallMs

    db.withTransaction {
      val previo = db.checkins().para(objetivo)
      if (previo != null) {
        // RN-08: tras la hora límite la lista queda sellada.
        if (!aTiempo) throw ReglaException.regla("La lista de ese día ya está sellada")
        db.tareas().delDia(objetivo).filter { it.origen == OrigenTarea.CHECKIN_NOCTURNO }.forEach {
          db.tareas().upsert(it.copy(sync = it.sync.softDelete(ahora)))
        }
      } else {
        db.checkins()
            .insertar(CheckinNocturnoEntity(objetivo, perfilObjetivo.id, ahora, aTiempo, SyncMeta.new(ahora)))
      }
      db.tareas().insertar(tareas.map { nuevaTarea(it, objetivo, perfilObjetivo, OrigenTarea.CHECKIN_NOCTURNO, s.ahora) })
      repo.auditar(s.ahora, dia.fecha, TipoEvento.TAREA, "checkins_nocturnos", objetivo.toString(), aEstado = if (aTiempo) "A_TIEMPO" else "TARDE", motivo = "${tareas.size} tareas")
    }
    return objetivo
  }

  private fun validarTareas(tareas: List<TareaNueva>, perfil: PerfilEntity, objetivo: LocalDate) {
    if (tareas.size !in perfil.minTareas..perfil.maxTareas) {
      throw ReglaException.validacion("Registra entre ${perfil.minTareas} y ${perfil.maxTareas} tareas para $objetivo")
    }
    if (tareas.none { it.requeridaParaOcio }) throw ReglaException.validacion("Marca al menos una tarea como requerida para el ocio")
    tareas.forEach(::validarTarea)
  }

  private fun validarTarea(t: TareaNueva) {
    if (t.titulo.isBlank()) throw ReglaException.validacion("Cada tarea necesita un título")
    if (t.tipoValidacion !in TIPOS_TAREA_DISPONIBLES) {
      throw ReglaException.regla("La validación ${t.tipoValidacion} aún no está disponible")
    }
    if (t.tipoValidacion == TipoValidacion.FOCUS_TIMER && (t.minutosRequeridos ?: 0) !in 1..480) {
      throw ReglaException.validacion("«${t.titulo}» necesita entre 1 y 480 minutos de foco")
    }
    if (t.esCritica && t.horaLimite == null) throw ReglaException.validacion("«${t.titulo}» es crítica: indica la hora límite")
    if (t.tipoValidacion == TipoValidacion.UBICACION && t.zonaRequeridaId.isNullOrBlank()) {
      throw ReglaException.validacion("«${t.titulo}» necesita una zona")
    }
  }

  /** La zona de una tarea UBICACION debe existir (RN-03). */
  private suspend fun validarZonas(tareas: List<TareaNueva>) {
    val zonas = db.zonas().activas().map { it.id }.toSet()
    tareas.filter { it.tipoValidacion == TipoValidacion.UBICACION }.forEach {
      if (it.zonaRequeridaId !in zonas) throw ReglaException.validacion("La zona de «${it.titulo}» no existe")
    }
  }

  private fun nuevaTarea(t: TareaNueva, fecha: LocalDate, perfil: PerfilEntity, origen: OrigenTarea, ahora: TimePoint) =
      TareaEntity(
          id = Uuid7.generate(ahora.wallMs),
          fechaLogica = fecha,
          titulo = t.titulo.trim(),
          categoria = t.categoria,
          tipoValidacion = t.tipoValidacion,
          minutosRequeridos = t.minutosRequeridos.takeIf { t.tipoValidacion == TipoValidacion.FOCUS_TIMER },
          appsPermitidasJson =
              t.appsPermitidas.takeIf { t.tipoValidacion == TipoValidacion.FOCUS_TIMER && it.isNotEmpty() }?.let {
                JSONArray(it.distinct()).toString()
              },
          zonaRequeridaId = t.zonaRequeridaId.takeIf { t.tipoValidacion == TipoValidacion.UBICACION },
          requeridaParaOcio = t.requeridaParaOcio,
          esCritica = t.esCritica,
          horaLimite = t.horaLimite?.let { Vencimiento.instante(fecha, it, perfil.horaDespertar, ahora.zone) },
          origen = origen,
          sync = SyncMeta.new(ahora.wallMs),
      )

  // ---------- Tareas ----------

  suspend fun tareasDeHoy(): List<TareaEntity> {
    materializarVencidas()
    return db.tareas().delDia(repo.resolverDia().fecha)
  }

  /**
   * Persiste VENCIDA en las tareas que superaron su hora límite, con auditoría (RNF-08). El motor ya
   * lo deriva al leer; esto deja el estado visible y trazable. Devuelve cuántas cambiaron.
   */
  suspend fun materializarVencidas(): Int {
    val dia = repo.resolverDia()
    return db.withTransaction {
      val vencidas = db.tareas().delDia(dia.fecha).filter { Vencimiento.vence(it.estado, it.horaLimite, dia.ahora.wallMs) }
      vencidas.forEach {
        db.tareas().upsert(it.copy(estado = EstadoTarea.VENCIDA, sync = it.sync.touch(dia.ahora.wallMs)))
        repo.auditar(dia.ahora, dia.fecha, TipoEvento.TAREA, "tareas_diarias", it.id, it.estado.name, EstadoTarea.VENCIDA.name, "hora_limite")
      }
      vencidas.size
    }
  }

  /** CU-11: obligación nueva durante el día. Nunca se eliminan tareas del día (RN-08). */
  suspend fun agregarTareaAdHoc(t: TareaNueva): TareaEntity {
    validarTarea(t)
    validarZonas(listOf(t))
    val dia = repo.resolverDia()
    val tarea = nuevaTarea(t, dia.fecha, dia.perfil, OrigenTarea.AD_HOC, dia.ahora)
    if (tarea.horaLimite != null && tarea.horaLimite <= dia.ahora.wallMs) {
      throw ReglaException.validacion("La hora límite ya pasó")
    }
    db.withTransaction {
      db.tareas().insertar(listOf(tarea))
      repo.auditar(dia.ahora, dia.fecha, TipoEvento.TAREA, "tareas_diarias", tarea.id, null, tarea.estado.name, "AD_HOC")
    }
    return tarea
  }

  /** RN-08: como máximo [CUPO_POSPOSICION] por día y nunca una tarea requerida para el ocio. */
  suspend fun posponerTarea(tareaId: String, motivo: String): EstadoTarea {
    if (motivo.isBlank()) throw ReglaException.validacion("Indica por qué la pospones")
    val dia = repo.resolverDia()
    return db.withTransaction {
      val tarea = tareaDeHoy(tareaId, dia.fecha)
      when {
        tarea.estado == EstadoTarea.POSPUESTA -> return@withTransaction EstadoTarea.POSPUESTA
        tarea.requeridaParaOcio -> throw ReglaException.regla("Una tarea requerida para el ocio no se puede posponer")
        tarea.estado == EstadoTarea.VERIFICADA -> throw ReglaException(ReglaException.ESTADO_INVALIDO, "La tarea ya está verificada")
        tarea.estado == EstadoTarea.EN_PROGRESO -> throw ReglaException(ReglaException.ESTADO_INVALIDO, "Cancela primero la sesión de foco")
        db.tareas().pospuestasDelDia(dia.fecha) >= CUPO_POSPOSICION -> throw ReglaException.regla("Ya pospusiste una tarea hoy")
      }
      db.tareas()
          .upsert(tarea.copy(estado = EstadoTarea.POSPUESTA, motivoPosposicion = motivo.trim(), sync = tarea.sync.touch(dia.ahora.wallMs)))
      repo.auditar(dia.ahora, dia.fecha, TipoEvento.TAREA, "tareas_diarias", tarea.id, tarea.estado.name, EstadoTarea.POSPUESTA.name, motivo.trim())
      EstadoTarea.POSPUESTA
    }
  }

  private suspend fun tareaDeHoy(tareaId: String, fecha: LocalDate): TareaEntity {
    val tarea = db.tareas().porId(tareaId)?.takeIf { it.sync.deletedAt == null }
        ?: throw ReglaException(ReglaException.NO_ENCONTRADO, "Tarea no encontrada")
    if (tarea.fechaLogica != fecha) throw ReglaException.regla("Solo se pueden gestionar tareas de hoy")
    return tarea
  }

  /** Solo CONFIRMACION; FOCUS_TIMER se verifica al cerrar la sesión (RN-02). */
  suspend fun confirmarTarea(tareaId: String, nota: String?): EstadoTarea {
    val dia = repo.resolverDia()
    val tarea = tareaDeHoy(tareaId, dia.fecha)
    if (tarea.tipoValidacion != TipoValidacion.CONFIRMACION) throw ReglaException.regla("Esta tarea se valida con ${tarea.tipoValidacion}")
    if (tarea.estado == EstadoTarea.VERIFICADA) return EstadoTarea.VERIFICADA
    val ahora = dia.ahora.wallMs
    val tardia = tarea.horaLimite != null && ahora > tarea.horaLimite
    db.tareas()
        .upsert(
            tarea.copy(
                estado = EstadoTarea.VERIFICADA,
                notaCierre = nota?.takeIf { it.isNotBlank() },
                completadaEn = ahora,
                esTardia = tardia,
                sync = tarea.sync.touch(ahora)))
    repo.auditar(dia.ahora, dia.fecha, TipoEvento.TAREA, "tareas_diarias", tarea.id, tarea.estado.name, EstadoTarea.VERIFICADA.name)
    return EstadoTarea.VERIFICADA
  }
}
