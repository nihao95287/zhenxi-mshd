package cn.zhenxi;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bouncycastle.crypto.generators.SCrypt;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;

@RestController
@RequestMapping("/api")
class Access implements HandlerInterceptor, WebMvcConfigurer {

  record User(String name, String role, long until) {}

  final Map<String, User> sessions = new ConcurrentHashMap<>();
  final JdbcTemplate db;
  final SecureRandom random = new SecureRandom();

  Access(JdbcTemplate db) {
    this.db = db;
  }

  static String hash(String name, String password) {
    byte[] result = SCrypt.generate(
      password.getBytes(StandardCharsets.UTF_8),
      ("mshd2:" + name).getBytes(StandardCharsets.UTF_8),
      16384,
      8,
      1,
      32
    );
    return HexFormat.of().formatHex(result);
  }

  @Override
  public void addInterceptors(InterceptorRegistry r) {
    r.addInterceptor(this).addPathPatterns("/api/**");
  }

  @Override
  public boolean preHandle(
    HttpServletRequest q,
    HttpServletResponse r,
    Object handler
  ) {
    r.setHeader("Cache-Control", "no-store");
    String origin = q.getHeader("Origin");
    if (
      origin != null &&
      !origin.matches("http://(127[.]0[.]0[.]1|localhost)(:[0-9]+)?")
    ) throw new SecurityException("拒绝跨站请求");
    String key = "";
    if (q.getCookies() != null) for (Cookie c : q.getCookies())
      if ("zx".equals(c.getName())) key = c.getValue();
    String header = q.getHeader("Authorization");
    if (header != null && header.startsWith("Bearer ")) key = header.substring(
      7
    );
    sessions.values().removeIf(u -> u.until() < System.currentTimeMillis());
    User user = sessions.getOrDefault(key, new User("访客", "只读", 0));
    q.setAttribute("user", user);
    q.setAttribute("key", key);
    String path = (String) q.getAttribute(
      HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE
    );
    if (
      "GET".equals(q.getMethod()) ||
      Set.of("/api/login", "/api/logout", "/api/decode").contains(path)
    ) return true;
    if ("只读".equals(user.role())) throw new SecurityException(
      "请先登录管理账号"
    );
    if (
      !"管理员".equals(user.role()) &&
      ("DELETE".equals(q.getMethod()) ||
        Set.of("/api/users", "/api/policy").contains(path))
    ) throw new SecurityException("仅管理员可操作");
    q.setAttribute("audit", true);
    return true;
  }

  @Override
  public void afterCompletion(
    HttpServletRequest q,
    HttpServletResponse r,
    Object handler,
    Exception e
  ) {
    if (
      q.getAttribute("audit") != null && r.getStatus() < 300 && e == null
    ) db.update(
      "insert into logs(stamp,user,action) values(?,?,?)",
      System.currentTimeMillis(),
      ((User) q.getAttribute("user")).name(),
      q.getMethod() + " " + q.getRequestURI().substring(4)
    );
  }

  @PostMapping("/login")
  Map<?, ?> login(@RequestBody JsonNode body, HttpServletResponse response) {
    String name = body.path("name").asText("");
    var found = db.queryForList(
      "select hash,role from users where name=?",
      name
    );
    if (
      found.isEmpty() ||
      !MessageDigest.isEqual(
        hash(name, body.path("password").asText("")).getBytes(
          StandardCharsets.UTF_8
        ),
        found.get(0).get("hash").toString().getBytes(StandardCharsets.UTF_8)
      )
    ) throw new IllegalArgumentException("账号或密码错误");
    String role = found.get(0).get("role").toString();
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String token = HexFormat.of().formatHex(bytes);
    sessions.put(
      token,
      new User(name, role, System.currentTimeMillis() + 86400000)
    );
    response.addHeader(
      "Set-Cookie",
      "zx=" + token + "; Path=/; HttpOnly; SameSite=Strict"
    );
    return Map.of("token", token, "role", role);
  }

  @PostMapping("/logout")
  Map<?, ?> logout(@RequestAttribute String key, HttpServletResponse response) {
    sessions.remove(key);
    response.addHeader(
      "Set-Cookie",
      "zx=; Max-Age=0; Path=/; HttpOnly; SameSite=Strict"
    );
    return Map.of();
  }

  @PostMapping("/users")
  Map<?, ?> create(@RequestBody JsonNode body) {
    String name = body.path("name").asText(""),
      pass = body.path("password").asText(""),
      role = body.path("role").asText("");
    if (
      name.isBlank() ||
      name.equals("访客") ||
      pass.length() < 8 ||
      !Set.of("管理员", "录入员", "只读").contains(role)
    ) throw new IllegalArgumentException("账号、角色或密码不符合要求");
    db.update("insert into users values(?,?,?)", name, hash(name, pass), role);
    return Map.of();
  }

  @DeleteMapping("/users/{name}")
  Map<?, ?> remove(@PathVariable String name, @RequestAttribute User user) {
    if (
      "admin".equals(name.strip()) || name.strip().equals(user.name())
    ) throw new IllegalArgumentException("不能删除内置或当前账号");
    db.update("delete from users where name=?", name);
    sessions.values().removeIf(u -> u.name().equals(name));
    return Map.of();
  }
}
