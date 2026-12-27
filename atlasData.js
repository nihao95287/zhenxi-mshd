// Load only the regional boundaries that intersect the current viewport.
const store = new Map();
export function atlas(key) {
  if (!store.has(key))
    store.set(
      key,
      fetch("/atlas/" + key + ".json")
        .then((r) => {
          if (!r.ok) throw Error(key);
          return r.json();
        })
        .catch((e) => {
          store.delete(key);
          throw e;
        }),
    );
  return store.get(key);
}
export const point = (a) =>
  a?.lat != null && a?.lon != null ? [a.lat, a.lon] : null;
export const center = (a) =>
  a?.countyLon != null ? [a.countyLat, a.countyLon] : null;
export const geoPoint = (f) => f.properties.center?.slice().reverse();
export const colors = ["#df4736", "#db5547", "#d68620", "#007a98", "#8f59af"];
export function escapeHtml(text) {
  const el = document.createElement("span");
  el.textContent = text;
  return el.innerHTML;
}
