import React, {useCallback, useEffect, useState} from 'react';
import {Boton, Campo, Chip, Datos, Fila, MensajeError, MensajeOk, Pantalla, Seccion, Separador, Texto} from '../components/ui';
import GuardModule, {type EstadoSyncNativo, type MetricasNativo} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {formatoMinutos, porcentaje} from '../utils/metricas';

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
    <Pantalla
      titulo="Métricas"
      descripcion={
        m && m.diasCerrados > 0
          ? `Resumen de ${m.diasCerrados} ${m.diasCerrados === 1 ? 'día cerrado' : 'días cerrados'} en este rango.`
          : 'Cómo te ha ido en los últimos días.'
      }
      extra={
        <Fila>
          {RANGOS.map(r => (
            <Chip key={r} texto={`${r} días`} activo={dias === r} onPress={() => setDias(r)} />
          ))}
        </Fila>
      }
      alRefrescar={cargar}
    >
      <MensajeError mensaje={error} />
      <MensajeOk mensaje={ok} />

      {m && m.diasCerrados === 0 && (
        <Seccion titulo="Sin días cerrados">
          <Texto>Aún no hay días cerrados en este rango.</Texto>
          <Texto tono="suave">
            Cada día se resume al empezar el siguiente: rutina, check-in a tiempo, tareas verificadas, minutos de foco, retos de inglés,
            manipulaciones y, con el permiso de estadísticas de uso, minutos en apps de ocio.
          </Texto>
        </Seccion>
      )}

      {m && m.diasCerrados > 0 && (
        <>
          <Seccion titulo="Alto impacto">
            <Datos
              datos={[
                {
                  valor: porcentaje(m.rutinasCumplidas, m.diasCerrados),
                  etiqueta: `Rutina cumplida (${m.rutinasCumplidas}/${m.diasCerrados})`,
                },
                {
                  valor: porcentaje(m.tareasVerificadas, m.tareasTotales),
                  etiqueta: `Tareas verificadas (${m.tareasVerificadas}/${m.tareasTotales})`,
                },
                {
                  valor: formatoMinutos(m.minutosFoco),
                  etiqueta: 'Tiempo de foco',
                },
                {
                  valor: String(m.retosAprobados),
                  etiqueta: 'Retos de inglés aprobados',
                },
                {
                  valor: `${m.checkinsATiempo}/${m.diasCerrados}`,
                  etiqueta: 'Check-in a tiempo',
                },
                {
                  valor: String(m.diasModoEstricto),
                  etiqueta: 'Días en modo estricto',
                  tono: m.diasModoEstricto > 0 ? 'aviso' : 'normal',
                },
              ]}
            />
          </Seccion>
          <Seccion titulo="Ocio y control">
            <Datos
              datos={[
                {
                  valor: m.minutosEntretenimiento < 0 ? 'Sin dato' : formatoMinutos(m.minutosEntretenimiento),
                  etiqueta: 'En apps de ocio',
                },
                {
                  valor: `${m.diasLimpios}/${m.diasCerrados}`,
                  etiqueta: 'Días limpios',
                  tono: 'bien',
                },
                {
                  valor: String(m.strikes),
                  etiqueta: 'Strikes',
                  tono: m.strikes > 0 ? 'aviso' : 'normal',
                },
                {
                  valor: String(m.manipulaciones),
                  etiqueta: 'Manipulaciones',
                  tono: m.manipulaciones > 0 ? 'aviso' : 'normal',
                },
              ]}
            />
            {m.minutosEntretenimiento < 0 && (
              <>
                <Separador />
                <Texto tono="suave">Para ver los minutos de ocio, concede el acceso a estadísticas de uso en Permisos.</Texto>
              </>
            )}
          </Seccion>
          <Seccion titulo="Por día">
            {m.resumenes.map((r, i) => (
              <React.Fragment key={r.fechaLogica}>
                {i > 0 && <Separador />}
                <Texto tono={r.manipulaciones > 0 || r.strikes > 0 ? 'aviso' : 'normal'}>
                  {r.fechaLogica}
                  {r.modoEstricto ? ' · modo estricto' : ''}
                </Texto>
                <Texto tono="suave">
                  Rutina {r.rutinaOk ? '✓' : '✗'} · tareas {r.tareasVerificadas}/{r.tareasTotales} · foco {formatoMinutos(r.minutosFoco)} ·
                  retos {r.retosAprobados}
                  {r.minutosEntretenimiento >= 0 ? ` · ocio ${formatoMinutos(r.minutosEntretenimiento)}` : ''}
                  {r.strikes > 0 ? ` · strikes ${r.strikes}` : ''}
                </Texto>
              </React.Fragment>
            ))}
          </Seccion>
        </>
      )}

      <Seccion titulo="Respaldo en la nube">
        {sync && !sync.configurado && (
          <Texto tono="suave">
            Esta compilación no trae un proyecto de Supabase (supabase.url y supabase.anonKey en android/local.properties). Todo sigue
            funcionando sin conexión.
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
          <>
            <Texto>Cuenta: {sync.email}</Texto>
            <Texto tono={sync.pendientes > 0 ? 'aviso' : 'bien'}>Pendientes de subir: {sync.pendientes}</Texto>
            <Texto tono="suave">Último respaldo: {sync.ultimoExitoMs > 0 ? new Date(sync.ultimoExitoMs).toLocaleString() : 'nunca'}</Texto>
            {sync.ultimoError !== '' && <Texto tono="mal">Último error: {sync.ultimoError}</Texto>}
            <Boton titulo="Respaldar ahora" deshabilitado={ocupado} onPress={() => accion(GuardModule.forzarSync, 'Respaldo completo')} />
            <Boton
              titulo="Cerrar sesión"
              variante="secundario"
              deshabilitado={ocupado}
              onPress={() => accion(GuardModule.cerrarSesionNube, 'Sesión cerrada')}
            />
          </>
        )}
      </Seccion>
    </Pantalla>
  );
}
