package mx.atlas;

import jakarta.servlet.http.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;

/** La identidad se deduce de la sesión y del vínculo único creado por Administración. */
@Configuration
public class Acceso implements WebMvcConfigurer {
  private final JdbcClient db;
  public Acceso(JdbcClient db) { this.db = db; }

  @Override public void addInterceptors(InterceptorRegistry interceptors) {
    interceptors.addInterceptor(new HandlerInterceptor() {
      @Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                                         Object handler) throws Exception {
        var principal = request.getUserPrincipal();
        if (principal == null && request.getHeader("Authorization") != null) {
          response.sendError(401);
          return false;
        }
        int lector = principal == null ? 0 :
          db.sql("""
            SELECT p.lumina_id FROM patron p JOIN staff_user u ON u.patron_id=p.id
             WHERE p.active AND u.active AND u.username=? AND EXISTS
               (SELECT 1 FROM staff_role r WHERE r.user_id=u.id AND r.role IN ('QUERY','ADMIN'))
            """).param(principal.getName()).query(Integer.class).optional().orElse(0);
        if (lector == 0 && !request.getMethod().equals("GET")) {
          response.sendError(principal==null ? 401 : 403);
          return false;
        }
        request.setAttribute("lector",lector);
        return true;
      }
    }).addPathPatterns("/api/lumina/yo/**");
  }

  @Override public void addViewControllers(ViewControllerRegistry registry) {
    for (String m : "consultas analisis administracion adquisiciones inventario prestamos servicios repositorio opac".split(" ")) {
      registry.addRedirectViewController("/"+m,"/"+m+"/");
      registry.addViewController("/"+m+"/").setViewName("forward:/"+m+"/index.html");
    }
  }
}
