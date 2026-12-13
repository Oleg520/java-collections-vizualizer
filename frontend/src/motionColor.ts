// Independent HSL conversion for Motion's color mixer. Each 60° sector
// interpolates one channel between the minimum and maximum intensities.
export function hslaToRgba(color: {
  hue: number;
  saturation: number;
  lightness: number;
  alpha: number;
}) {
  const sector = (((color.hue % 360) + 360) % 360) / 60;
  const light = color.lightness / 100;
  const radius = (Math.min(light, 1 - light) * color.saturation) / 100;
  const high = light + radius;
  const low = light - radius;
  const ramp = low + 2 * radius * (1 - Math.abs((sector % 2) - 1));
  const channels = [high, ramp, low, low, ramp, high];
  const index = Math.floor(sector);
  const byte = (offset: number) =>
    Math.round(255 * channels[(index + offset) % 6]);

  return { red: byte(0), green: byte(4), blue: byte(2), alpha: color.alpha };
}
