package cn.zhenxi;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.apache.commons.csv.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
class Exchange {

  private final JdbcTemplate db;
  private final Reports reports;

  Exchange(JdbcTemplate db, Reports reports) {
    this.db = db;
    this.reports = reports;
  }

  private static final List<Set<String>> EXTENSIONS = List.of(
    Set.of(),
    Set.of("jpg", "jpeg", "png", "gif", "webp"),
    Set.of("wav", "mp3", "m4a"),
    Set.of("mp4", "webm"),
    Set.of("pdf", "txt")
  );

  private class Batch {

    int count;
    List<String> errors = new ArrayList<>();

    void add(String label, String code, String value, byte[] file) {
      try {
        reports.save(code, value, file);
        count++;
      } catch (IllegalArgumentException e) {
        errors.add(label + " " + e.getMessage());
      }
    }

    void row(String label, long index, String code, String value) {
      code = code.strip();
      if (index == 1 && code.matches("(?i)id|编码|灾情编码|一体化编码")) return;
      add(label + " 第" + index + "行", code, value, null);
    }

    void spreadsheet(MultipartFile part) throws IOException {
      try (
        var input = part.getInputStream();
        var book = WorkbookFactory.create(input)
      ) {
        var formatter = new DataFormatter(Locale.CHINA);
        for (Sheet sheet : book)
          for (Row row : sheet) {
            row(
              sheet.getSheetName(),
              row.getRowNum() + 1,
              formatter.formatCellValue(row.getCell(0)),
              formatter.formatCellValue(row.getCell(1))
            );
          }
      }
    }

    void csv(MultipartFile part) throws IOException {
      try (
        var reader = new BufferedReader(
          new InputStreamReader(part.getInputStream(), StandardCharsets.UTF_8)
        )
      ) {
        reader.mark(1);
        if (reader.read() != 0xfeff) reader.reset();
        try (var values = CSVFormat.DEFAULT.parse(reader)) {
          for (CSVRecord r : values)
            row(
              part.getOriginalFilename(),
              r.getRecordNumber(),
              r.get(0),
              r.size() > 1 ? r.get(1) : ""
            );
        }
      }
    }

    void read(MultipartFile part) throws IOException {
      String name = Objects.toString(part.getOriginalFilename(), "");
      int sep = name.lastIndexOf('.');
      String ext = name.substring(sep + 1).toLowerCase(Locale.ROOT);
      if (ext.equals("csv")) csv(part);
      else if (ext.equals("xls") || ext.equals("xlsx")) spreadsheet(part);
      else if (
        sep == 36 &&
        name.matches("[0-9]{29}[1-4][0-9]{6}[.][a-zA-Z0-9]+") &&
        EXTENSIONS.get(name.charAt(29) - '0').contains(ext)
      ) add(
        name,
        name.substring(0, 36),
        name.substring(0, 37) + ext,
        part.getBytes()
      );
      else errors.add(name + " 文件格式与载体不匹配");
    }
  }

  @PostMapping("/import")
  @Transactional(rollbackFor = Exception.class)
  public Object upload(@RequestParam("files") MultipartFile[] files)
    throws IOException {
    if (files.length > 20) throw new IllegalArgumentException(
      "单次最多 20 个文件"
    );
    Batch batch = new Batch();
    for (var part : files) batch.read(part);
    return Map.of("count", batch.count, "errors", batch.errors);
  }

  @GetMapping("/file/{id}")
  ResponseEntity<byte[]> file(@PathVariable long id) {
    var rows = db.queryForList(
      "select value,file from reports where id=? and file is not null",
      id
    );
    if (rows.isEmpty()) return ResponseEntity.notFound().build();
    var row = rows.get(0);
    var type = MediaTypeFactory.getMediaType(
      row.get("value").toString()
    ).orElse(MediaType.APPLICATION_OCTET_STREAM);
    return ResponseEntity.ok()
      .header("X-Content-Type-Options", "nosniff")
      .contentType(type)
      .body((byte[]) row.get("file"));
  }

  private void write(Sheet s, List<String> values) {
    Row row = s.createRow(s.getPhysicalNumberOfRows());
    for (int i = 0; i < values.size(); i++) row
      .createCell(i, CellType.STRING)
      .setCellValue(values.get(i));
  }

  @GetMapping("/export")
  ResponseEntity<byte[]> export(
    @RequestParam(defaultValue = "") String template,
    @RequestParam(defaultValue = "") String event
  ) throws IOException {
    try (
      var book = new XSSFWorkbook();
      var bytes = new ByteArrayOutputStream()
    ) {
      Sheet s = book.createSheet("灾情");
      write(
        s,
        List.of(
          "ID",
          "灾情指标数据",
          "地区",
          "地震时间",
          "来源",
          "载体",
          "大类",
          "子类",
          "指标"
        )
      );
      int[] widths = { 42, 26, 52, 24, 26, 12, 22, 20, 22 };
      for (int i = 0; i < widths.length; i++) s.setColumnWidth(
        i,
        widths[i] * 256
      );
      if (!template.isBlank()) write(
        s,
        List.of("632626200206202105220204001010302001", "500 平方米")
      );
      else for (var a : reports.list(Map.of("event", event), false))
        write(
          s,
          List.of(
            "code",
            "value",
            "name",
            "date",
            "source",
            "carrier",
            "group",
            "category",
            "indicator"
          )
            .stream()
            .map(k -> String.valueOf(a.get(k)))
            .toList()
        );
      book.write(bytes);
      return ResponseEntity.ok()
        .header("Content-Disposition", "attachment; filename=reports.xlsx")
        .contentType(
          MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
          )
        )
        .body(bytes.toByteArray());
    }
  }
}
