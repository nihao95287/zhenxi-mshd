package cn.zhenxi;

import com.fasterxml.jackson.databind.*;
import java.io.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class Codec {

  final JsonNode dictionary;
  final JdbcTemplate db;
  static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern(
    "uuuuMMddHHmmss"
  ).withResolverStyle(ResolverStyle.STRICT);

  Codec(ObjectMapper mapper, JdbcTemplate db) throws IOException {
    this.db = db;
    try (
      var input = new ClassPathResource("dictionary.json").getInputStream()
    ) {
      dictionary = mapper.readTree(input);
    }
  }

  Map<String, Object> parse(String code) {
    check(code);
    var names = db.queryForList(
      "select name from region where id=?",
      String.class,
      code.substring(0, 12)
    );
    if (names.isEmpty()) throw new IllegalArgumentException(
      "行政区划表中无此地区"
    );
    return fields(code, names.get(0));
  }

  private void check(String code) {
    if (
      code == null || !code.matches("[0-9]{36}")
    ) throw new IllegalArgumentException("编码须为 36 位数字文本");
  }

  Map<String, Object> fields(String code, String name) {
    check(code);
    String date;
    try {
      date = LocalDateTime.parse(code.substring(12, 26), TIME).format(
        DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
      );
    } catch (DateTimeException e) {
      throw new IllegalArgumentException("震情日期或时间不合法");
    }
    int group = code.charAt(30) - '1';
    String source = dictionary
      .path("sources")
      .path(code.substring(26, 29))
      .asText();
    String carrier = dictionary
      .path("carriers")
      .path(code.charAt(29) - '0')
      .asText();
    String category = dictionary
      .path("sub")
      .path(group)
      .path(Integer.parseInt(code.substring(31, 33)) - 1)
      .asText();
    String indicator = dictionary
      .path("indicators")
      .path(group)
      .path(Integer.parseInt(code.substring(33)) - 1)
      .asText();
    if (
      source.isEmpty() ||
      carrier.isEmpty() ||
      category.isEmpty() ||
      indicator.isEmpty()
    ) throw new IllegalArgumentException("来源、载体或灾情指标编码无效");
    return Map.of(
      "code",
      code,
      "event",
      code.substring(0, 26),
      "region",
      code.substring(0, 12),
      "name",
      name,
      "date",
      date,
      "source",
      source,
      "carrier",
      carrier,
      "group",
      dictionary.get("groups").get(group).asText(),
      "category",
      category,
      "indicator",
      indicator
    );
  }
}
