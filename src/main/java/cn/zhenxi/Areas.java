package cn.zhenxi;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Areas {

  private final JdbcTemplate db;
  private static final int[] LENGTH = { 2, 4, 6, 9, 12 };
  private static final String ADD =
    "insert into admin_area(code,parent_code,label,level_no,village_count) values(?,?,?,?,?)";

  Areas(JdbcTemplate db, Bootstrap catalog) {
    this.db = db;
  }

  // Each Excel column is a level. Preserve spaces in names and keep the legacy lookup intact.
  static void initialize(JdbcTemplate db, TransactionTemplate tx)
    throws IOException {
    boolean empty =
      db.queryForObject("select count(*) from region", Integer.class) == 0;
    if (
      db.queryForObject("select count(*) from admin_area", Integer.class) == 0
    ) {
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
          Map<String, Object[]> parents = new LinkedHashMap<>();
          List<Object[]> leaves = new ArrayList<>(),
            names = new ArrayList<>();
          in
            .lines()
            .forEach(line -> {
              String[] cols = line.split("\t", -1);
              String id = cols[0],
                parent = "";
              if (
                cols.length != 6 || !id.matches("[0-9]{12}")
              ) throw new IllegalStateException("区划格式错误");
              for (int i = 0; i < 5; i++) {
                String key = id.substring(0, LENGTH[i]);
                Object[] node = { key, parent, cols[i + 1], i + 1, 1 };
                if (i == 4) leaves.add(node);
                else {
                  Object[] first = parents.putIfAbsent(key, node);
                  if (first != null) {
                    if (
                      !first[2].equals(node[2])
                    ) throw new IllegalStateException("区划名称冲突 " + key);
                    first[4] = (Integer) first[4] + 1;
                  }
                }
                parent = key;
              }
              if (empty) names.add(
                new Object[] { id, line.substring(13).replace('\t', ' ') }
              );
              if (leaves.size() >= 3000) flush(db, leaves, names);
            });
          flush(db, leaves, names);
          db.batchUpdate(
            ADD,
            new ArrayList<>(parents.values()),
            2000,
            (ps, node) -> {
              for (int i = 0; i < node.length; i++) ps.setObject(
                i + 1,
                node[i]
              );
            }
          );
          if (
            db.queryForObject(
              "select count(*) from admin_area a join region r on r.id=a.code where a.level_no=5",
              Integer.class
            ) !=
            589096
          ) throw new IllegalStateException("区划字典与历史表不一致");
        });
      }
    }
    if (
      db.queryForObject("select count(*) from county_center", Integer.class) ==
      0
    ) {
      try (
        var in = new BufferedReader(
          new InputStreamReader(
            new ClassPathResource("centers.tsv").getInputStream(),
            StandardCharsets.UTF_8
          )
        )
      ) {
        var rows = in
          .lines()
          .map(line -> (Object[]) line.split("\t"))
          .toList();
        tx.executeWithoutResult(status ->
          db.batchUpdate(
            "insert into county_center(code,label,lon,lat) values(?,?,?,?)",
            rows
          )
        );
      }
    }
  }

  private static void flush(
    JdbcTemplate db,
    List<Object[]> leaves,
    List<Object[]> names
  ) {
    if (!names.isEmpty()) db.batchUpdate(
      "insert into region(id,name) values(?,?)",
      names
    );
    if (!leaves.isEmpty()) db.batchUpdate(ADD, leaves);
    leaves.clear();
    names.clear();
  }

  @GetMapping("/areas")
  Object children(@RequestParam(defaultValue = "") String parent) {
    if (
      !parent.matches("([0-9]{2}|[0-9]{4}|[0-9]{6}|[0-9]{9})?")
    ) throw new IllegalArgumentException("父级区划码不合法");
    return db.queryForList(
      """
      select a.code,a.label,a.village_count as villages,c.lon,c.lat
      from admin_area a left join county_center c on c.code=a.code and c.label=a.label
      where a.parent_code=? order by a.code
      """,
      parent
    );
  }

  @GetMapping("/areas/{id}")
  Object path(@PathVariable String id) {
    if (!id.matches("[0-9]{12}")) throw new IllegalArgumentException(
      "需要12位区划码"
    );
    return db.queryForList(
      "select code,label,level_no as tier from admin_area where code in (?,?,?,?,?) order by level_no",
      id.substring(0, 2),
      id.substring(0, 4),
      id.substring(0, 6),
      id.substring(0, 9),
      id
    );
  }

  @PutMapping("/records/{id}/location")
  Object locate(@PathVariable long id, @RequestBody JsonNode data) {
    if (data.path("clear").asBoolean(false)) {
      db.update("delete from report_location where report_id=?", id);
    } else {
      if (
        !data.path("lon").isNumber() ||
        !data.path("lat").isNumber() ||
        Math.abs(data.get("lon").asDouble()) > 180 ||
        Math.abs(data.get("lat").asDouble()) > 90
      ) throw new IllegalArgumentException("请填写有效的现场经纬度");
      db.update(
        "insert into report_location(report_id,lon,lat) values(?,?,?) as incoming on duplicate key update lon=incoming.lon,lat=incoming.lat",
        id,
        data.get("lon").asDouble(),
        data.get("lat").asDouble()
      );
    }
    return Map.of();
  }
}
