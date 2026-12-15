import {parsearEnlace} from '../src/navigation/enlaces';

describe('parsearEnlace', () => {
  it('abre el reto con la app bloqueada', () => {
    expect(parsearEnlace('regtime://reto?app=com.instagram.android')).toEqual({tab: 'reto', paquete: 'com.instagram.android'});
  });

  it('decodifica el paquete y acepta la ruta con barra', () => {
    expect(parsearEnlace('regtime://reto/?app=com.zhiliaoapp%2Emusically')).toEqual({tab: 'reto', paquete: 'com.zhiliaoapp.musically'});
  });

  it('sin app válida abre el reto en modo práctica', () => {
    expect(parsearEnlace('regtime://reto')).toEqual({tab: 'reto', paquete: ''});
    expect(parsearEnlace('regtime://reto?app=no%20valido')).toEqual({tab: 'reto', paquete: ''});
    expect(parsearEnlace('regtime://reto?app=%E0%A4%A')).toEqual({tab: 'reto', paquete: ''});
  });

  it('ignora otros enlaces', () => {
    expect(parsearEnlace('https://example.com')).toBeNull();
    expect(parsearEnlace('regtime://otra')).toBeNull();
    expect(parsearEnlace(null)).toBeNull();
  });
});
