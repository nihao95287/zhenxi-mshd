// Vue and Spring Boot read the same MSHD 2.0 code tables.
import dictionary from "./src/main/resources/dictionary.json" with { type: "json" };
export const { sources, carriers, groups, sub, indicators, example } =
  dictionary;
