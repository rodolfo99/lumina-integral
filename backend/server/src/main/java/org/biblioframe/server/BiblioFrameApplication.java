package org.biblioframe.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(
    scanBasePackages = {"org.biblioframe","mx.atlas"},
    exclude =
        org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration
            .class)
@EnableScheduling
public class BiblioFrameApplication {
  public static void main(String[] args) throws Exception {
    if (args.length>0 && args[0].equals("portadas")) {
      mx.atlas.Portadas.ejecutar(args);
      return;
    }
    if (args.length>0 && args[0].equals("probar-ia")) {
      mx.atlas.PruebaMotor.ejecutar();
      return;
    }
    SpringApplication.run(BiblioFrameApplication.class, args);
  }
}
