package com.regtime.domain.gatekeeper

import com.regtime.core.time.Deadline
import com.regtime.core.time.Franja
import com.regtime.core.time.TimePoint
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Un caso por fila de Documentation/flujo_estado/precedencia-reglas.md, más combinaciones. */
class GatekeeperEngineTest {
  private val ahora = TimePoint(wallMs = 1_000_000_000L, elapsedMs = 500_000L, bootCount = 1, zone = ZoneId.of("UTC"))
  private val enUnaHora = Deadline.after(ahora, 3_600_000L)
  private val vencido = Deadline(ahora.wallMs - 1, ahora.elapsedMs - 1, ahora.bootCount)

  private val ocio = "com.instagram.android"
  private val otroOcio = "com.zhiliaoapp.musically"
  private val navegador = "com.android.chrome"
  private val trabajo = "com.slack"
  private val launcher = "com.android.launcher3"

  /** Día con todo cumplido, 19:30 dentro de la ventana de ocio, retos deshabilitados. */
  private val base =
      DaySnapshot(
          ahora = ahora,
          fechaLogica = LocalDate.of(2026, 12, 14),
          franja = Franja.TARDE_NOCHE,
          dentroVentanaOcio = true,
          minutosHastaLimiteNoche = 210,
          modoEstricto = false,
          listaHoyRegistrada = true,
          checkinEstaNocheHecho = false,
          retosHabilitados = false,
          contexto = Contexto.CASA,
          pasosRutina = listOf(PasoRutinaHecho("agua", EstadoPaso.COMPLETADO)),
          tareas = listOf(TareaHecho("t1", EstadoTarea.VERIFICADA, requeridaParaOcio = true)),
          listaDura = setOf(launcher),
          categorias =
              mapOf(
                  ocio to CategoriaApp.ENTRETENIMIENTO,
                  otroOcio to CategoriaApp.ENTRETENIMIENTO,
                  navegador to CategoriaApp.NEUTRA,
                  trabajo to CategoriaApp.TRABAJO,
              ),
      )

  private fun eval(s: DaySnapshot, pkg: String = ocio) = GatekeeperEngine.evaluar(s, pkg)

  @Test
  fun `fila 0 - la lista dura siempre se permite`() {
    val s = base.copy(franja = Franja.DESCANSO, focus = FocusActivo("f", emptySet()))
    assertEquals(Decision(Accion.PERMITIR, ReasonCode.LISTA_DURA), eval(s, launcher))
  }

  @Test
  fun `fila 1 - enfriamiento bloquea el ocio y la app infractora aunque sea neutra`() {
    val s = base.copy(enfriamiento = Enfriamiento(enUnaHora, packageInfractor = navegador))
    assertEquals(ReasonCode.ENFRIAMIENTO, eval(s).motivo)
    assertEquals(enUnaHora.wallMs, eval(s).bloqueadoHastaMs)
    assertEquals(ReasonCode.ENFRIAMIENTO, eval(s, navegador).motivo)
    assertEquals(Accion.PERMITIR, eval(s, trabajo).accion)
  }

  @Test
  fun `fila 1 - enfriamiento vencido no bloquea`() {
    val s = base.copy(enfriamiento = Enfriamiento(vencido, packageInfractor = ocio))
    assertEquals(Accion.PERMITIR_CON_CONCESION_DIRECTA, eval(s).accion)
  }

  @Test
  fun `fila 1 - el enfriamiento revoca concesiones vigentes`() {
    val s =
        base.copy(
            enfriamiento = Enfriamiento(enUnaHora, packageInfractor = ocio),
            concesiones = listOf(Concesion("c1", null, enUnaHora)))
    assertEquals(listOf("c1"), eval(s).concesionesARevocar)
  }

  @Test
  fun `fila 2 - focus bloquea y pausa fuera de la lista blanca salvo TRABAJO`() {
    val s = base.copy(focus = FocusActivo("f1", appsPermitidas = setOf("com.notion")))
    val neutra = eval(s, navegador)
    assertEquals(Accion.PAUSAR_FOCUS_Y_BLOQUEAR, neutra.accion)
    assertEquals(ReasonCode.FOCUS, neutra.motivo)
    assertEquals(Accion.PERMITIR, eval(s, "com.notion").accion)
    assertEquals(Accion.PERMITIR, eval(s, trabajo).accion)
    assertEquals(Accion.PAUSAR_FOCUS_Y_BLOQUEAR, eval(s, ocio).accion)
  }

