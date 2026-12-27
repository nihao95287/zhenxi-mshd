package cn.zhenxi;

import com.fasterxml.jackson.databind.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.core.io.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@DependsOnDatabaseInitialization
class Bootstrap {

  Bootstrap(
    JdbcTemplate db,
    TransactionTemplate tx,
    ObjectMapper mapper,
    @Value("${zx.snapshot}") Resource snapshot
  ) throws IOException {
    if (db.queryForObject("select count(*) from region", Integer.class) == 0) {
      try (
        var in = new BufferedReader(
          new InputStreamReader(
            new GZIPInputStream(
              new ClassPathResource("regions.tsv.gz").getInputStream()
            ),
            StandardCharsets.UTF_8
          )
        )
      ) {
        tx.executeWithoutResult(status -> {
          List<Object[]> batch = new ArrayList<>();
          in
            .lines()
            .forEach(line -> {
              batch.add(
                new Object[] { line.substring(0, 12), line.substring(13) }
              );
              if (batch.size() == 3000) flush(db, batch);
            });
          if (!batch.isEmpty()) flush(db, batch);
        });
      }
    }
    if (
      db.queryForObject("select count(*) from settings", Integer.class) > 0
    ) return;
    boolean demo = !snapshot.exists() || !snapshot.isFile();
    if (demo) snapshot = new ClassPathResource("demo.json");
    JsonNode data;
    try (var in = snapshot.getInputStream()) {
      data = mapper.readTree(in);
    }
    long shift = demo
      ? System.currentTimeMillis() -
        data.get("reports").get(0).get("stamp").asLong()
      : 0;
    tx.executeWithoutResult(status -> {
      db.update(
        "insert into settings(days) values(?)",
        data.at("/settings/0/days").asInt()
      );
      if (demo) db.update(
        "insert into users values(?,?,?)",
        "admin",
        Access.hash("admin", "Zhenxi2026"),
        "管理员"
      );
      for (var u : data.get("users"))
        db.update(
          "insert into users values(?,?,?)",
          text(u, "name"),
          text(u, "hash"),
          text(u, "role")
        );
      for (var e : data.get("events"))
        db.update(
          "insert into events values(?,?,?,?,?,?,?)",
          text(e, "id"),
          text(e, "title"),
          number(e, "lon"),
          number(e, "lat"),
          number(e, "mag"),
          number(e, "depth"),
          e.get("demo").asInt()
        );
      for (var r : data.get("reports")) {
        String code = text(r, "code");
        db.update(
          "insert into reports(id,code,event_id,value,stamp,archive,file,demo) values(?,?,?,?,?,?,?,?)",
          r.get("id").asLong(),
          code,
          code.substring(0, 26),
          text(r, "value"),
          shift + r.get("stamp").asLong(),
          r.get("archive").asInt(),
          r.get("file").isNull()
            ? null
            : Base64.getDecoder().decode(text(r, "file")),
          r.get("demo").asInt()
        );
      }
      for (var l : data.get("logs"))
        db.update(
          "insert into logs values(?,?,?,?)",
          l.get("id").asLong(),
          l.get("stamp").asLong(),
          text(l, "user"),
          text(l, "action")
        );
    });
  }

  private static String text(JsonNode row, String key) {
    return row.get(key).asText();
  }

  private static Double number(JsonNode row, String key) {
    return row.get(key).isNull() ? null : row.get(key).asDouble();
  }

  private static void flush(JdbcTemplate db, List<Object[]> batch) {
    db.batchUpdate("insert into region(id,name) values(?,?)", batch);
    batch.clear();
  }
}
