import { spawn, execFileSync } from "node:child_process";
import { readFileSync, mkdirSync } from "node:fs";
import { setTimeout as sleep } from "node:timers/promises";

// Only the local test account has access to these two reserved schemas.
export async function startTest(port) {
  const db = port === 3108 ? "zxui" : "zxtest";
  mkdirSync(".test-ui", { recursive: true });
  const password = readFileSync("data/test.properties", "utf8").match(
    /password=(\w+)/,
  )[1];
  const mysql = (sql) =>
    execFileSync(
      ".tools/mysql-8.4.6-winx64/bin/mysql.exe",
      ["--no-defaults", "-h127.0.0.1", "-P33306", "-uzxtest", "-N", "-e", sql],
      { env: { ...process.env, MYSQL_PWD: password }, encoding: "utf8" },
    );
  mysql(
    "CREATE DATABASE IF NOT EXISTS " +
      db +
      " CHARACTER SET utf8mb4 COLLATE utf8mb4_bin",
  );
  if (
    mysql(
      "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='" +
        db +
        "' AND table_name='settings'",
    ).trim() === "1"
  )
    mysql(
      "USE " +
        db +
        "; START TRANSACTION; DELETE FROM reports; DELETE FROM events; DELETE FROM users; DELETE FROM settings; DELETE FROM logs; COMMIT",
    );
  const proc = spawn(
    "java",
    [
      "-jar",
      "target/zhenxi.jar",
      "--server.port=" + port,
      "--spring.config.import=file:./data/test.properties",
      "--zx.snapshot=file:./.test-ui/no-snapshot",
      "--spring.datasource.url=jdbc:mysql://127.0.0.1:33306/" +
        db +
        "?rewriteBatchedStatements=true&tinyInt1isBit=false",
    ],
    { stdio: ["ignore", "pipe", "inherit"] },
  );
  let log = "";
  proc.stdout.on("data", (d) => {
    log += d;
    if (log.includes("ERROR")) process.stderr.write(d);
  });
  for (let n = 0; n < 240; n++) {
    if (proc.exitCode !== null) throw Error(log);
    if (log.includes("Started ZhenxiApplication")) return proc;
    await sleep(500);
  }
  proc.kill();
  throw Error("Spring Boot startup timed out");
}