  @Test
  fun `fila 2 - una sesion con el tiempo cumplido ya no bloquea aunque falte cerrarla`() {
    // Caso real: la sesión quedó en LISTA_PARA_CIERRE días atrás y seguía sacando a WhatsApp.
    val s = base.copy(focus = FocusActivo("f1", appsPermitidas = emptySet(), listaParaCierre = true))
    val neutra = eval(s, navegador)
    assertEquals(Accion.PERMITIR, neutra.accion)
    assertEquals(ReasonCode.SIN_RESTRICCION, neutra.motivo)
    // El ocio sigue sujeto a sus propias reglas, pero no al foco.
    assertTrue(ReasonCode.FOCUS !in eval(s, ocio).motivos)
  }

  @Test
  fun `fila 3 - horario de descanso`() {
    assertEquals(ReasonCode.HORARIO_DESCANSO, eval(base.copy(franja = Franja.DESCANSO)).motivo)
  }

  @Test
  fun `fila 4 - modo estricto sin lista bloquea`() {
    val s = base.copy(modoEstricto = true, listaHoyRegistrada = false)
    assertEquals(ReasonCode.CHECKIN_PENDIENTE, eval(s).motivo)
  }

  @Test
  fun `fila 4 - modo estricto con lista registrada ya no aplica, pero en TARDE_NOCHE si hay ocio`() {
    val s = base.copy(modoEstricto = true, listaHoyRegistrada = true)
    assertEquals(Accion.PERMITIR_CON_CONCESION_DIRECTA, eval(s).accion)
  }

  @Test
  fun `fila 5 - rutina pendiente`() {
    val s = base.copy(pasosRutina = listOf(PasoRutinaHecho("agua", EstadoPaso.PENDIENTE)))
    assertEquals(ReasonCode.RUTINA_PENDIENTE, eval(s).motivo)
  }

  @Test
  fun `fila 6 - obligacion critica con hora limite superada`() {
    val s =
        base.copy(
            tareas =
                base.tareas +
                    TareaHecho("jefe", EstadoTarea.PENDIENTE, esCritica = true, horaLimiteMs = ahora.wallMs - 1))
    val d = eval(s)
    assertEquals(ReasonCode.OBLIGACION_VENCIDA, d.motivo)
    assertEquals(listOf("jefe"), d.tareasPendientes)
  }

  @Test
  fun `fila 6 - critica aun en plazo o ya verificada no bloquea`() {
    val enPlazo = TareaHecho("a", EstadoTarea.PENDIENTE, esCritica = true, horaLimiteMs = ahora.wallMs + 1)
    val hecha = TareaHecho("b", EstadoTarea.VERIFICADA, esCritica = true, horaLimiteMs = ahora.wallMs - 1)
    assertEquals(Accion.PERMITIR_CON_CONCESION_DIRECTA, eval(base.copy(tareas = listOf(enPlazo, hecha))).accion)
  }

  @Test
  fun `fila 7 - fuera de ventana y modo estricto antes de la tarde`() {
    assertEquals(ReasonCode.FUERA_DE_VENTANA, eval(base.copy(dentroVentanaOcio = false)).motivo)
    val estrictoManana = base.copy(modoEstricto = true, franja = Franja.MANANA)
    assertEquals(ReasonCode.FUERA_DE_VENTANA, eval(estrictoManana).motivo)
  }

  @Test
  fun `fila 8 - contexto laboral`() {
    assertEquals(ReasonCode.CONTEXTO_LABORAL, eval(base.copy(contexto = Contexto.EMPRESA)).motivo)
  }

  @Test
  fun `fila 9 - tareas requeridas sin verificar`() {
    val s =
        base.copy(
            tareas =
                listOf(
                    TareaHecho("t1", EstadoTarea.EN_PROGRESO, requeridaParaOcio = true),
                    TareaHecho("t2", EstadoTarea.PENDIENTE, requeridaParaOcio = false)))
    val d = eval(s)
    assertEquals(ReasonCode.TAREAS_PENDIENTES, d.motivo)
    assertEquals(listOf("t1"), d.tareasPendientes)
  }

  @Test
  fun `fila 10 - check-in requerido 45 minutos antes de la hora limite`() {
    val s = base.copy(minutosHastaLimiteNoche = 45)
    assertEquals(ReasonCode.CHECKIN_REQUERIDO, eval(s).motivo)
    assertEquals(Accion.PERMITIR_CON_CONCESION_DIRECTA, eval(s.copy(checkinEstaNocheHecho = true)).accion)
    assertEquals(Accion.PERMITIR_CON_CONCESION_DIRECTA, eval(s.copy(minutosHastaLimiteNoche = 46)).accion)
  }

