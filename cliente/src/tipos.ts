export interface Tarjeta {
  id: number;
  titulo: string;
  autor: string;
  genero: string;
  portada?: string;
}
export interface Libro extends Tarjeta {
  obra: string;
  disponibles: number;
  anio: number;
  paginas: number;
  temas: string;
  resumen: string;
}
export interface Prestamo {
  id: number;
  libro: number;
  inicio: string;
  devolucion: string | null;
}
export interface Estado {
  modelo: string;
  fase: string;
  listos: number;
  total: number;
  dimensiones: number;
}
export interface Sugerencia {
  libro: number;
  puntaje: number;
}
export interface PorPrestamo {
  prestamo: number;
  origen: number;
  inicio: string;
  sugerencias: Sugerencia[];
}
export interface Comunitaria {
  libro: number;
  vecinos: number;
  votos: number;
}
export interface Popular {
  libro: number;
  prestamos: number;
}
export interface Reciente {
  id: number;
  texto: string;
  semantica: boolean;
  fecha: string;
  libro: number | null;
  referencia: number | null;
}
export interface Inicio {
  lectores: { id: number; nombre: string }[];
  libros: Libro[];
  activos: Pick<Prestamo, "id" | "libro">[];
  cuenta: { movimientos: number; titulos: number };
  guardados: number[];
  estado: Estado;
}
export interface Pagina<T> {
  items: T[];
  hayMas: boolean;
}
export interface Grupo<T> extends Pagina<T> {
  libros: Tarjeta[];
}
export interface Afinidades extends Grupo<Sugerencia> {
  metodo: Metodo;
  referencias: number[];
}
export type Metodo = "embeddings" | "tfidf" | "sin_historial";
export type Buscado = { libro: number; cantidad: number };
export interface Lote {
  filas: PorPrestamo[];
  libros: Tarjeta[];
  total: number;
  cursor: number | null;
}
export interface Motivos {
  propia: Sugerencia | null;
  comunidad: Comunitaria | null;
  popular: Popular | null;
  puesto: number;
  busqueda: Sugerencia | null;
  buscado: Buscado | null;
  ranking: number;
  metodo: Metodo;
  metodoBusqueda: Metodo;
}
export interface Datos extends Inicio {
  busquedas: {
    limite: number;
    recientes: Reciente[];
    sugerencias: Sugerencia[];
    metodo: Metodo;
    masBuscados: Buscado[];
    referencias: number[];
  };
  prestamos: Prestamo[];
  recomendaciones: {
    paraTi: Sugerencia[];
    metodo: Metodo;
    titulos: number;
    comunidad: Comunitaria[];
    populares: Popular[];
    porPrestamo: PorPrestamo[];
  };
}
export interface Resultado {
  tarjetas: Tarjeta[];
  hayMas: boolean;
  idBusqueda?: number;
  libros: number[];
  semantica: boolean;
  aviso: string;
}
export interface Fila {
  nombre: string;
  ids: number[];
  descripcion: string;
  icono:
    | "destello"
    | "comunidad"
    | "tendencia"
    | "vista"
    | "buscar"
    | "popular";
  porPrestamo?: PorPrestamo;
}
export type Seccion = "Inicio" | "Explorar" | "Mi lista" | "Mis préstamos";
