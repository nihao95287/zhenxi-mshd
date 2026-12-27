// One-time export for the pre-Spring version. The Java service never opens SQLite.
import { DatabaseSync } from "node:sqlite";
import { writeFileSync } from "node:fs";

const db = new DatabaseSync("data/quakes.db", { readOnly: true });
db.exec("BEGIN");
const backup = {};
for (const name of ["settings", "users", "events", "reports", "logs"]) {
  backup[name] = db.prepare("select * from " + name).all();
}
db.exec("COMMIT");
for (const row of backup.reports)
  if (row.file) row.file = Buffer.from(row.file).toString("base64");
writeFileSync("data/legacy.json", JSON.stringify(backup));
