import { Component, Input } from '@angular/core';

const trazos = {
  buscar: 'M18.5 10.5a8 8 0 1 1-16 0 8 8 0 1 1 16 0M16.5 16.5 22 22',
  abrir: 'M6 9l6 6 6-6',
  anterior: 'M15.5 5 8.5 12l7 7',
  siguiente: 'M8.5 5l7 7-7 7',
  mas: 'M12 4v16M4 12h16',
  cerrar: 'M5.5 5.5l13 13M18.5 5.5l-13 13',
  info: 'M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0M12 11v5m0-9v.5',
  listo: 'M4 13l5 5L20 6',
  lista: 'M5 4q0-2 2-2h10q2 0 2 2v18l-7-5-7 5Z',
  leer: 'M12 6Q7 3 2 5v15q5-2 10 1 5-3 10-1V5q-5-2-10 1v15',
  destello: 'M10 4q1.3 8 8.5 9Q11 14 10 22q-1-8-8.5-9Q9 12 10 4Zm9-2v6m-3-3h6',
  volver: 'M3 12h18m-11-7-7 7 7 7',
  comunidad:
    'M15 20v-2a5 5 0 0 0-5-5H7a5 5 0 0 0-5 5v2M12.5 6.5a4 4 0 1 1-8 0 4 4 0 1 1 8 0M17 3a4 4 0 0 1 0 7.6M17.5 13.4Q22 14 22 19v1',
  tendencia: 'M3 18l7-7 4 4 8-10M15 5h7v7',
  devolver: 'M9 4 3 10l6 6M4 10h10a6 6 0 0 1 0 12h-2',
  vista: 'M2 12C6 3 18 3 22 12C18 21 6 21 2 12ZM15 12a3 3 0 1 1-6 0 3 3 0 1 1 6 0Z',
  popular: 'M13 2c1 7-5 6-3 12 2-1 4-3 5-6 4 3 5 6 4 9a7 7 0 0 1-14-1C4 10 10 9 13 2Z',
  reloj: 'M22 12A10 10 0 1 1 2 12a10 10 0 1 1 20 0M12 6v6l4 3',
};

@Component({
  selector: 'ico',
  host: { 'aria-hidden': 'true' },
  template:
    '<svg width="100%" height="100%" viewBox="0 0 24 24" stroke="currentColor" stroke-width="1.85" fill="none" stroke-linecap="round" stroke-linejoin="round"><path [attr.d]="trazos[n]"/></svg>',
})
export class Icono {
  @Input({ required: true }) n!: keyof typeof trazos;
  readonly trazos = trazos;
}
