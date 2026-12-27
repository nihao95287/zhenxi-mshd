package cn.zhenxi;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Reports {

  private final JdbcTemplate db;
  private final Codec codec;

  Reports(JdbcTemplate db, Codec codec, Bootstrap initialized) {
    this.db = db;
    this.codec = codec;
  }

  List<Map<String, Object>> list(Map<String, String> filters, boolean all) {
    StringBuilder sql = new StringBuilder(
      """
      select r.id,r.code,r.value,r.stamp,r.archive,if(r.file is null,0,1) as media,r.demo,d.name,l.lon as siteLon,l.lat as siteLat
      from reports r join region d on d.id=left(r.code,12) left join report_location l on l.report_id=r.id where 1=1
      """
    );
    List<Object> args = new ArrayList<>();
    if (!all) {
      sql.append(" and archive=?");
      args.add(Integer.parseInt(filters.getOrDefault("archive", "0")));
    }
    for (var key : Map.of(
      "event",
      "event_id",
      "region",
      "d.id",
      "code",
      "code"
    ).entrySet()) {
      String v = filters.get(key.getKey());
      if (v != null && !v.isBlank()) {
        sql.append(" and ").append(key.getValue()).append("=?");
        args.add(v);
      }
    }
    var rows = db.queryForList(
      sql + " order by stamp desc,r.id desc",
      args.toArray()
    );
    rows.forEach(row ->
      row.putAll(
        codec.fields((String) row.get("code"), (String) row.get("name"))
      )
    );
    String group = filters.getOrDefault("group", "");
    if (!group.isBlank()) rows.removeIf(row -> !group.equals(row.get("group")));
    return rows;
  }

  List<Map<String, Object>> events() {
    var rows = db.queryForList(
      "select e.*,d.name,c.lon as countyLon,c.lat as countyLat,a.label as county from events e join region d on d.id=left(e.id,12) join admin_area a on a.code=left(e.id,6) left join county_center c on c.code=a.code and c.label=a.label order by substr(e.id,13) desc"
    );
    rows.forEach(row ->
      row.putAll(
        codec.fields(row.get("id") + "1010101003", (String) row.get("name"))
      )
    );
    return rows;
  }

  @Transactional
  public int batch(JsonNode body) {
    if (body.isArray()) {
      for (JsonNode row : body)
        save(row.path("code").textValue(), row.path("value").asText(""), null);
      return body.size();
    }
    save(body.path("code").textValue(), body.path("value").asText(""), null);
    return 1;
  }

  public void save(String code, String value, byte[] file) {
    var a = codec.parse(code);
    if (value.isBlank()) throw new IllegalArgumentException("缺少指标数据");
    if (
      code.charAt(29) != '0' && file == null
    ) throw new IllegalArgumentException("请使用以编码命名的媒体文件上传");
    String title = Arrays.stream(a.get("name").toString().split(" "))
      .limit(3)
      .collect(Collectors.joining());
    db.update(
      "insert into events(id,title) values(?,?) on duplicate key update id=id",
      a.get("event"),
      title
    );
    db.update(
      "insert into reports(code,event_id,value,stamp,file) values(?,?,?,?,?)",
      code,
      a.get("event"),
      value,
      System.currentTimeMillis(),
      file
    );
  }

  int days() {
    return db.queryForObject(
      "select days from settings where id=1",
      Integer.class
    );
  }

  @Scheduled(fixedDelay = 3600000)
  @Transactional
  public void expire() {
    int n = db.update(
      "update reports set archive=1 where archive=0 and stamp<?",
      System.currentTimeMillis() - days() * 86400000L
    );
    if (n > 0) db.update(
      "insert into logs(stamp,user,action) values(?,?,?)",
      System.currentTimeMillis(),
      "系统",
      "自动归档 " + n + " 条"
    );
  }
}
