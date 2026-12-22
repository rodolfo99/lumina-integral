import { spawnSync } from "node:child_process";
import { copyFileSync, mkdirSync, rmSync } from "node:fs";
import { fileURLToPath } from "node:url";

process.chdir(fileURLToPath(new URL("..",import.meta.url)));
function execute(command, args, cwd=".") {
  const result=spawnSync(command,args,{
    stdio:"inherit",cwd,shell:process.platform==="win32" && command!==process.execPath,
  });
  if(result.error) throw result.error;
  if(result.status!==0) process.exit(result.status??1);
}

for(const folder of ["frontend","cliente"]) {
  execute("npm",["ci","--no-audit","--no-fund"],folder);
  execute("npm",["run","build"],folder);
}
execute(process.execPath,["scripts/web.mjs"]);
execute("mvn",["-B","-ntp","-f","backend/pom.xml","clean","package","-DskipTests"]);
mkdirSync("dist",{recursive:true});
copyFileSync("backend/server/target/server-2.1.0.jar","dist/lumina-integral.jar");
rmSync("dist/.distribucion",{force:true});
console.log("Lúmina Integral compilada en dist/lumina-integral.jar");