  @Test
  fun `fila 11 - concesion vigente permite sin reto`() {
    val s = base.copy(retosHabilitados = true, concesiones = listOf(Concesion("c1", ocio, enUnaHora)))
    assertEquals(Decision(Accion.PERMITIR, ReasonCode.CONCESION_VIGENTE), eval(s))
    // Concesión de otra app, revocada o vencida no sirve.
    assertEquals(Accion.PEDIR_RETO, eval(s, otroOcio).accion)
    val inutiles =
        listOf(Concesion("r", null, enUnaHora, revocada = true), Concesion("v", null, vencido))
    assertEquals(Accion.PEDIR_RETO, eval(s.copy(concesiones = inutiles)).accion)
  }

  @Test
  fun `fila 12 - reto requerido`() {
    assertEquals(Accion.PEDIR_RETO, eval(base.copy(retosHabilitados = true)).accion)
  }

  @Test
  fun `fila 13 - sin restriccion crea concesion directa y las apps no ocio se permiten`() {
    assertEquals(Accion.PERMITIR_CON_CONCESION_DIRECTA, eval(base).accion)
    assertEquals(Decision(Accion.PERMITIR, ReasonCode.SIN_RESTRICCION), eval(base, navegador))
    assertEquals(Accion.PERMITIR, eval(base, "com.desconocida").accion) // sin clasificar = NEUTRA
  }

  @Test
  fun `las apps neutras ignoran las filas 3 a 10`() {
    val todoMal =
        base.copy(
            franja = Franja.DESCANSO,
            modoEstricto = true,
            listaHoyRegistrada = false,
            contexto = Contexto.EMPRESA)
    assertEquals(Accion.PERMITIR, eval(todoMal, navegador).accion)
  }

  @Test
  fun `la decision lista todos los motivos en orden de precedencia`() {
    val s =
        base.copy(
            dentroVentanaOcio = false,
            contexto = Contexto.EMPRESA,
            pasosRutina = listOf(PasoRutinaHecho("agua", EstadoPaso.PENDIENTE)))
    val d = eval(s)
    assertEquals(ReasonCode.RUTINA_PENDIENTE, d.motivo)
    assertEquals(
        listOf(ReasonCode.RUTINA_PENDIENTE, ReasonCode.FUERA_DE_VENTANA, ReasonCode.CONTEXTO_LABORAL),
        d.motivos)
  }

  @Test
  fun `RN-09 - solo una validacion tecnica por dia cuenta como cumplida`() {
    val unaTecnica = base.copy(pasosRutina = listOf(PasoRutinaHecho("cama", EstadoPaso.PENDIENTE_VALIDACION_TECNICA)))
    assertEquals(Accion.PERMITIR_CON_CONCESION_DIRECTA, eval(unaTecnica).accion)

    val dosTecnicas =
        unaTecnica.copy(
            tareas = listOf(TareaHecho("t1", EstadoTarea.PENDIENTE_VALIDACION_TECNICA, requeridaParaOcio = true)))
    val d = eval(dosTecnicas)
    assertEquals(ReasonCode.TAREAS_PENDIENTES, d.motivo)
    assertEquals(listOf("t1"), d.tareasPendientes)
  }

  @Test
  fun `fase del dia`() {
    assertEquals(
        FaseDia.CHECKIN_PENDIENTE_ESTRICTO,
        GatekeeperEngine.faseDelDia(base.copy(modoEstricto = true, listaHoyRegistrada = false)))
    assertEquals(
        FaseDia.RUTINA_PENDIENTE,
        GatekeeperEngine.faseDelDia(base.copy(pasosRutina = listOf(PasoRutinaHecho("a", EstadoPaso.PENDIENTE)))))
    // La validación técnica no frena la fase productiva.
    val tecnica = base.copy(pasosRutina = listOf(PasoRutinaHecho("a", EstadoPaso.PENDIENTE_VALIDACION_TECNICA)))
    assertEquals(FaseDia.OCIO_DISPONIBLE, GatekeeperEngine.faseDelDia(tecnica))
    assertEquals(FaseDia.PRODUCTIVA, GatekeeperEngine.faseDelDia(base.copy(contexto = Contexto.EMPRESA)))
    assertEquals(FaseDia.OCIO_DISPONIBLE, GatekeeperEngine.faseDelDia(base))
    assertTrue(GatekeeperEngine.motivosSinOcio(base).isEmpty())
  }
}
