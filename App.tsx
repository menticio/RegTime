import React, {useState} from 'react';
import {Pressable, StatusBar, StyleSheet, Text, View} from 'react-native';
import {colores} from './src/components/ui';
import CheckInNocturnoScreen from './src/screens/CheckInNocturnoScreen';
import ClasificarAppsScreen from './src/screens/ClasificarAppsScreen';
import FocusTimerScreen from './src/screens/FocusTimerScreen';
import HomeEstadoScreen from './src/screens/HomeEstadoScreen';
import OnboardingPermisosScreen from './src/screens/OnboardingPermisosScreen';
import PerfilScreen from './src/screens/PerfilScreen';
import RutinaMatutinaScreen from './src/screens/RutinaMatutinaScreen';
import ZonasScreen from './src/screens/ZonasScreen';

const TABS = [
  {id: 'hoy', texto: 'Hoy'},
  {id: 'focus', texto: 'Foco'},
  {id: 'rutina', texto: 'Rutina'},
  {id: 'checkin', texto: 'Check-in'},
  {id: 'apps', texto: 'Apps'},
  {id: 'zonas', texto: 'Zonas'},
  {id: 'perfil', texto: 'Perfil'},
  {id: 'permisos', texto: 'Permisos'},
] as const;

type TabId = (typeof TABS)[number]['id'];

/** Navegación por pestañas sin dependencias nativas extra (suficiente para el MVP). */
export default function App() {
  const [tab, setTab] = useState<TabId>('hoy');
  const irA = (id: string) => setTab(id as TabId);

  return (
    <View style={s.raiz}>
      <StatusBar barStyle="light-content" />
      <View style={s.pantalla}>
        {tab === 'hoy' && <HomeEstadoScreen irA={irA} />}
        {tab === 'focus' && <FocusTimerScreen />}
        {tab === 'rutina' && <RutinaMatutinaScreen />}
        {tab === 'checkin' && <CheckInNocturnoScreen />}
        {tab === 'apps' && <ClasificarAppsScreen />}
        {tab === 'zonas' && <ZonasScreen />}
        {tab === 'perfil' && <PerfilScreen />}
        {tab === 'permisos' && <OnboardingPermisosScreen />}
      </View>
      <View style={s.barra}>
        {TABS.map(t => (
          <Pressable key={t.id} accessibilityRole="tab" onPress={() => setTab(t.id)} style={s.tab}>
            <Text numberOfLines={1} style={[s.tabTexto, tab === t.id && s.tabActivo]}>
              {t.texto}
            </Text>
          </Pressable>
        ))}
      </View>
    </View>
  );
}

const s = StyleSheet.create({
  raiz: {flex: 1, backgroundColor: colores.fondo, paddingTop: 32},
  pantalla: {flex: 1},
  barra: {flexDirection: 'row', borderTopWidth: StyleSheet.hairlineWidth, borderTopColor: colores.borde, paddingBottom: 16},
  tab: {flex: 1, alignItems: 'center', paddingVertical: 12},
  tabTexto: {color: colores.suave, fontSize: 11},
  tabActivo: {color: colores.acento, fontWeight: '700'},
});
