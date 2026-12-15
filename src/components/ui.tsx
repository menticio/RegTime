import React, {useState} from 'react';
import {Pressable, StyleSheet, Switch, Text, TextInput, View, type TextInputProps} from 'react-native';

/**
 * Paleta negro + morado. El fondo es negro puro (pantallas AMOLED: se apaga el píxel) y las
 * superficies suben en capas de violeta oscuro; el morado se reserva para lo accionable y lo activo.
 */
export const colores = {
  fondo: '#000000',
  superficie: '#120D1C',
  superficieAlta: '#1C1529',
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

export function Titulo({children}: {children: React.ReactNode}) {
  return <Text style={s.titulo}>{children}</Text>;
}

/** «Rutina (2/5)» → título «Rutina» con el contador «2/5» en una pastilla a la derecha. */
const CONTADOR = /^(.*?)\s*\((\d+)\/(\d+)\)$/;

export function Seccion({titulo, children}: {titulo: string; children: React.ReactNode}) {
  const m = CONTADOR.exec(titulo);
  const completo = m !== null && Number(m[3]) > 0 && m[2] === m[3];
  return (
    <View style={s.seccion}>
      <View style={s.seccionCabecera}>
        <Text style={s.seccionTitulo}>{m ? m[1] : titulo}</Text>
        {m && (
          <View style={[s.contador, completo && s.contadorCompleto]}>
            <Text style={[s.contadorTexto, completo && s.contadorTextoCompleto]}>
              {m[2]}/{m[3]}
            </Text>
          </View>
        )}
      </View>
      {children}
    </View>
  );
}

/** `destacada`: la tarjeta protagonista de la pantalla (borde y halo morados). Úsala una vez. */
export function Tarjeta({children, destacada}: {children: React.ReactNode; destacada?: boolean}) {
  return <View style={[s.tarjeta, destacada && s.tarjetaDestacada]}>{children}</View>;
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
      android_ripple={{color: secundario ? '#3A2B5C' : '#9F7BFF', borderless: false}}
      style={({pressed}) => [
        s.boton,
        secundario && s.botonSecundario,
        pressed && s.presionado,
        deshabilitado && s.deshabilitado,
      ]}>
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
      style={({pressed}) => [s.chip, activo && s.chipActivo, pressed && s.presionado]}>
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

export function Fila({children}: {children: React.ReactNode}) {
  return <View style={s.fila}>{children}</View>;
}

export function MensajeError({mensaje}: {mensaje: string | null}) {
  return mensaje ? (
    <View style={s.error} accessibilityRole="alert">
      <Text style={s.errorTexto}>{mensaje}</Text>
    </View>
  ) : null;
}

const s = StyleSheet.create({
  titulo: {
    color: colores.texto,
    fontSize: 32,
    lineHeight: 38,
    fontWeight: '800',
    letterSpacing: -0.6,
    marginTop: 4,
    marginBottom: 16,
  },
  seccion: {marginTop: 28},
  seccionCabecera: {flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 10},
  seccionTitulo: {color: colores.texto, fontSize: 18, fontWeight: '700', letterSpacing: -0.2, flexShrink: 1},
  contador: {
    backgroundColor: colores.acentoSuave,
    borderRadius: 999,
    paddingHorizontal: 10,
    paddingVertical: 3,
    marginLeft: 8,
  },
  contadorCompleto: {backgroundColor: 'rgba(95, 227, 161, 0.14)'},
  contadorTexto: {color: colores.acentoClaro, fontSize: 13, fontWeight: '700', fontVariant: ['tabular-nums']},
  contadorTextoCompleto: {color: colores.bien},
  tarjeta: {
    backgroundColor: colores.superficie,
    borderRadius: 18,
    borderWidth: 1,
    borderColor: colores.borde,
    padding: 16,
    marginBottom: 10,
    gap: 2,
  },
  tarjetaDestacada: {
    backgroundColor: '#150E24',
    borderColor: '#5B3FA8',
    borderRadius: 22,
    padding: 20,
    boxShadow: '0 0 28px rgba(124, 77, 255, 0.35)',
  },
  texto: {fontSize: 15, lineHeight: 22},
  textoGrande: {fontSize: 26, lineHeight: 32, fontWeight: '800', letterSpacing: -0.4},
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
    marginTop: 10,
    alignItems: 'center',
    overflow: 'hidden',
  },
  botonSecundario: {backgroundColor: colores.superficieAlta, borderWidth: 1, borderColor: colores.borde},
  presionado: {opacity: 0.88, transform: [{scale: 0.985}]},
  deshabilitado: {opacity: 0.4},
  botonTexto: {color: '#FFFFFF', fontSize: 15, fontWeight: '700', letterSpacing: 0.2},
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
  chipActivo: {backgroundColor: colores.acentoSuave, borderColor: colores.acento},
  chipTexto: {color: colores.suave, fontSize: 13, fontWeight: '500'},
  chipTextoActivo: {color: colores.acentoClaro, fontWeight: '700'},
  // flexBasis auto: dentro de una Fila reparte el ancho; en columna conserva su altura (flex: 1 la dejaba en 0).
  campo: {marginBottom: 10, flexGrow: 1, flexShrink: 1},
  campoEtiqueta: {color: colores.suave, fontSize: 12, fontWeight: '600', marginBottom: 6},
  // Fondo más oscuro que la Tarjeta y borde: el campo se distingue dentro de una.
  input: {
    backgroundColor: '#0A0711',
    color: colores.texto,
    fontSize: 15,
    paddingHorizontal: 14,
    paddingVertical: 12,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: colores.borde,
  },
  inputEnfocado: {borderColor: colores.acento},
  fila: {flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', gap: 8},
  error: {
    backgroundColor: 'rgba(255, 110, 142, 0.1)',
    borderWidth: 1,
    borderColor: 'rgba(255, 110, 142, 0.45)',
    borderRadius: 12,
    padding: 12,
    marginVertical: 8,
  },
  errorTexto: {color: colores.mal, fontSize: 14, lineHeight: 20},
});
