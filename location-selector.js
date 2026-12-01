const geocoder = "https://photon.komoot.io";

async function lookup(path, params) {
  const url = new URL(path, geocoder);
  for (const [key, value] of Object.entries(params)) {
    for (const item of Array.isArray(value) ? value : [value]) url.searchParams.append(key, item);
  }
  url.searchParams.set("lang", "en");
  const response = await fetch(url, { signal: AbortSignal.timeout(15000) });
  if (!response.ok) throw new Error("Location lookup is unavailable.");
  const { features } = await response.json();
  return features.map(({ properties, geometry }) => ({ ...properties, coordinates: geometry?.coordinates })).filter(place => place?.countrycode?.toUpperCase() === "IN");
}

export async function searchLocations(query) {
  const matches = await lookup("/api/", { q: query, countrycode: "IN", ...(/^\d{6}$/.test(query) ? {} : { layer: ["city", "district", "locality"] }), limit: 12 });
  const unique = new Map();
  for (const place of matches) {
    const name = place.name || place.locality || place.district || place.city;
    if (!name) continue;
    const context = [...new Set([place.district, place.city, place.county, place.state])]
      .filter(part => part && part.toLowerCase() !== name.toLowerCase()).join(", ");
    const [longitude, latitude] = place.coordinates ?? [];
    if (Number.isFinite(latitude) && Number.isFinite(longitude)) unique.set(name + "|" + context, { name, context, latitude, longitude });
  }
  return [...unique.values()];
}

function devicePosition(geolocation, highAccuracy) {
  return new Promise((resolve, reject) => geolocation.getCurrentPosition(resolve, reject, {
    enableHighAccuracy: highAccuracy,
    timeout: highAccuracy ? 12000 : 8000,
    maximumAge: highAccuracy ? 0 : 60000
  }));
}

export async function currentLocality(geolocation = navigator.geolocation, retry = true) {
  if (!geolocation) throw new Error("This browser cannot access device location. Search by area or PIN code.");
  let coords;
  try {
    try {
      ({ coords } = await devicePosition(geolocation, false));
    } catch (error) {
      if (!retry || ![2, 3].includes(error.code)) throw error;
      ({ coords } = await devicePosition(geolocation, true));
    }
  } catch (error) {
    const messages = {
      1: "Location access is blocked. Allow it for BANR in your browser settings, or search by area or PIN code.",
      2: "No location signal. Turn on device Location Services and try Chrome or Safari, or search by area or PIN code.",
      3: "Location took too long. Try again with Location Services on, or search by area or PIN code."
    };
    throw new Error(messages[error.code] || messages[2]);
  }
  const { latitude, longitude } = coords;
  let name;
  try {
    const matches = await lookup("/reverse", { lat: latitude, lon: longitude, limit: 5 });
    for (const level of ["locality", "district", "city"]) {
      name = matches.map(place => place[level] || (place.type === level && place.name)).find(Boolean);
      if (name) break;
    }
  } catch {
    // Nearby discovery still works with coordinates when reverse lookup fails.
  }
  return { name: name || "Current Location", latitude, longitude };
}
