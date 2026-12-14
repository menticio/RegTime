import React from 'react';
import {Pressable, StyleSheet, Text, TextInput, View, type TextInputProps} from 'react-native';

export const colores = {
  fondo: '#121218',
  tarjeta: '#1d1d26',
  borde: '#33333f',
  texto: '#f2f2f5',
  suave: '#9a9aa8',
  acento: '#6c8cff',
  bien: '#5ad17a',
  mal: '#ff6b6b',
  aviso: '#f5b74e',
};

export function Titulo({children}: {children: React.ReactNode}) {
  return <Text style={s.titulo}>{children}</Text>;
}

export function Seccion({titulo, children}: {titulo: string; children: React.ReactNode}) {
  return (
    <View style={s.seccion}>
      <Text style={s.seccionTitulo}>{titulo}</Text>
      {children}
    </View>
  );
}

export function Tarjeta({children}: {children: React.ReactNode}) {
  return <View style={s.tarjeta}>{children}</View>;
}

export function Texto({
  children,
  tono = 'normal',
}: {
  children: React.ReactNode;
  tono?: 'normal' | 'suave' | 'bien' | 'mal' | 'aviso';
}) {
  const color = {normal: colores.texto, suave: colores.suave, bien: colores.bien, mal: colores.mal, aviso: colores.aviso}[tono];
  return <Text style={[s.texto, {color}]}>{children}</Text>;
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
  return (
    <Pressable
      accessibilityRole="button"
      disabled={deshabilitado}
      onPress={onPress}
      style={[s.boton, variante === 'secundario' && s.botonSecundario, deshabilitado && s.deshabilitado]}>
      <Text style={s.botonTexto}>{titulo}</Text>
    </Pressable>
  );
}

export function Chip({texto, activo, onPress}: {texto: string; activo: boolean; onPress: () => void}) {
  return (
    <Pressable onPress={onPress} style={[s.chip, activo && s.chipActivo]}>
      <Text style={[s.chipTexto, activo && s.chipTextoActivo]}>{texto}</Text>
    </Pressable>
  );
}

export function Campo({etiqueta, ...props}: TextInputProps & {etiqueta: string}) {
  return (
    <View style={s.campo}>
      <Text style={s.campoEtiqueta}>{etiqueta}</Text>
      <TextInput placeholderTextColor={colores.suave} style={s.input} {...props} />
    </View>
  );
}

export function Fila({children}: {children: React.ReactNode}) {
  return <View style={s.fila}>{children}</View>;
}

export function MensajeError({mensaje}: {mensaje: string | null}) {
  return mensaje ? <Text style={s.error}>{mensaje}</Text> : null;
}

const s = StyleSheet.create({
  titulo: {color: colores.texto, fontSize: 24, fontWeight: '700', marginBottom: 8},
  seccion: {marginTop: 20},
  seccionTitulo: {color: colores.texto, fontSize: 17, fontWeight: '600', marginBottom: 8},
  tarjeta: {backgroundColor: colores.tarjeta, borderRadius: 10, padding: 12, marginBottom: 8},
  texto: {fontSize: 14, lineHeight: 20},
  boton: {backgroundColor: colores.acento, padding: 12, borderRadius: 8, marginTop: 8, alignItems: 'center'},
  botonSecundario: {backgroundColor: '#2a2a38'},
  deshabilitado: {opacity: 0.4},
  botonTexto: {color: '#fff', fontWeight: '600'},
  chip: {
    borderWidth: 1,
    borderColor: colores.borde,
    borderRadius: 16,
    paddingHorizontal: 10,
    paddingVertical: 5,
    marginRight: 6,
    marginTop: 6,
  },
  chipActivo: {backgroundColor: colores.acento, borderColor: colores.acento},
  chipTexto: {color: colores.suave, fontSize: 13},
  chipTextoActivo: {color: '#fff'},
  campo: {marginBottom: 8, flex: 1},
  campoEtiqueta: {color: colores.suave, fontSize: 12, marginBottom: 4},
  input: {backgroundColor: colores.tarjeta, color: colores.texto, padding: 10, borderRadius: 8},
  fila: {flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', gap: 8},
  error: {color: colores.mal, marginVertical: 8},
});
