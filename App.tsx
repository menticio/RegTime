import React, {useEffect, useState} from 'react';
import {Linking, Pressable, ScrollView, StatusBar, StyleSheet, Text, View} from 'react-native';
import {colores} from './src/components/ui';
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

const TABS = [
  {id: 'hoy', texto: 'Hoy'},
  {id: 'focus', texto: 'Foco'},
  {id: 'rutina', texto: 'Rutina'},
  {id: 'checkin', texto: 'Check-in'},
  {id: 'reto', texto: 'Inglés'},
  {id: 'metricas', texto: 'Métricas'},
  {id: 'apps', texto: 'Apps'},
  {id: 'zonas', texto: 'Zonas'},
  {id: 'perfil', texto: 'Perfil'},
  {id: 'permisos', texto: 'Permisos'},
] as const;

type TabId = (typeof TABS)[number]['id'];

/** Navegación por pestañas sin dependencias nativas extra (suficiente para el MVP). */
export default function App() {
  const [tab, setTab] = useState<TabId>('hoy');
  /** App que pidió el reto (regla 12); '' = práctica. */
  const [paqueteReto, setPaqueteReto] = useState('');
  const irA = (id: string) => setTab(id as TabId);

  // BlockActivity abre regtime://reto?app=<package> al pedir el reto de inglés.
  useEffect(() => {
    const abrir = (url: string | null | undefined) => {
      const enlace = parsearEnlace(url);
      if (enlace) {
        setPaqueteReto(enlace.paquete);
        setTab(enlace.tab);
      }
    };
    Linking.getInitialURL().then(abrir, () => undefined);
    const sub = Linking.addEventListener('url', e => abrir(e.url));
    return () => sub.remove();
  }, []);

  return (
    <View style={s.raiz}>
      <StatusBar barStyle="light-content" />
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
      <View style={s.barra}>
        <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={s.barraContenido}>
          {TABS.map(t => {
            const activa = tab === t.id;
            return (
              <Pressable
                key={t.id}
                accessibilityRole="tab"
                accessibilityState={{selected: activa}}
                onPress={() => {
                  if (t.id === 'reto') {
                    setPaqueteReto('');
                  }
                  setTab(t.id);
                }}
                style={[s.tab, activa && s.tabFondoActivo]}>
                <Text numberOfLines={1} style={[s.tabTexto, activa && s.tabActivo]}>
                  {t.texto}
                </Text>
              </Pressable>
            );
          })}
        </ScrollView>
      </View>
    </View>
  );
}

const s = StyleSheet.create({
  raiz: {flex: 1, backgroundColor: colores.fondo, paddingTop: 32},
  pantalla: {flex: 1},
  barra: {
    backgroundColor: colores.superficie,
    borderTopWidth: 1,
    borderTopColor: colores.borde,
    paddingTop: 8,
    paddingBottom: 14,
  },
  barraContenido: {paddingHorizontal: 10, gap: 4},
  // Las pestañas no caben a lo ancho en un teléfono: la barra se desplaza.
  tab: {alignItems: 'center', paddingVertical: 10, paddingHorizontal: 14, borderRadius: 12},
  tabFondoActivo: {backgroundColor: colores.acentoSuave},
  tabTexto: {color: colores.suave, fontSize: 13, fontWeight: '500'},
  tabActivo: {color: colores.acentoClaro, fontWeight: '700'},
});
