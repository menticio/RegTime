import React, {createContext, useContext, useState} from 'react';
import {Pressable, RefreshControl, ScrollView, StyleSheet, Switch, Text, TextInput, View, type TextInputProps} from 'react-native';

/**
 * Paleta negro + morado. El fondo es negro puro (pantallas AMOLED: se apaga el píxel) y las
 * superficies suben en capas de violeta oscuro; el morado se reserva para lo accionable y lo activo.
 */
export const colores = {
  fondo: '#000000',
  superficie: '#120D1C',
  superficieAlta: '#1C1529',
  hundido: '#0A0711',
  borde: '#2A2140',
  texto: '#F2EDFB',
  suave: '#9A90B2',
  acento: '#9B6BFF',
  acentoFuerte: '#7C4DFF',
  acentoSuave: '#24183F',
  acentoClaro: '#D9C8FF',
  bien: '#5FE3A1',
  mal: '#FF6E8E',
  aviso: '#FFC46B',
  /** Alias del nombre anterior: algunas pantallas aún lo usan. */
  tarjeta: '#120D1C',
};

/** Dentro de un panel de Seccion las tarjetas se dibujan hundidas, no como otra tarjeta encima. */
const DentroDePanel = createContext(false);

/**
 * Estructura común de cada pantalla: encabezado (título, descripción y filtros), contenido y un pie
 * fijo con las acciones principales. `lista`: el contenido es una FlatList que desplaza por dentro.
 */
export function Pantalla({
  titulo,
  descripcion,
  extra,
  pie,
  lista,
  alRefrescar,
  children,
}: {
  titulo: string;
  descripcion?: React.ReactNode;
  extra?: React.ReactNode;
  pie?: React.ReactNode;
  lista?: boolean;
  alRefrescar?: () => Promise<unknown> | void;
  children: React.ReactNode;
}) {
  const [refrescando, setRefrescando] = useState(false);
  const refrescar = alRefrescar
    ? async () => {
        setRefrescando(true);
        try {
          await alRefrescar();
        } finally {
          setRefrescando(false);
        }
      }
    : undefined;

  const encabezado = (
    <View style={s.encabezado}>
      <Text style={s.titulo} accessibilityRole="header">
        {titulo}
      </Text>
      {descripcion ? <Text style={s.descripcion}>{descripcion}</Text> : null}
      {extra ? <View style={s.encabezadoExtra}>{extra}</View> : null}
    </View>
  );

  return (
    <View style={s.pantalla}>
      {lista ? (
        <View style={s.contenidoLista}>
          {encabezado}
          {children}
        </View>
      ) : (
        <ScrollView
          contentContainerStyle={s.contenido}
          keyboardShouldPersistTaps="handled"
          refreshControl={
            refrescar ? (
              <RefreshControl
                refreshing={refrescando}
                onRefresh={refrescar}
                colors={[colores.acento]}
                progressBackgroundColor={colores.superficieAlta}
              />
            ) : undefined
          }
        >
          {encabezado}
          {children}
        </ScrollView>
      )}
      {pie ? (
        <View style={s.pie}>
          {React.Children.toArray(pie).map((hijo, i) => (
            <View key={i} style={s.pieCelda}>
              {hijo}
            </View>
          ))}
        </View>
      ) : null}
    </View>
  );
}

/** Título suelto dentro del contenido (p. ej. una cifra grande en una tarjeta). */
export function Titulo({children}: {children: React.ReactNode}) {
  return <Text style={s.tituloContenido}>{children}</Text>;
}

/** «Rutina (2/5)» → título «Rutina» con el contador «2/5» en una pastilla a la derecha. */
const CONTADOR = /^(.*?)\s*\((\d+)\/(\d+)\)$/;

/** Bloque con título y un panel que agrupa todo su contenido: nada queda suelto sobre el fondo. */
export function Seccion({titulo, children}: {titulo: string; children: React.ReactNode}) {
  const m = CONTADOR.exec(titulo);
  const completo = m !== null && Number(m[3]) > 0 && m[2] === m[3];
  return (
    <View style={s.seccion}>
      {titulo !== '' && (
        <View style={s.seccionCabecera}>
          <Text style={s.seccionTitulo} accessibilityRole="header">
            {m ? m[1] : titulo}
          </Text>
          {m && (
            <View style={[s.contador, completo && s.contadorCompleto]}>
              <Text style={[s.contadorTexto, completo && s.contadorTextoCompleto]}>
                {m[2]}/{m[3]}
              </Text>
            </View>
          )}
        </View>
      )}
      <View style={s.panel}>
        <DentroDePanel.Provider value={true}>{children}</DentroDePanel.Provider>
      </View>
    </View>
  );
}

