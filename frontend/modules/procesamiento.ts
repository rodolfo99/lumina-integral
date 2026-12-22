import { Component, OnInit } from "@angular/core";
import { FormsModule } from "@angular/forms";
import { Panel } from "../shared/api";
import { NoticeComponent } from "../shared/widgets";

interface Motor {
  preferido: string;
  activo: string;
  solicitado: string;
  habilitado: boolean;
  modelo: string;
  estado: { fase:string; listos:number; total:number };
}
interface Prueba { dispositivo: string; dimensiones:number; memoriaGpu:number; }

@Component({
  selector:"li-procesamiento",
  standalone:true,
  imports:[FormsModule,NoticeComponent],
  styles:[`
    :host{display:block}
    .modos{display:grid;grid-template-columns:repeat(auto-fit,minmax(145px,1fr));gap:10px;margin:14px 0}
    .modo{display:flex;flex-direction:column;gap:7px;cursor:pointer;margin:0;padding:14px;
      border-radius:10px;border:1px solid #d6e3df;font-size:14px;color:#193e34}
    .modo.activo{border-color:#157461;background:#eef9f5;box-shadow:inset 0 0 0 1px #157461}
    .modo:focus-within{outline:2px solid #8971dd;outline-offset:2px}
    .modo span{display:flex;gap:7px;align-items:center}
    .modo input{width:16px;height:16px;flex:none;accent-color:#126959;margin:0}
    small {font-weight:450;font-size:12px;color:#47685e;line-height:1.5}
    .resumen{background:#f4f7f5;border-radius:9px;padding:15px;display:flex;
      flex-wrap:wrap;gap:10px 28px;margin:12px 0;overflow-wrap:anywhere}
    .resumen div{display:grid;gap:4px;min-width:0;font-size:14px}
    .resumen small{font-weight:650}
    .botones{display:flex;flex-wrap:wrap;gap:8px;align-items:center;margin-top:16px}
    .botones button{white-space:normal}
    p{font-size:14px;line-height:1.6;color:#35584d}
    .aviso {color:#815219}
  `],
  template:`
    <section class="card" aria-labelledby="titulo-procesamiento">
      <h2 id="titulo-procesamiento">Procesamiento de recomendaciones</h2>
      <p>Elige dónde se calculan los vectores para la búsqueda semántica y las recomendaciones de Lúmina.</p>
      @if(motor; as m) {
        <div class="resumen" aria-live="polite">
          <div><small>Modo en ejecución</small><b>{{modoActual(m)}}</b></div>
          @if(m.habilitado){
            <div><small>Modelo</small><b>{{m.modelo}}</b></div>
            <div><small>Estado</small><b>{{m.estado.fase}} · {{m.estado.listos}} de {{m.estado.total}} fichas</b></div>
          }
        </div>
        @if (m.activo==='cpu' && m.solicitado!=='cpu') {
          <p class="aviso">Se inició con CPU porque no se pudo verificar una GPU compatible. La próxima vez se repetirá la detección.</p>
        } @else if(m.solicitado!=='auto' && equivalente(m.activo)!==equivalente(m.solicitado)){
          <p class="aviso">La GPU preferida no estuvo disponible. Se usa otra GPU verificada.</p>
        }
        <b>Próximo arranque</b>
        <div class="modos" role="radiogroup" aria-label="Procesamiento del próximo arranque">
          @for(o of opciones; track o.id){
            <label class="modo" [class.activo]="seleccion===o.id">
              <span><input type="radio" name="motor" [value]="o.id" [(ngModel)]="seleccion"
                [disabled]="busy" [attr.aria-label]="o.titulo">{{o.titulo}}</span>
              <small>{{o.detalle}}</small>
            </label>
          }
        </div>
        @if(seleccion==='amd'){
          <p>En Linux se prueba ROCm y, si hace falta, Vulkan. En Windows se usa Ollama nativo. El inicio comprueba que el modelo use memoria de la GPU.</p>
        }
        @if(seleccion==='auto' || seleccion==='amd' || seleccion==='nvidia'){
          <p>Si la primera GPU no responde, se prueba la otra. Si ninguna funciona, se usa la CPU automáticamente.</p>
        }
        @if(equivalente(m.solicitado)!==m.preferido){
          <p class="aviso">Hay una preferencia pendiente de aplicar. Ejecuta el iniciador sin argumentos para aplicarlo.</p>
        }
        <p>Guarda la preferencia y vuelve a ejecutar <code>bash iniciar.sh</code> o <code>iniciar.bat</code> sin argumentos. El catálogo y los vectores existentes se conservan.</p>
        <div class="botones">
          <button [disabled]="busy || seleccion===m.preferido" (click)="guardar()">Guardar modo</button>
          @if(m.habilitado){
            <button class="ghost" [disabled]="busy" (click)="probar()">Probar dispositivo actual</button>
          }
          <button class="ghost" [disabled]="busy" (click)="cargar()">Actualizar estado</button>
        </div>
      } @else if(!busy){
        <button class="ghost" (click)="cargar()">Volver a consultar</button>
      }
      @if(busy){<p role="status">Consultando el motor…</p>}
      <bf-notice [error]="error" [message]="message"></bf-notice>
    </section>
  `
})
export class ProcesamientoComponent extends Panel implements OnInit {
  opciones=[
    {id:"auto",titulo:"Automático",detalle:"Primero AMD, luego NVIDIA y por último CPU."},
    {id:"base",titulo:"Básico",detalle:"Búsqueda textual. Sin modelo local administrado."},
    {id:"cpu",titulo:"CPU",detalle:"Ollama en el procesador, sin acceso a GPU."},
    {id:"amd",titulo:"GPU AMD",detalle:"Dar prioridad a la Radeon."},
    {id:"nvidia",titulo:"GPU NVIDIA",detalle:"Dar prioridad a NVIDIA en Docker."}
  ];
  motor?:Motor;
  seleccion="";
  private readonly ruta="/admin/procesamiento";
  ngOnInit(){this.cargar();}
  equivalente(modo:string){return ["rocm","vulkan","amd-windows"].includes(modo)?"amd":modo;}
  modoActual(m:Motor){
    if(m.activo==="base" && m.habilitado) return "Ollama externo";
    const modos:Record<string,string>={rocm:"GPU AMD · ROCm",vulkan:"GPU AMD · Vulkan","amd-windows":"GPU AMD · Windows"};
    return modos[m.activo] || this.opciones.find(o=>o.id===m.activo)?.titulo || m.activo;
  }
  cargar(){
    this.run(async()=>{
      this.motor=await this.api.get<Motor>(this.ruta);
      if(!this.seleccion) this.seleccion=this.motor.preferido;
    });
  }
  guardar(){
    this.run(async()=>{
      this.motor=await this.api.put<Motor>(this.ruta,{modo:this.seleccion});
      this.message="Modo guardado para el próximo arranque sin argumentos.";
    });
  }
  probar(){
    this.run(async()=>{
      const r=await this.api.post<Prueba>(this.ruta+"/probar");
      const gpu=r.memoriaGpu ? " · "+(r.memoriaGpu/1048576).toLocaleString("es-MX",{maximumFractionDigits:1})+" MiB en GPU" : "";
      this.message="Prueba completada en "+r.dispositivo+" · "+r.dimensiones+" dimensiones"+gpu;
    });
  }
}
