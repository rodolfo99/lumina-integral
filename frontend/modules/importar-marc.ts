import {Component, EventEmitter, Output} from "@angular/core";
import {FormsModule} from "@angular/forms";
import {Panel} from "../shared/api";
import {NoticeComponent} from "../shared/widgets";

interface Preview {
  summary: {
    corrected:string; encodingConversion:string; caretSubfieldsConverted:number;
    recordsRebuilt:number; recordsValidated:number; originalSize:number; finalSize:number;
  };
  missingTitle:number;
  titles:string[];
}
interface Result {
  imported: {id:string; title:string}[];
  skipped:number;
}

@Component({
  standalone:true,
  selector:"li-importar-marc",
  imports:[FormsModule, NoticeComponent],
  styles:[`
    .lote {padding:clamp(14px,3vw,28px);max-width:900px}
    .lote h2 {font-size:20px;margin:0 0 9px}
    .lote p,.lote li,.lote small {line-height:1.55;overflow-wrap:anywhere}
    .lote p {font-size:14px;color:#485f5a;margin:6px 0 12px}
    .lote .opcion {display:flex;flex-direction:row;align-items:center;gap:9px;margin:12px 0 5px;
      font-size:14px;font-weight:650;color:#174e47;cursor:pointer}
    input[type=checkbox] {width:17px;height:17px;margin:0;accent-color:#116557;flex:none}
    input[type=file] {max-width:100%;width:100%;padding:12px;margin:5px 0}
    .detalle {border-left:3px solid #9ccdc0;margin:12px 0;padding-left:16px}
    .resultado {background:#edf7f3;padding:17px 19px;border-radius:12px;margin:16px 0}
    .resultado h3 {font-size:16px;color:#125349;margin:0 0 8px}
    ol {font-size:14px;margin:6px 0 0;padding-left:22px}
    .lote .alerta {color:#993b2b}
    .botones {display:flex;flex-wrap:wrap;gap:9px;align-items:center;margin-top:16px}
  `],
  template:`
    <section class="card lote">
      <h2>Importar fichas MARC 21</h2>
      <p>Selecciona un archivo ISO 2709 o MARCXML de hasta 5 MiB y 500 fichas.
        Cada ficha se importa como borrador. Los ISBN que ya existen se omiten.</p>
      <label>Archivo bibliográfico
        <input #archivo type="file" accept=".mrc,.marc,.iso,.dat,.xml,.marcxml,.marc21"
          [disabled]="busy" (change)="choose(archivo.files?.item(0))">
      </label>
      <label class="opcion"><input type="checkbox" [(ngModel)]="siabuc" [disabled]="busy || !!result"
        (ngModelChange)="reset()"> Corregir archivo MARC 21 de SIABUC 9</label>
      @if(siabuc){
        <div class="detalle">
          <p>Se genera una copia ISO 2709 en UTF-8 y se reconstruyen la cabecera y el directorio.
            Para MARCXML o MARC-8 usa la importación normal.</p>
          <label class="opcion"><input type="checkbox" [(ngModel)]="carets" [disabled]="busy || !!result"
            (ngModelChange)="reset()"> Convertir ^a, ^b, ^0 y otros marcadores en subcampos</label>
          <small>Activa esta opción solo cuando ^ indica el inicio de un subcampo. También cambia esas secuencias si son texto literal.</small>
        </div>
      }
      <bf-notice [error]="error" [message]="message"/>
      @if(preview; as p){
        <div class="resultado" role="status">
          <h3>Copia corregida · {{p.summary.recordsValidated}} registros validados</h3>
          <p>{{p.summary.encodingConversion}}<br>
          {{p.summary.caretSubfieldsConverted}} marcadores convertidos ·
          {{p.summary.originalSize}} bytes de entrada · {{p.summary.finalSize}} bytes de salida</p>
          <b>Primeras fichas</b>
          <ol>@for(title of p.titles;track $index){<li>{{title}}</li>}</ol>
          @if(p.missingTitle){
            <p class="alerta">{{p.missingTitle}} registros sin título 245$a. Completa esos campos antes de importar.</p>
          } @else if(!result){<p>La copia está lista para descargar. Aún no se han guardado fichas.</p>}
        </div>
      }
      @if(result; as r){
        <div class="resultado" role="status"><h3>Importación completada</h3>
          <p>{{r.imported.length}} borradores creados · {{r.skipped}} omitidos por ISBN</p>
          @if(r.imported.length){<p>Revisa los borradores en Obras y ediciones antes de publicarlos.</p>}
        </div>
      }
      <div class="botones">
        @if (siabuc && !preview){
          <button [disabled]="!file || busy" (click)="repair()">{{busy?'Validando…':'Corregir y revisar'}}</button>
        }
        @if (preview){
          <button class="ghost" (click)="download()">Descargar .mrc corregido</button>
        }
        @if (!result && (!siabuc || preview)){
          <button [disabled]="!file || busy || !!preview?.missingTitle" (click)="commit()">
            {{busy?'Importando…':siabuc?'Importar copia corregida':'Importar como borradores'}}
          </button>
        }
        @if (file) {
          <button class="ghost" [disabled]="busy" (click)="archivo.value=''; choose(null)">
            {{result?'Otro archivo':'Limpiar'}}</button>
        }
      </div>
    </section>
  `,
})
export class ImportarMarcComponent extends Panel {
  @Output() saved = new EventEmitter<void>();
  @Output() working = new EventEmitter<boolean>();
  file?:File;
  corrected?:File;
  preview?:Preview;
  result?:Result;
  siabuc=false;
  carets=false;

  reset(){
    this.preview=undefined;
    this.corrected=undefined;
    this.result=undefined;
    this.error=this.message="";
  }
  choose(file?:File|null){
    this.reset();
    this.file=file || undefined;
    if(file && (!file.size || file.size>5*1024*1024)){
      this.error="Selecciona un archivo de entre 1 byte y 5 MiB.";
      this.file=undefined;
    }
  }
  async repair(){
    const file=this.file;
    if(!file || !this.siabuc || this.busy) return;
    this.working.emit(true);
    await this.run(async()=>{
      const data=new FormData();
      data.append("file",file);
      data.append("carets",String(this.carets));
      const answer=await this.api.post<Preview>("/catalog/exchange/repair",data);
      const decoded=atob(answer.summary.corrected);
      const name=file.name.replace(/\.[^.]*$/, "")+"-corregido.mrc";
      this.corrected=new File([Uint8Array.from(decoded, c=>c.charCodeAt(0))],name,{type:"application/marc"});
      answer.summary.corrected="";
      this.preview=answer;
    });
    this.working.emit(false);
  }
  download(){
    if(!this.corrected) return;
    const url=URL.createObjectURL(this.corrected);
    const a=document.createElement("a");
    a.href=url;
    a.download=this.corrected.name;
    a.click();
    setTimeout(()=>URL.revokeObjectURL(url),1500);
  }
  async commit(){
    const file=this.siabuc?this.corrected:this.file;
    if(!file || this.busy || this.result || this.preview?.missingTitle) return;
    this.working.emit(true);
    await this.run(async()=>{
      const data=new FormData();
      data.append("file",file);
      this.result=await this.api.post<Result>("/catalog/exchange/import",data);
      this.saved.emit();
    });
    this.working.emit(false);
  }
}
