package org.biblioframe.server;

import static org.biblioframe.core.Db.p;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.biblioframe.core.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class Bootstrap implements ApplicationRunner {
  private final Db db;
  private final PasswordEncoder encoder;
  private final JdbcTemplate jdbc;
  private final ZonaHoraria zona;
  private final String demoPassword;
  private final String username, password;
  private final boolean demo;

  public Bootstrap(
      Db db,
      PasswordEncoder encoder,
      JdbcTemplate jdbc, ZonaHoraria zona,
      @Value("${lumina.demo-password}") String demoPassword,
      @Value("${app.admin-user}") String username,
      @Value("${app.admin-password}") String password,
      @Value("${app.demo-data}") boolean demo) {
    this.db = db;
    this.encoder = encoder;
    this.jdbc = jdbc;
    this.zona = zona;
    this.demoPassword = demoPassword;
    this.username = username;
    this.password = password;
    this.demo = demo;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    zona.inicializar();
    if (db.count("SELECT count(*) FROM staff_user", p()) == 0) {
      if (password.length() < 12
          || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
          || !username.matches("[a-z0-9._-]{3,80}"))
        throw new IllegalStateException(
            "Configure ADMIN_USER válido y ADMIN_PASSWORD con 12 caracteres como mínimo y hasta 72"
                + " bytes.");
      UUID id = UUID.randomUUID();
      db.update(
          "INSERT INTO staff_user(id,username,display_name,password_hash) VALUES"
              + " (:id,:u,'Administrador',:h)",
          p("id", id, "u", username, "h", encoder.encode(password)));
      db.update("INSERT INTO staff_role(user_id,role) VALUES (:id,'ADMIN')", p("id", id));
    }
    if (db.count("SELECT count(*) FROM library", p()) == 0)
      db.update(
          "INSERT INTO library(id,code,name) VALUES (:id,'CENTRAL','Biblioteca Central')",
          p("id", UUID.randomUUID()));
    if (demo && db.count("SELECT count(*) FROM bf_work", p()) == 0
        && db.count("SELECT count(*) FROM patron", p()) == 0
        && db.count("SELECT count(*) FROM audit_log WHERE action='DEMO_INITIALIZED'",p()) == 0) seed();
  }

  private void seed() {
    if (demoPassword.length() < 12 || demoPassword.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)
      throw new IllegalStateException("DEMO_PASSWORD debe contener entre 12 caracteres y 72 bytes.");
    try {
      var file = new org.springframework.core.io.ClassPathResource("demo.sql");
      jdbc.execute(file.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    } catch (java.io.IOException e) {
      throw new IllegalStateException("No se pudo abrir el ejemplo de Lúmina.", e);
    }
    int numero = 0;
    for (String login : List.of("rodolfo", "sofia", "mateo", "invitado")) {
      var id = UUID.randomUUID();
      db.update("""
        INSERT INTO staff_user(id,username,display_name,password_hash,patron_id)
        SELECT :id,:login,full_name,:hash,id FROM patron WHERE lumina_id=:numero
        """, p("id",id,"login",login,"hash",encoder.encode(demoPassword),"numero",++numero));
      db.update("INSERT INTO staff_role VALUES(:id,'QUERY')",p("id",id));
    }
    db.audit("DEMO_INITIALIZED","Lúmina 1.5.0");
  }
}
