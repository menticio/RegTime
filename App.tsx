import React, {useCallback, useEffect, useState} from 'react';
import {BackHandler, Linking, StatusBar, StyleSheet, View} from 'react-native';
import {BarraSuperior, MenuLateral, type GrupoMenu} from './src/components/Navegacion';
import {colores} from './src/components/ui';
import {useEstadoDia} from './src/native/useEstadoDia';
import {parsearEnlace} from './src/navigation/enlaces';
import CheckInNocturnoScreen from './src/screens/CheckInNocturnoScreen';
import DashboardImpactoScreen from './src/screens/DashboardImpactoScreen';
import ClasificarAppsScreen from './src/screens/ClasificarAppsScreen';
import FocusTimerScreen from './src/screens/FocusTimerScreen';
import HomeEstadoScreen from './src/screens/HomeEstadoScreen';
import OnboardingPermisosScreen from './src/screens/OnboardingPermisosScreen';
import PerfilScreen from './src/screens/PerfilScreen';
import RetoInglesScreen from './src/screens/RetoInglesScreen';
import RutinaMatutinaScreen from './src/screens/RutinaMatutinaScreen';
import ZonasScreen from './src/screens/ZonasScreen';

/** Menú lateral agrupado por intención. Perfil no está aquí: se abre desde el botón de perfil. */
const GRUPOS: readonly GrupoMenu[] = [
  {
    titulo: 'Tu día',
    items: [
      {id: 'hoy', texto: 'Hoy', descripcion: 'Estado del ocio y tareas'},
      {id: 'focus', texto: 'Foco', descripcion: 'Sesiones de Focus Timer'},
      {id: 'rutina', texto: 'Rutina', descripcion: 'Pasos de la mañana'},
      {id: 'checkin', texto: 'Check-in', descripcion: 'Lista para mañana'},
    ],
  },
  {
    titulo: 'Progreso',
    items: [
      {
        id: 'reto',
        texto: 'Inglés',
        descripcion: 'Retos y repaso de vocabulario',
      },
      {
        id: 'metricas',
        texto: 'Métricas',
        descripcion: 'Resumen de 7, 30 y 90 días',
      },
    ],
  },
  {
    titulo: 'Configuración',
    items: [
      {
        id: 'apps',
        texto: 'Apps',
        descripcion: 'Ocio, trabajo y riesgo visual',
      },
      {
        id: 'zonas',
        texto: 'Zonas',
        descripcion: 'Casa, empresa y redes Wi-Fi',
      },
      {
        id: 'permisos',
        texto: 'Permisos',
        descripcion: 'Accesos y diagnóstico',
      },
    ],
  },
];

type TabId = 'hoy' | 'focus' | 'rutina' | 'checkin' | 'reto' | 'metricas' | 'apps' | 'zonas' | 'permisos' | 'perfil';

/** Navegación sin dependencias nativas extra: barra superior, menú lateral y Perfil desde el avatar. */
export default function App() {
  const [tab, setTab] = useState<TabId>('hoy');
  /** Pantalla a la que vuelve «atrás» desde Perfil. */
  const [previa, setPrevia] = useState<TabId>('hoy');
  const [menuAbierto, setMenuAbierto] = useState(false);
  /** App que pidió el reto (regla 12); '' = práctica. */
  const [paqueteReto, setPaqueteReto] = useState('');
  const {estado, refrescar} = useEstadoDia();
  const perfilNombre = estado?.perfilNombre ?? 'General';

  const irA = useCallback((id: string) => {
    if (id === 'reto') {
      setPaqueteReto('');
    }
    setTab(id as TabId);
    setMenuAbierto(false);
  }, []);

  const abrirPerfil = useCallback(() => {
    setMenuAbierto(false);
    setTab(actual => {
      if (actual !== 'perfil') {
        setPrevia(actual);
      }
      return 'perfil';
    });
  }, []);

  const volver = useCallback(() => {
    setTab(previa);
    refrescar(); // El nombre del perfil pudo cambiar.
  }, [previa, refrescar]);

  // BlockActivity abre regtime://reto?app=<package> al pedir el reto de inglés.
  useEffect(() => {
    const abrir = (url: string | null | undefined) => {
      const enlace = parsearEnlace(url);
      if (enlace) {
        setPaqueteReto(enlace.paquete);
        setTab(enlace.tab);
        setMenuAbierto(false);
      }
    };
    Linking.getInitialURL().then(abrir, () => undefined);
    const sub = Linking.addEventListener('url', e => abrir(e.url));
    return () => sub.remove();
  }, []);

  // Atrás de Android: cierra el menú, sale de Perfil o vuelve a Hoy antes de salir de la app.
  useEffect(() => {
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      if (menuAbierto) {
        setMenuAbierto(false);
        return true;
      }
      if (tab === 'perfil') {
        volver();
        return true;
      }
      if (tab !== 'hoy') {
        setTab('hoy');
        return true;
      }
      return false;
    });
    return () => sub.remove();
  }, [menuAbierto, tab, volver]);

  return (
    <View style={s.raiz}>
      <StatusBar barStyle="light-content" />
      <BarraSuperior
        perfilNombre={perfilNombre}
        enPerfil={tab === 'perfil'}
        onMenu={() => setMenuAbierto(true)}
        onPerfil={abrirPerfil}
        onVolver={volver}
      />
      <View style={s.pantalla}>
        {tab === 'hoy' && <HomeEstadoScreen irA={irA} />}
        {tab === 'focus' && <FocusTimerScreen />}
        {tab === 'rutina' && <RutinaMatutinaScreen />}
        {tab === 'checkin' && <CheckInNocturnoScreen />}
        {tab === 'reto' && <RetoInglesScreen key={paqueteReto} paquete={paqueteReto} />}
        {tab === 'metricas' && <DashboardImpactoScreen />}
        {tab === 'apps' && <ClasificarAppsScreen />}
        {tab === 'zonas' && <ZonasScreen />}
        {tab === 'perfil' && <PerfilScreen />}
        {tab === 'permisos' && <OnboardingPermisosScreen />}
      </View>
      <MenuLateral
        abierto={menuAbierto}
        grupos={GRUPOS}
        activo={tab}
        perfilNombre={perfilNombre}
        onElegir={irA}
        onPerfil={abrirPerfil}
        onCerrar={() => setMenuAbierto(false)}
      />
    </View>
  );
}

const s = StyleSheet.create({
  // La app dibuja detrás de la barra de estado (edge-to-edge): se reserva su alto.
  raiz: {
    flex: 1,
    backgroundColor: colores.fondo,
    paddingTop: StatusBar.currentHeight ?? 32,
  },
  pantalla: {flex: 1, overflow: 'hidden'},
});
