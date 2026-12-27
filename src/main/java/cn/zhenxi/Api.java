package cn.zhenxi;

import com.fasterxml.jackson.databind.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Api {

  private final JdbcTemplate db;
  private final Reports reports;
  private final Codec codec;

  Api(JdbcTemplate db, Reports reports, Codec codec) {
    this.db = db;
    this.reports = reports;
    this.codec = codec;
  }

  @GetMapping("/state")
  @Transactional(readOnly = true)
  public Map<?, ?> state(@RequestAttribute Access.User user) {
    boolean admin = "管理员".equals(user.role());
    return Map.of(
      "user",
      user,
      "events",
      reports.events(),
      "records",
      reports.list(Map.of(), true),
      "days",
      reports.days(),
      "logs",
      admin
        ? db.queryForList("select * from logs order by id desc limit 100")
        : List.of(),
      "users",
      admin ? db.queryForList("select name,role from users") : List.of()
    );
  }

  @PostMapping("/decode")
  Object decode(@RequestBody JsonNode body) {
    var codes = body.path("codes");
    if (!codes.isArray()) return codec.parse(body.path("code").textValue());
    if (codes.size() > 500) throw new IllegalArgumentException(
      "最多一次解析500条"
    );
    List<Object> result = new ArrayList<>();
    for (var code : codes) {
      try {
        result.add(codec.parse(code.textValue()));
      } catch (IllegalArgumentException e) {
        result.add(Map.of("code", code, "error", e.getMessage()));
      }
    }
    return result;
  }

  @GetMapping("/regions")
  Object regions(@RequestParam(defaultValue = "") String q) {
    q = q.strip();
    return q.matches("[0-9]{1,12}")
      ? db.queryForList(
          "select * from region where id like ? order by id limit 40",
          q + "%"
        )
      : db.queryForList(
          "select * from region where instr(name,?)>0 order by id limit 40",
          q
        );
  }

  @PostMapping("/events")
  Map<?, ?> event(@RequestBody JsonNode a) {
    String id = a.path("id").asText(),
      title = a.path("title").asText("");
    codec.parse(id + "1010101003");
    double lon = a.path("lon").asDouble(),
      lat = a.path("lat").asDouble(),
      mag = a.path("mag").asDouble(),
      depth = a.path("depth").asDouble();
    if (
      title.isBlank() ||
      List.of("lon", "lat", "mag", "depth")
        .stream()
        .anyMatch(
          k -> !a.path(k).isNumber() || !Double.isFinite(a.path(k).asDouble())
        ) ||
      Math.abs(lon) > 180 ||
      Math.abs(lat) > 90 ||
      mag < 0 ||
      mag > 10 ||
      depth < 0
    ) throw new IllegalArgumentException("请检查事件名称、经纬度、震级和深度");
    db.update(
      """
      insert into events(id,title,lon,lat,mag,depth) values(?,?,?,?,?,?) as incoming
      on duplicate key update title=incoming.title,lon=incoming.lon,lat=incoming.lat,
      mag=incoming.mag,depth=incoming.depth,demo=0
      """,
      id,
      title,
      lon,
      lat,
      mag,
      depth
    );
    return Map.of();
  }

  @DeleteMapping("/events/{id}")
  Map<?, ?> deleteEvent(@PathVariable String id) {
    db.update("delete from events where id=?", id);
    return Map.of();
  }

  @GetMapping("/records")
  Object records(@RequestParam Map<String, String> filters) {
    return reports.list(filters, false);
  }

  @PostMapping("/records")
  Object save(@RequestBody JsonNode body) {
    return Map.of("count", reports.batch(body));
  }

  @PatchMapping("/records/{id}")
  Object update(@PathVariable long id, @RequestBody JsonNode body) {
    int changed;
    if (body.has("archive")) {
      var a = body.get("archive");
      if (
        !a.isInt() || a.intValue() < 0 || a.intValue() > 1
      ) throw new IllegalArgumentException("归档参数无效");
      changed = db.update(
        "update reports set archive=?, stamp=if(?=0,?,stamp) where id=?",
        a.intValue(),
        a.intValue(),
        System.currentTimeMillis(),
        id
      );
    } else {
      String value = body.path("value").asText("");
      if (value.isBlank()) throw new IllegalArgumentException("缺少指标数据");
      changed = db.update(
        "update reports set value=?,demo=0 where id=? and file is null",
        value,
        id
      );
    }
    if (changed == 0) throw new IllegalArgumentException(
      "记录不存在或不可修改"
    );
    return Map.of();
  }

  @DeleteMapping("/records/{id}")
  Map<?, ?> delete(@PathVariable long id) {
    db.update("delete from reports where id=?", id);
    return Map.of();
  }

  @PostMapping("/policy")
  @Transactional
  public Map<?, ?> policy(@RequestBody JsonNode data) {
    var days = data.path("days");
    if (
      !days.isInt() || days.intValue() < 1 || days.intValue() > 36500
    ) throw new IllegalArgumentException("保留天数须为 1 到 36500 的整数");
    db.update("update settings set days=? where id=1", days.intValue());
    reports.expire();
    return Map.of();
  }

  @DeleteMapping("/purge")
  Object purge() {
    return Map.of("count", db.update("delete from reports where archive=1"));
  }

  @DeleteMapping("/demo")
  @Transactional
  public Map<?, ?> clearDemo() {
    db.update("delete from reports where demo=1");
    db.update(
      "delete from events where demo=1 and id not in (select event_id from reports)"
    );
    return Map.of();
  }
}
