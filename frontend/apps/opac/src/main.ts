import { bootstrapApplication } from "@angular/platform-browser";
import { provideZoneChangeDetection } from "@angular/core";
import { provideHttpClient } from "@angular/common/http";
import { SearchComponent } from "../../../modules/consultas";

// El catálogo es público incluso si hay una sesión del personal en la pestaña.
// No carga el menú de gestión ni envía el token de sesión a la API.
bootstrapApplication(SearchComponent, {
  providers: [
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideHttpClient(),
  ],
}).catch(console.error);