/** `destacada`: la tarjeta protagonista de la pantalla (borde y halo morados). Úsala una vez. */
export function Tarjeta({children, destacada}: {children: React.ReactNode; destacada?: boolean}) {
  const dentro = useContext(DentroDePanel);
  return (
    <View style={[s.tarjeta, dentro && s.tarjetaInterna, destacada && s.tarjetaDestacada]}>
      <DentroDePanel.Provider value={false}>{children}</DentroDePanel.Provider>
    </View>
  );
}

export function Texto({
  children,
  tono = 'normal',
  grande,
}: {
  children: React.ReactNode;
  tono?: 'normal' | 'suave' | 'bien' | 'mal' | 'aviso' | 'acento';
  grande?: boolean;
}) {
  const color = {
    normal: colores.texto,
    suave: colores.suave,
    bien: colores.bien,
    mal: colores.mal,
    aviso: colores.aviso,
    acento: colores.acentoClaro,
  }[tono];
  return <Text style={[s.texto, grande && s.textoGrande, {color}]}>{children}</Text>;
}

/** Dato corto no accionable (fecha, franja, perfil…). */
export function Etiqueta({texto, tono = 'normal'}: {texto: string; tono?: 'normal' | 'aviso'}) {
  return (
    <View style={[s.etiqueta, tono === 'aviso' && s.etiquetaAviso]}>
      <Text style={[s.etiquetaTexto, tono === 'aviso' && {color: colores.aviso}]}>{texto}</Text>
    </View>
  );
}

export function Boton({
  titulo,
  onPress,
  deshabilitado,
  variante = 'primario',
}: {
  titulo: string;
  onPress: () => void;
  deshabilitado?: boolean;
  variante?: 'primario' | 'secundario';
}) {
  const secundario = variante === 'secundario';
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{disabled: !!deshabilitado}}
      disabled={deshabilitado}
      onPress={onPress}
      android_ripple={{
        color: secundario ? '#3A2B5C' : '#9F7BFF',
        borderless: false,
      }}
      style={({pressed}) => [s.boton, secundario && s.botonSecundario, pressed && s.presionado, deshabilitado && s.deshabilitado]}
    >
      <Text style={[s.botonTexto, secundario && s.botonTextoSecundario]}>{titulo}</Text>
    </Pressable>
  );
}

export function Chip({texto, activo, onPress}: {texto: string; activo: boolean; onPress: () => void}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{selected: activo}}
      onPress={onPress}
      style={({pressed}) => [s.chip, activo && s.chipActivo, pressed && s.presionado]}
    >
      <Text style={[s.chipTexto, activo && s.chipTextoActivo]}>{texto}</Text>
    </Pressable>
  );
}

export function Campo({etiqueta, onFocus, onBlur, style, ...props}: TextInputProps & {etiqueta: string}) {
  const [enfocado, setEnfocado] = useState(false);
  return (
    <View style={s.campo}>
      <Text style={[s.campoEtiqueta, enfocado && {color: colores.acentoClaro}]}>{etiqueta}</Text>
      <TextInput
        placeholderTextColor={colores.suave}
        selectionColor={colores.acento}
        cursorColor={colores.acento}
        onFocus={e => {
          setEnfocado(true);
          onFocus?.(e);
        }}
        onBlur={e => {
          setEnfocado(false);
          onBlur?.(e);
        }}
        style={[s.input, enfocado && s.inputEnfocado, style]}
        {...props}
      />
    </View>
  );
}

/** Switch con la paleta: riel morado y pulgar claro al activarse. */
export function Interruptor({value, onValueChange}: {value: boolean; onValueChange: (v: boolean) => void}) {
  return (
    <Switch
      value={value}
      onValueChange={onValueChange}
      trackColor={{false: colores.borde, true: colores.acentoFuerte}}
      thumbColor={value ? colores.acentoClaro : colores.suave}
    />
  );
}

/** Fila «texto — interruptor» de un ajuste on/off. */
export function Ajuste({texto, value, onValueChange}: {texto: string; value: boolean; onValueChange: (v: boolean) => void}) {
  return (
    <View style={s.ajuste}>
      <Text style={s.ajusteTexto}>{texto}</Text>
      <Interruptor value={value} onValueChange={onValueChange} />
    </View>
  );
}

/** Cifra con su etiqueta para cuadrículas de métricas. */
export type DatoMetrica = {
  valor: string;
  etiqueta: string;
  tono?: 'normal' | 'bien' | 'mal' | 'aviso';
};

