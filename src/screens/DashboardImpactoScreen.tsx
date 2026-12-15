import React, {useCallback, useEffect, useState} from 'react';
import {ScrollView} from 'react-native';
import {Boton, Campo, Chip, Fila, MensajeError, Seccion, Tarjeta, Texto, Titulo} from '../components/ui';
import GuardModule, {type EstadoSyncNativo, type MetricasNativo} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {formatoMinutos, porcentaje} from '../utils/metricas';
import {estilosPantalla} from './estilos';

const RANGOS = [7, 30, 90];

/** CU-10: métricas de la base local (nunca de la nube) y estado del respaldo (ADR-004). */
export default function DashboardImpactoScreen() {
  const [dias, setDias] = useState(7);
  const [m, setM] = useState<MetricasNativo | null>(null);
  const [sync, setSync] = useState<EstadoSyncNativo | null>(null);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [ocupado, setOcupado] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState<string | null>(null);

  const cargar = useCallback(async () => {
    try {
      const [metricas, estado] = await Promise.all([GuardModule.getMetricas(dias), GuardModule.getEstadoSync()]);
      setM(metricas);
      setSync(estado);
    } catch (e) {
      setError(mensajeDeError(e));
    }
  }, [dias]);

  useEffect(() => {
    cargar();
  }, [cargar]);

  const accion = async (fn: () => Promise<EstadoSyncNativo | void>, mensaje: string) => {
    setOcupado(true);
    try {
      const estado = await fn();
      if (estado) {
        setSync(estado);
      }
      setError(null);
      setOk(mensaje);
      await cargar();
    } catch (e) {
      setOk(null);
      setError(mensajeDeError(e));
      GuardModule.getEstadoSync().then(setSync, () => undefined);
    } finally {
      setOcupado(false);
    }
  };

  return (
    <ScrollView contentContainerStyle={estilosPantalla.contenido} keyboardShouldPersistTaps="handled">
      <Titulo>Métricas</Titulo>
      <Fila>
        {RANGOS.map(r => (
          <Chip key={r} texto={`${r} días`} activo={dias === r} onPress={() => setDias(r)} />
        ))}
      </Fila>
      <MensajeError mensaje={error} />
      {ok && <Texto tono="bien">{ok}</Texto>}

      {m && m.diasCerrados === 0 && (
        <Tarjeta>
          <Texto>Aún no hay días cerrados en este rango.</Texto>
          <Texto tono="suave">
            Cada día lógico se resume al empezar el siguiente: rutina, check-in a tiempo, tareas verificadas, minutos de foco,
            retos de inglés, manipulaciones y, con el permiso de estadísticas de uso, minutos en apps de ocio.
          </Texto>
        </Tarjeta>
      )}

      {m && m.diasCerrados > 0 && (
        <>
          <Seccion titulo={`Alto impacto (${m.diasCerrados} día(s) cerrados)`}>
            <Tarjeta>
              <Texto>
                Rutina cumplida: {m.rutinasCumplidas}/{m.diasCerrados} ({porcentaje(m.rutinasCumplidas, m.diasCerrados)})
              </Texto>
              <Texto>
                Tareas verificadas: {m.tareasVerificadas}/{m.tareasTotales} ({porcentaje(m.tareasVerificadas, m.tareasTotales)})
              </Texto>
              <Texto>Foco: {formatoMinutos(m.minutosFoco)}</Texto>
              <Texto>Retos de inglés aprobados: {m.retosAprobados}</Texto>
              <Texto>
                Check-in a tiempo: {m.checkinsATiempo}/{m.diasCerrados} · Días en modo estricto: {m.diasModoEstricto}
              </Texto>
            </Tarjeta>
          </Seccion>
          <Seccion titulo="Ocio y control">
            <Tarjeta>
              <Texto>Apps de ocio: {formatoMinutos(m.minutosEntretenimiento)}</Texto>
              {m.minutosEntretenimiento < 0 && (
                <Texto tono="suave">Sin dato: concede el acceso a estadísticas de uso en Permisos.</Texto>
              )}
              <Texto tono={m.strikes > 0 ? 'aviso' : 'normal'}>Strikes: {m.strikes}</Texto>
              <Texto tono={m.manipulaciones > 0 ? 'aviso' : 'normal'}>Manipulaciones: {m.manipulaciones}</Texto>
              <Texto>
                Días limpios: {m.diasLimpios}/{m.diasCerrados}
              </Texto>
            </Tarjeta>
          </Seccion>
          <Seccion titulo="Por día">
            {m.resumenes.map(r => (
              <Texto key={r.fechaLogica} tono={r.manipulaciones > 0 || r.strikes > 0 ? 'aviso' : 'suave'}>
                {r.fechaLogica} · rutina {r.rutinaOk ? '✓' : '✗'} · tareas {r.tareasVerificadas}/{r.tareasTotales} · foco{' '}
                {formatoMinutos(r.minutosFoco)} · retos {r.retosAprobados}
                {r.minutosEntretenimiento >= 0 ? ` · ocio ${formatoMinutos(r.minutosEntretenimiento)}` : ''}
                {r.strikes > 0 ? ` · strikes ${r.strikes}` : ''}
                {r.modoEstricto ? ' · estricto' : ''}
              </Texto>
            ))}
          </Seccion>
        </>
      )}

      <Seccion titulo="Respaldo en la nube">
        {sync && !sync.configurado && (
          <Texto tono="suave">
            Esta compilación no trae un proyecto de Supabase (supabase.url y supabase.anonKey en android/local.properties).
            Todo sigue funcionando sin conexión.
          </Texto>
        )}
        {sync && sync.configurado && sync.email === '' && (
          <>
            <Texto tono="suave">Inicia sesión con el usuario de tu proyecto de Supabase. La contraseña no se guarda.</Texto>
            <Campo etiqueta="Correo" value={email} onChangeText={setEmail} autoCapitalize="none" keyboardType="email-address" />
            <Campo etiqueta="Contraseña" value={password} onChangeText={setPassword} secureTextEntry autoCapitalize="none" />
            <Boton
              titulo="Iniciar sesión"
              deshabilitado={ocupado}
              onPress={() =>
                accion(async () => {
                  const estado = await GuardModule.iniciarSesionNube(email, password);
                  setPassword('');
                  return estado;
                }, 'Sesión iniciada')
              }
            />
          </>
        )}
        {sync && sync.configurado && sync.email !== '' && (
          <Tarjeta>
            <Texto>Cuenta: {sync.email}</Texto>
            <Texto tono={sync.pendientes > 0 ? 'aviso' : 'bien'}>Pendientes de subir: {sync.pendientes}</Texto>
            <Texto tono="suave">
              Último respaldo: {sync.ultimoExitoMs > 0 ? new Date(sync.ultimoExitoMs).toLocaleString() : 'nunca'}
            </Texto>
            {sync.ultimoError !== '' && <Texto tono="mal">Último error: {sync.ultimoError}</Texto>}
            <Boton titulo="Respaldar ahora" deshabilitado={ocupado} onPress={() => accion(GuardModule.forzarSync, 'Respaldo completo')} />
            <Boton
              titulo="Cerrar sesión"
              variante="secundario"
              deshabilitado={ocupado}
              onPress={() => accion(GuardModule.cerrarSesionNube, 'Sesión cerrada')}
            />
          </Tarjeta>
        )}
      </Seccion>
    </ScrollView>
  );
}
