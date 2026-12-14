package com.regtime.domain.contexto

import org.junit.Assert.assertEquals
import org.junit.Test

class ValidadorUbicacionTest {
  // Bogotá, Plaza de Bolívar.
  private val zona = ZonaRequerida("Oficina", 4.598056, -74.076111, 150, setOf("Corp"))
  private fun lectura(lat: Double = 4.598056, lon: Double = -74.076111, precision: Float = 20f, mock: Boolean = false) =
      Lectura(lat, lon, precision, mock)

  @Test
  fun `wifi de la zona verifica sin gps`() {
    assertEquals(ResultadoUbicacion.VERIFICADA_WIFI, ValidadorUbicacion.evaluar(zona, "Corp", null))
  }

  @Test
  fun `gps dentro y fuera del radio`() {
    assertEquals(ResultadoUbicacion.VERIFICADA_GPS, ValidadorUbicacion.evaluar(zona, null, lectura(lat = 4.5990)))
    // ~0,002° de latitud ≈ 220 m: fuera de 150 m.
    assertEquals(ResultadoUbicacion.FUERA_DE_ZONA, ValidadorUbicacion.evaluar(zona, "Cafe", lectura(lat = 4.600056)))
  }

  @Test
  fun `mock se rechaza aunque este dentro`() {
    assertEquals(ResultadoUbicacion.SIMULADA, ValidadorUbicacion.evaluar(zona, null, lectura(mock = true)))
  }

  @Test
  fun `sin lectura o con precision pobre es fallo tecnico`() {
    assertEquals(ResultadoUbicacion.SIN_SENAL, ValidadorUbicacion.evaluar(zona, null, null))
    assertEquals(ResultadoUbicacion.SIN_SENAL, ValidadorUbicacion.evaluar(zona, null, lectura(precision = 500f)))
  }

  @Test
  fun `zona solo wifi exige su red`() {
    val soloWifi = zona.copy(latitud = null, longitud = null)
    assertEquals(ResultadoUbicacion.FUERA_DE_ZONA, ValidadorUbicacion.evaluar(soloWifi, null, lectura()))
  }

  @Test
  fun `distancia haversine`() {
    val d = ValidadorUbicacion.distanciaMetros(0.0, 0.0, 0.0, 1.0)
    assertEquals(111_195.0, d, 10.0)
  }
}
