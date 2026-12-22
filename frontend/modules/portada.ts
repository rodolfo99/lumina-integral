import { Component, Input, OnChanges, OnDestroy, inject } from "@angular/core";
import { HttpClient } from "@angular/common/http";
import { firstValueFrom } from "rxjs";
import { Panel } from "../shared/api";

@Component({
  selector: "li-portada",
  standalone: true,
  styles: [`
    :host {display:block; padding:16px 0; border-top:1px solid var(--line)}
    .panel {display:flex; flex-wrap:wrap; gap:22px; align-items:center}
    .preview {display:grid; place-items:center; width:110px; height:152px; flex:0 0 auto;
      border-radius:5px; overflow:hidden; background:#f1f3ee; color:#62746d;
      border:1px solid #dbe5df; font-size:12px}
    .preview img {width:100%; height:100%; min-height:0;object-fit:contain}
    .info {flex:1; min-width:180px}
    h3 {margin:0 0 5px;font-size:16px}
    p {font-size:13px;line-height:1.5;margin:6px 0 10px;overflow-wrap:anywhere}
    .botones {display:flex;flex-wrap:wrap;gap:8px}
    .quitar {color:#973926;border-color:#e1c4b8}
    .error {color:#973926}
    .ok {color:#0c6858}
    .formato {color:#5e736f}
    input[hidden] {display:none}
  `],
  template: `
    <div class="panel">
      <div class="preview">
        @if (preview || saved) {
          <img [src]="preview || saved" [alt]="'Portada de ' + edition.title">
        } @else { <span>{{loading ? 'Cargando…' : 'Sin portada'}}</span> }
      </div>
      <div class="info">
        <h3>Portada de la edición</h3>
        <p>{{edition.title}} · {{edition.edition || 'Sin mención de edición'}}
          @if(edition.isbn){ · ISBN {{edition.isbn}} }
        </p>
        @if(confirming){
          <p>¿Quitar la portada de esta edición? Se conservarán la ficha y los ejemplares.</p>
          <div class="botones">
            <button class="ghost small quitar" (click)="remove()" [disabled]="busy">Sí, quitar portada</button>
            <button class="ghost small" (click)="confirming=false" [disabled]="busy">Cancelar</button>
          </div>
        } @else {
          <div class="botones">
            <input type="file" hidden #file accept="image/png,image/jpeg" (change)="choose(file)">
            <button class="ghost small" [disabled]="busy || loading" (click)="file.click()">
              {{pending ? 'Elegir otra imagen' : edition.coverRevision ? 'Reemplazar portada' : 'Subir portada'}}</button>
            @if (pending) {
              <button class="small" [disabled]="busy || !ready" (click)="save()">{{busy?'Guardando…':'Guardar portada'}}</button>
              <button class="ghost small" [disabled]="busy" (click)="reset()">Descartar</button>
            } @else if (edition.coverRevision) {
              <button class="ghost small quitar" [disabled]="busy || loading" (click)="confirming=true">Quitar portada</button>
            }
          </div>
          <p class="formato">{{pending ? 'Vista previa · ' + pending.name : 'JPEG o PNG · Hasta 8 MiB y 24 megapíxeles. Se verá al publicar la obra.'}}</p>
        }
        @if(error){<p class="error" role="alert">{{error}}</p>}
        @if(message){<p class="ok" role="status">{{message}}</p>}
      </div>
    </div>
  `
})
export class PortadaComponent extends Panel implements OnChanges,OnDestroy {
  @Input({required:true}) edition!: any;
  private http=inject(HttpClient);
  private sequence=0;
  saved=""; preview=""; pending?: File; ready=false; confirming=false; loading=false;
  private get path(){ return "/catalog/instances/"+this.edition.id+"/cover"; }
  reset(){
    if(this.preview) URL.revokeObjectURL(this.preview);
    this.preview=""; this.pending=undefined; this.ready=false; this.confirming=false;
    this.error=""; this.message="";
  }
  ngOnDestroy(){ this.sequence++; this.reset(); if(this.saved) URL.revokeObjectURL(this.saved); }
  async ngOnChanges(){
    this.ngOnDestroy(); this.saved=""; this.loading=false;
    if(!this.edition.coverRevision) return;
    const seq=this.sequence;
    this.loading=true;
    try {
      const blob=await firstValueFrom(this.http.get("/api"+this.path+"?revision="+this.edition.coverRevision,{responseType:"blob"}));
      if(seq===this.sequence) this.saved=URL.createObjectURL(blob);
    } catch {if(seq===this.sequence) this.error="No se pudo leer la portada. Vuelve a abrir la ficha.";}
    finally { if(seq===this.sequence) this.loading=false; }
  }
  async choose(input:HTMLInputElement){
    const chosen=input.files?.[0];input.value="";
    if(!chosen) return;
    this.reset();
    if(!["image/jpeg","image/png"].includes(chosen.type) || !chosen.size || chosen.size>8388608){
      this.error="Selecciona un archivo JPEG o PNG de hasta 8 MiB."; return;
    }
    const image=new Image();
    this.pending=chosen;
    this.preview=URL.createObjectURL(chosen);
    image.src=this.preview;
    try {
      await image.decode();
      if(chosen!==this.pending) return;
      if(image.width*image.height>24000000 || Math.max(image.width,image.height)>10000)
        throw new Error();
      this.ready=true;
    } catch {
      if(chosen===this.pending){ this.reset(); this.error="Imagen no válida. El límite es de 24 megapíxeles y 10 000 px por lado."; }
    }
  }
  save(){
    const file=this.pending;
    if(!file || !this.ready) return;
    const seq=this.sequence;
    this.run(async()=>{
      const data=new FormData(); data.set("file",file);
      if(this.edition.coverRevision) data.set("revision",this.edition.coverRevision);
      const result=await this.api.post(this.path,data);
      if(seq!==this.sequence) return;
      this.edition.coverRevision=result.coverRevision;
      if(this.saved) URL.revokeObjectURL(this.saved);
      this.saved=this.preview; this.preview="";this.reset();
      this.message="Portada guardada.";
    });
  }
  remove(){
    const seq=this.sequence;
    this.run(async()=>{
      await this.api.delete(this.path+"?revision="+this.edition.coverRevision);
      if(seq!==this.sequence) return;
      this.edition.coverRevision=null;
      if(this.saved) URL.revokeObjectURL(this.saved);
      this.saved="";this.reset();this.message="Portada retirada.";
    });
  }
}