/** Cuadrícula de dos columnas de cifras (métricas). */
export function Datos({datos}: {datos: DatoMetrica[]}) {
  return (
    <View style={s.datos}>
      {datos.map(d => (
        <View key={d.etiqueta} style={s.dato}>
          <Text
            style={[
              s.datoValor,
              d.tono === 'bien' && {color: colores.bien},
              d.tono === 'mal' && {color: colores.mal},
              d.tono === 'aviso' && {color: colores.aviso},
            ]}
          >
            {d.valor}
          </Text>
          <Text style={s.datoEtiqueta}>{d.etiqueta}</Text>
        </View>
      ))}
    </View>
  );
}

/** Línea divisoria entre bloques de una tarjeta o panel. */
export function Separador() {
  return <View style={s.separador} />;
}

export function Fila({children}: {children: React.ReactNode}) {
  return <View style={s.fila}>{children}</View>;
}

export function MensajeError({mensaje}: {mensaje: string | null}) {
  return mensaje ? (
    <View style={[s.mensaje, s.mensajeError]} accessibilityRole="alert">
      <Text style={[s.mensajeTexto, {color: colores.mal}]}>{mensaje}</Text>
    </View>
  ) : null;
}

/** Confirmación de una acción («Perfil guardado», «Lista registrada»…). */
export function MensajeOk({mensaje}: {mensaje: string | null | false | undefined}) {
  return mensaje ? (
    <View style={[s.mensaje, s.mensajeOk]} accessibilityLiveRegion="polite">
      <Text style={[s.mensajeTexto, {color: colores.bien}]}>{mensaje}</Text>
    </View>
  ) : null;
}

/** Advertencia no bloqueante dentro del contenido. */
export function MensajeAviso({mensaje}: {mensaje: string | null | false | undefined}) {
  return mensaje ? (
    <View style={[s.mensaje, s.mensajeAviso]}>
      <Text style={[s.mensajeTexto, {color: colores.aviso}]}>{mensaje}</Text>
    </View>
  ) : null;
}

