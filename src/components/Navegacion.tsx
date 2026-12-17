import React, {useEffect, useRef, useState} from 'react';
import {AccessibilityInfo, Animated, Pressable, ScrollView, StatusBar, StyleSheet, Text, useWindowDimensions, View} from 'react-native';
import {colores} from './ui';

export type ItemMenu = {id: string; texto: string; descripcion: string};
export type GrupoMenu = {titulo: string; items: readonly ItemMenu[]};

/** Inicial del perfil horario activo para el botón de perfil («General» → «G»). */
function inicial(nombre: string): string {
  return (nombre.trim()[0] ?? '·').toUpperCase();
}

/** Botón redondo con la inicial del perfil: abre la configuración del perfil. */
export function BotonPerfil({nombre, onPress, grande}: {nombre: string; onPress: () => void; grande?: boolean}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`Perfil ${nombre}: configurar`}
      onPress={onPress}
      hitSlop={8}
      style={({pressed}) => [n.avatar, grande && n.avatarGrande, pressed && n.presionado]}
    >
      <Text style={[n.avatarTexto, grande && n.avatarTextoGrande]}>{inicial(nombre)}</Text>
    </Pressable>
  );
}

/**
 * Barra superior fija de toda la app. A la izquierda el menú (o «volver» en Perfil), al centro la
 * marca y a la derecha el perfil.
 */
export function BarraSuperior({
  perfilNombre,
  enPerfil,
  onMenu,
  onPerfil,
  onVolver,
}: {
  perfilNombre: string;
  enPerfil: boolean;
  onMenu: () => void;
  onPerfil: () => void;
  onVolver: () => void;
}) {
  return (
    <View style={n.barra}>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel={enPerfil ? 'Volver' : 'Abrir menú'}
        onPress={enPerfil ? onVolver : onMenu}
        hitSlop={8}
        style={({pressed}) => [n.botonIcono, pressed && n.presionado]}
      >
        {enPerfil ? (
          <View style={n.flecha} />
        ) : (
          <View style={n.hamburguesa}>
            <View style={n.linea} />
            <View style={[n.linea, n.lineaCorta]} />
            <View style={n.linea} />
          </View>
        )}
      </Pressable>
      <View style={n.marca}>
        <View style={n.logo}>
          <Text style={n.logoTexto}>R</Text>
        </View>
        <Text style={n.marcaTexto}>RegTime</Text>
      </View>
      <BotonPerfil nombre={perfilNombre} onPress={onPerfil} />
    </View>
  );
}

