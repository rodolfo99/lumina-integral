"""Comprueba los puertos y los perfiles de GPU sin arrancar Docker ni leer el .env real."""
import json
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import TemporaryDirectory

root = Path(__file__).resolve().parents[1]
compose = ["docker", "compose"] if shutil.which("docker") else ["docker-compose"]
env = {k: v for k, v in os.environ.items()
       if k not in {"IP_WEB", "PUERTO_WEB"} and not k.startswith("COMPOSE_")}
env.update(ADMIN_PASSWORD="prueba", DB_PASSWORD="prueba",
           DEMO_PASSWORD="prueba", LUMINA_RENDER="/dev/dri/renderD128")

with TemporaryDirectory() as tmp:
    for path in root.glob("compose*.yaml"):
        shutil.copy(path, tmp)
    example = (root / ".env.example").read_text(encoding="utf-8")
    for name, config, host, port in [
        ("instalación anterior", "PUERTO_WEB=8091", None, "8091"),
        ("instalación nueva", example, None, "8091"),
        ("puerto personalizado", "PUERTO_WEB=9100", None, "9100"),
        ("solo local", "IP_WEB=127.0.0.1", "127.0.0.1", "8091"),
        ("interfaz concreta", "IP_WEB=192.0.2.5\nPUERTO_WEB=9191", "192.0.2.5", "9191"),
        ("IPv6 local", "IP_WEB=[::1]", "::1", "8091"),
    ]:
        Path(tmp, ".env").write_text(config + "\n", encoding="utf-8")
        for mode in ("base", "cpu", "amd", "vulkan", "gpu", "windows-amd"):
            args = [*compose, "-f", "compose.yaml"]
            if mode != "base":
                args.extend(["-f", f"compose.{mode}.yaml"])
            args.extend(["--profile", "ia", "config", "--format", "json"])
            result = subprocess.check_output(args, cwd=tmp, env=env)
            services = json.loads(result)["services"]
            bindings = [(service, p.get("host_ip"), p["published"], p["target"], p["protocol"])
                        for service, spec in services.items() for p in spec.get("ports", [])]
            assert bindings == [("servidor", host, port, 8080, "tcp")], (name, mode, bindings)
            if mode in ("amd", "vulkan", "cpu"):
                settings = services["ollama"]["environment"]
                assert settings["NVIDIA_VISIBLE_DEVICES"] == "void"
                assert settings["OLLAMA_VULKAN"] == ("1" if mode == "vulkan" else "0")
                if mode == "cpu":
                    assert settings["ROCR_VISIBLE_DEVICES"] == settings["CUDA_VISIBLE_DEVICES"] == "-1"
                    assert not services["ollama"].get("devices")
                else:
                    assert settings["OLLAMA_IGPU_ENABLE"] == "1"
                    assert "CUDA_VISIBLE_DEVICES" not in settings
                    assert "ROCR_VISIBLE_DEVICES" not in settings
        print("OK ·", name)