const s = StyleSheet.create({
  pantalla: {flex: 1},
  contenido: {paddingHorizontal: 20, paddingBottom: 40},
  contenidoLista: {flex: 1, paddingHorizontal: 20},
  encabezado: {paddingTop: 20, paddingBottom: 8},
  titulo: {
    color: colores.texto,
    fontSize: 30,
    lineHeight: 36,
    fontWeight: '800',
    letterSpacing: -0.6,
  },
  descripcion: {
    color: colores.suave,
    fontSize: 15,
    lineHeight: 22,
    marginTop: 6,
    maxWidth: 560,
  },
  encabezadoExtra: {marginTop: 6},
  pie: {
    flexDirection: 'row',
    gap: 10,
    paddingHorizontal: 16,
    paddingTop: 7,
    paddingBottom: 9,
    backgroundColor: colores.superficie,
    borderTopWidth: 1,
    borderTopColor: colores.borde,
  },
  pieCelda: {flex: 1},
  tituloContenido: {
    color: colores.texto,
    fontSize: 32,
    lineHeight: 38,
    fontWeight: '800',
    letterSpacing: -0.6,
    marginVertical: 4,
  },
  seccion: {marginTop: 24},
  seccionCabecera: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 10,
  },
  seccionTitulo: {
    color: colores.texto,
    fontSize: 18,
    fontWeight: '700',
    letterSpacing: -0.2,
    flexShrink: 1,
  },
  contador: {
    backgroundColor: colores.acentoSuave,
    borderRadius: 999,
    paddingHorizontal: 10,
    paddingVertical: 3,
    marginLeft: 8,
  },
  contadorCompleto: {backgroundColor: 'rgba(95, 227, 161, 0.14)'},
  contadorTexto: {
    color: colores.acentoClaro,
    fontSize: 13,
    fontWeight: '700',
    fontVariant: ['tabular-nums'],
  },
  contadorTextoCompleto: {color: colores.bien},
  panel: {
    backgroundColor: colores.superficie,
    borderRadius: 20,
    borderWidth: 1,
    borderColor: colores.borde,
    padding: 16,
  },
  tarjeta: {
    backgroundColor: colores.superficie,
    borderRadius: 18,
    borderWidth: 1,
    borderColor: colores.borde,
    padding: 16,
    marginBottom: 10,
    gap: 2,
  },
  tarjetaInterna: {
    backgroundColor: colores.hundido,
    borderRadius: 14,
    padding: 14,
    marginTop: 4,
    marginBottom: 8,
  },
  tarjetaDestacada: {
    backgroundColor: '#150E24',
    borderColor: '#5B3FA8',
    borderRadius: 22,
    padding: 20,
    marginTop: 8,
    boxShadow: '0 0 28px rgba(124, 77, 255, 0.35)',
  },
  texto: {fontSize: 15, lineHeight: 22},
  textoGrande: {
    fontSize: 26,
    lineHeight: 32,
    fontWeight: '800',
    letterSpacing: -0.4,
  },
  etiqueta: {
    backgroundColor: colores.superficieAlta,
    borderRadius: 999,
    paddingHorizontal: 10,
    paddingVertical: 4,
  },
  etiquetaAviso: {backgroundColor: 'rgba(255, 196, 107, 0.12)'},
  etiquetaTexto: {color: colores.suave, fontSize: 12, fontWeight: '600'},
  boton: {
    backgroundColor: colores.acentoFuerte,
    paddingVertical: 14,
    paddingHorizontal: 18,
    borderRadius: 14,
    // Margen simétrico: un botón solo dentro de un panel queda centrado en él.
    marginVertical: 5,
    alignItems: 'center',
    overflow: 'hidden',
  },
  botonSecundario: {
    backgroundColor: colores.superficieAlta,
    borderWidth: 1,
    borderColor: colores.borde,
  },
  presionado: {opacity: 0.88, transform: [{scale: 0.985}]},
  deshabilitado: {opacity: 0.4},
  botonTexto: {
    color: '#FFFFFF',
    fontSize: 15,
    fontWeight: '700',
    letterSpacing: 0.2,
  },
  botonTextoSecundario: {color: colores.texto, fontWeight: '600'},
  chip: {
    backgroundColor: colores.superficie,
    borderWidth: 1,
    borderColor: colores.borde,
    borderRadius: 999,
    paddingHorizontal: 12,
    paddingVertical: 6,
    marginRight: 6,
    marginTop: 6,
  },
  chipActivo: {
    backgroundColor: colores.acentoSuave,
    borderColor: colores.acento,
  },
  chipTexto: {color: colores.suave, fontSize: 13, fontWeight: '500'},
  chipTextoActivo: {color: colores.acentoClaro, fontWeight: '700'},
  // flexBasis auto: dentro de una Fila reparte el ancho; en columna conserva su altura (flex: 1 la dejaba en 0).
  campo: {marginBottom: 10, flexGrow: 1, flexShrink: 1},
  campoEtiqueta: {
    color: colores.suave,
    fontSize: 12,
    fontWeight: '600',
    marginBottom: 6,
  },
  // Fondo más oscuro que la Tarjeta y borde: el campo se distingue dentro de una.
  input: {
    backgroundColor: colores.hundido,
    color: colores.texto,
    fontSize: 15,
    paddingHorizontal: 14,
    paddingVertical: 12,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: colores.borde,
  },
  inputEnfocado: {borderColor: colores.acento},
  ajuste: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingVertical: 6,
    gap: 12,
  },
  ajusteTexto: {color: colores.texto, fontSize: 15, flexShrink: 1},
  fila: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: 8,
  },
  separador: {height: 1, backgroundColor: colores.borde, marginVertical: 12},
  datos: {flexDirection: 'row', flexWrap: 'wrap', gap: 10},
  dato: {
    flexBasis: '47%',
    flexGrow: 1,
    backgroundColor: colores.hundido,
    borderRadius: 14,
    borderWidth: 1,
    borderColor: colores.borde,
    padding: 14,
  },
  datoValor: {
    color: colores.texto,
    fontSize: 22,
    fontWeight: '800',
    letterSpacing: -0.3,
    fontVariant: ['tabular-nums'],
  },
  datoEtiqueta: {color: colores.suave, fontSize: 13, marginTop: 2},
  mensaje: {borderWidth: 1, borderRadius: 12, padding: 12, marginTop: 12},
  mensajeError: {
    backgroundColor: 'rgba(255, 110, 142, 0.1)',
    borderColor: 'rgba(255, 110, 142, 0.45)',
  },
  mensajeOk: {
    backgroundColor: 'rgba(95, 227, 161, 0.08)',
    borderColor: 'rgba(95, 227, 161, 0.4)',
  },
  mensajeAviso: {
    backgroundColor: 'rgba(255, 196, 107, 0.08)',
    borderColor: 'rgba(255, 196, 107, 0.4)',
  },
  mensajeTexto: {fontSize: 14, lineHeight: 20},
});