/** Menú lateral: entra desde la izquierda sobre un velo; tocar el velo o elegir una opción lo cierra. */
export function MenuLateral({
  abierto,
  grupos,
  activo,
  perfilNombre,
  onElegir,
  onPerfil,
  onCerrar,
}: {
  abierto: boolean;
  grupos: readonly GrupoMenu[];
  activo: string;
  perfilNombre: string;
  onElegir: (id: string) => void;
  onPerfil: () => void;
  onCerrar: () => void;
}) {
  const {width} = useWindowDimensions();
  const ancho = Math.min(width * 0.82, 340);
  const avance = useRef(new Animated.Value(0)).current;
  const [visible, setVisible] = useState(abierto);
  const [sinMovimiento, setSinMovimiento] = useState(false);

  useEffect(() => {
    AccessibilityInfo.isReduceMotionEnabled().then(setSinMovimiento, () => undefined);
  }, []);

  useEffect(() => {
    if (abierto) {
      setVisible(true);
    }
    Animated.timing(avance, {
      toValue: abierto ? 1 : 0,
      duration: sinMovimiento ? 0 : abierto ? 240 : 180,
      useNativeDriver: true,
    }).start(({finished}) => {
      if (finished && !abierto) {
        setVisible(false);
      }
    });
  }, [abierto, avance, sinMovimiento]);

  if (!visible) {
    return null;
  }

  const desplazamiento = avance.interpolate({
    inputRange: [0, 1],
    outputRange: [-ancho, 0],
  });

  return (
    <View style={StyleSheet.absoluteFill} accessibilityViewIsModal>
      <Animated.View style={[StyleSheet.absoluteFill, n.velo, {opacity: avance}]}>
        <Pressable style={StyleSheet.absoluteFill} onPress={onCerrar} accessibilityLabel="Cerrar menú" />
      </Animated.View>
      <Animated.View
        style={[
          n.panel,
          {
            width: ancho,
            paddingTop: (StatusBar.currentHeight ?? 32) + 16,
            transform: [{translateX: desplazamiento}],
          },
        ]}
      >
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Configurar perfil ${perfilNombre}`}
          onPress={onPerfil}
          style={({pressed}) => [n.cabecera, activo === 'perfil' && n.cabeceraActiva, pressed && n.presionado]}
        >
          <BotonPerfil nombre={perfilNombre} onPress={onPerfil} grande />
          <View style={n.cabeceraTexto}>
            <Text style={n.cabeceraNombre} numberOfLines={1}>
              Perfil {perfilNombre}
            </Text>
            <Text style={n.cabeceraAyuda}>Horario, reglas y retos</Text>
          </View>
        </Pressable>

        {/* La lista desplaza por dentro: en pantallas bajas no tapa el pie. */}
        <ScrollView style={n.lista} contentContainerStyle={n.grupos}>
          {grupos.map(g => (
            <View key={g.titulo} style={n.grupo}>
              <Text style={n.grupoTitulo}>{g.titulo}</Text>
              {g.items.map(item => {
                const sel = item.id === activo;
                return (
                  <Pressable
                    key={item.id}
                    accessibilityRole="menuitem"
                    accessibilityState={{selected: sel}}
                    onPress={() => onElegir(item.id)}
                    android_ripple={{color: '#2E2148'}}
                    style={[n.item, sel && n.itemActivo]}
                  >
                    <View style={[n.marcador, sel && n.marcadorActivo]} />
                    <View style={n.itemTextos}>
                      <Text style={[n.itemTexto, sel && n.itemTextoActivo]}>{item.texto}</Text>
                      <Text style={n.itemDescripcion} numberOfLines={1}>
                        {item.descripcion}
                      </Text>
                    </View>
                  </Pressable>
                );
              })}
            </View>
          ))}
        </ScrollView>

        <View style={n.pie}>
          <Text style={n.pieTexto}>RegTime 1.0</Text>
        </View>
      </Animated.View>
    </View>
  );
}

const n = StyleSheet.create({
  barra: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 12,
    paddingVertical: 10,
    backgroundColor: colores.fondo,
    borderBottomWidth: 1,
    borderBottomColor: colores.borde,
  },
  botonIcono: {
    width: 42,
    height: 42,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: colores.superficie,
    borderWidth: 1,
    borderColor: colores.borde,
  },
  presionado: {opacity: 0.8},
  hamburguesa: {width: 18, gap: 4},
  linea: {height: 2, borderRadius: 1, backgroundColor: colores.texto},
  lineaCorta: {width: 12},
  // Chevron «‹» dibujado con dos bordes de un cuadrado girado.
  flecha: {
    width: 11,
    height: 11,
    borderLeftWidth: 2,
    borderBottomWidth: 2,
    borderColor: colores.texto,
    transform: [{rotate: '45deg'}],
    marginLeft: 4,
  },
  marca: {flexDirection: 'row', alignItems: 'center', gap: 8},
  logo: {
    width: 26,
    height: 26,
    borderRadius: 8,
    backgroundColor: colores.acentoFuerte,
    alignItems: 'center',
    justifyContent: 'center',
  },
  logoTexto: {color: '#FFFFFF', fontSize: 15, fontWeight: '800'},
  marcaTexto: {
    color: colores.texto,
    fontSize: 18,
    fontWeight: '800',
    letterSpacing: -0.3,
  },
  avatar: {
    width: 42,
    height: 42,
    borderRadius: 21,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: colores.acentoSuave,
    borderWidth: 1.5,
    borderColor: colores.acento,
  },
  avatarGrande: {width: 52, height: 52, borderRadius: 26},
  avatarTexto: {color: colores.acentoClaro, fontSize: 17, fontWeight: '800'},
  avatarTextoGrande: {fontSize: 21},
  velo: {backgroundColor: 'rgba(0, 0, 0, 0.7)'},
  panel: {
    position: 'absolute',
    top: 0,
    bottom: 0,
    left: 0,
    backgroundColor: colores.superficie,
    borderRightWidth: 1,
    borderRightColor: colores.borde,
  },
  cabecera: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 14,
    marginHorizontal: 12,
    padding: 14,
    borderRadius: 18,
    backgroundColor: colores.superficieAlta,
    borderWidth: 1,
    borderColor: colores.borde,
  },
  cabeceraActiva: {borderColor: colores.acento},
  cabeceraTexto: {flex: 1},
  cabeceraNombre: {color: colores.texto, fontSize: 17, fontWeight: '700'},
  cabeceraAyuda: {color: colores.suave, fontSize: 13, marginTop: 2},
  lista: {flex: 1},
  grupos: {paddingHorizontal: 12, paddingTop: 8, paddingBottom: 12},
  grupo: {marginTop: 16},
  grupoTitulo: {
    color: colores.suave,
    fontSize: 13,
    fontWeight: '600',
    marginLeft: 12,
    marginBottom: 6,
  },
  item: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingVertical: 10,
    paddingHorizontal: 12,
    borderRadius: 14,
    overflow: 'hidden',
  },
  itemActivo: {backgroundColor: colores.acentoSuave},
  marcador: {
    width: 4,
    height: 22,
    borderRadius: 2,
    marginRight: 12,
    backgroundColor: 'transparent',
  },
  marcadorActivo: {backgroundColor: colores.acento},
  itemTextos: {flex: 1},
  itemTexto: {color: colores.texto, fontSize: 16, fontWeight: '600'},
  itemTextoActivo: {color: colores.acentoClaro, fontWeight: '700'},
  itemDescripcion: {color: colores.suave, fontSize: 12, marginTop: 1},
  pie: {
    paddingHorizontal: 24,
    paddingTop: 14,
    paddingBottom: 28,
    borderTopWidth: 1,
    borderTopColor: colores.borde,
  },
  pieTexto: {color: colores.suave, fontSize: 12},
});
