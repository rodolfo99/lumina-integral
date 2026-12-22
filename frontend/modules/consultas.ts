import { Component, OnInit } from "@angular/core";
import { FormsModule } from "@angular/forms";
import { Panel, Page, emptyPage } from "../shared/api";
import { DiscoveryExtrasComponent } from "../shared/discovery-extras";
import { PagebarComponent, NoticeComponent } from "../shared/widgets";

const filters = () => ({
  author: "", subject: "", isbn: "", libraryId: "", language: "", material: "", publisher: "",
});
const languages: Record<string, string> = {
  spa: "Español", eng: "Inglés", fre: "Francés", fra: "Francés", por: "Portugués",
  ger: "Alemán", deu: "Alemán", ita: "Italiano", lat: "Latín", und: "Sin especificar",
};
interface Edition {
  id: string;
  edition: string;
  title: string;
  publisher: string;
  publicationYear: number | null;
  publicationPlace: string;
  extent: string;
  isbn: string;
  coverRevision?: number;
  items: {libraryName: string; shelfmark: string; status: string}[];
}
interface Book {
  id: string;
  title: string;
  subtitle: string;
  summary: string;
  language: string;
  portada: string | null;
  contributions: {label: string}[];
  subjects: {label: string}[];
  instances: Edition[];
}

@Component({
  selector: "bf-root",
  standalone: true,
  imports: [DiscoveryExtrasComponent, FormsModule, PagebarComponent, NoticeComponent],
  templateUrl: "./consultas.html",
})
export class SearchComponent extends Panel implements OnInit {
  readonly sections = [
    {id: "catalog", label: "Catálogo"}, {id: "browse", label: "Temas y autores"},
    {id: "repository", label: "Biblioteca digital"}, {id: "library", label: "Información"},
  ];
  readonly materials: Record<string, string> = {
    BOOK:"Libro", SERIAL:"Revista", THESIS:"Tesis", MAP:"Mapa", AUDIO:"Audio",
    VIDEO:"Video", COMPUTER:"Recurso electrónico", OTHER:"Otro",
  };
  section = "catalog";
  facets: any = { libraries: [], materials: [], languages: [] };
  q = "";
  filter = filters();
  available = false;
  advanced = false;
  results = emptyPage();
  detail: Book | null = null;
  related: Pick<Book, "id"|"title">[] = [];
  citationStyle = "APA";
  returnLink = "/opac/";
  searched = false;

  async ngOnInit() {
    const url = new URL(location.href);
    const view = url.searchParams.get("vista");
    if (view && this.sections.some(s => s.id === view)) this.section = view;
    if (this.section !== "catalog") return;
    const id = url.searchParams.get("obra");
    if (id && /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i.test(id)) {
      url.searchParams.delete("obra");
      this.returnLink = url.pathname + url.search;
      await this.run(async () => {
        this.detail = await this.api.get<Book>("/public/catalog/" + id);
        document.title = this.detail.title + " · Catálogo público";
        this.related = await this.api.get("/public/catalog/" + id + "/related").catch(() => []);
      });
      if (!this.detail) this.error = "Esta ficha no está disponible. Prueba otra búsqueda.";
      else return;
    }
    this.q = url.searchParams.get("q") || "";
    this.available = url.searchParams.get("available") === "true";
    for (const key of Object.keys(this.filter) as (keyof typeof this.filter)[])
      this.filter[key] = url.searchParams.get(key) || "";
    this.advanced = this.filterCount > 0;
    this.api.get("/public/facets").then(value => this.facets = value).catch(() => {});
    if (!this.error) this.search(Math.max(0, Number.parseInt(url.searchParams.get("page") || "0", 10) || 0));
  }

  get filterCount() {
    return Object.values(this.filter).filter(Boolean).length;
  }
  language(code: string) {
    return languages[code] || new Intl.DisplayNames(["es"], { type: "language" }).of(
      /^[a-z]{2,3}$/i.test(code) ? code : "und"
    ) || code;
  }
  clear() {
    this.filter = filters();
    this.q = "";
    this.available = this.advanced = false;
    this.search();
  }
  search(page = 0) {
    this.run(async () => {
      const params: Record<string, string> = {};
      for (const [key, value] of Object.entries({...this.filter, q: this.q}))
        if (value.trim()) params[key] = value.trim();
      if (this.available) params["available"] = "true";
      if (page) params["page"] = String(page);
      const query = new URLSearchParams(params).toString();
      history.replaceState(null, "", location.pathname + (query ? "?" + query : ""));
      this.results = await this.api.get<Page>("/public/catalog", params);
      this.searched = !!(this.q.trim() || this.filterCount || this.available);
      if (page || window.scrollY > 400) window.scrollTo(0, 0);
    });
  }
  thematic(e: {kind: string; label: string}) {
    const query = new URLSearchParams();
    query.set(e.kind === "TOPIC" ? "subject" : "author", e.label);
    location.assign("/opac/?" + query);
  }
  bookLink(id: string) {
    const url = new URL(location.href);
    url.searchParams.set("obra", id);
    return url.pathname + url.search;
  }
  authors(d: Book) {
    return d.contributions.map(c => c.label).join(", ") || "Autor no indicado";
  }
  editionInfo(i: Edition) {
    return [i.publisher, i.publicationPlace, i.publicationYear].filter(Boolean).join(" · ");
  }
  citation(d: Book) {
    const a = this.authors(d);
    const i = d.instances[0];
    const y = i?.publicationYear || "s. f.";
    const p = i?.publisher ? i.publisher + "." : "";
    const place = i?.publicationPlace ? i.publicationPlace + ": " : "";
    const year = y === "s. f." ? y : y + ".";
    if (this.citationStyle === "MLA") return `${a}. ${d.title}. ${p} ${year}`;
    if (this.citationStyle === "Chicago") return `${a}. ${d.title}. ${place}${p} ${year}`;
    if (this.citationStyle === "Harvard") return `${a} (${y}) ${d.title}. ${place}${p}`;
    return `${a} (${y}). ${d.title}. ${p}`;
  }
  exportCitation(d: Book) {
    const blob = new Blob([this.citation(d)], { type: "text/plain;charset=utf-8" });
    const a = document.createElement("a");
    a.href = URL.createObjectURL(blob);
    a.download = "cita.txt";
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 1000);
  }
}
