import { expect, it } from "vitest";
import { hslaToRgba } from "./motionColor";

it.each([
  [0, 100, 50, 255, 0, 0],
  [90, 100, 50, 128, 255, 0],
  [150, 100, 50, 0, 255, 128],
  [210, 50, 40, 51, 102, 153],
  [270, 100, 75, 191, 128, 255],
  [-30, 100, 50, 255, 0, 128],
  [480, 100, 50, 0, 255, 0],
  [360, 0, 50, 128, 128, 128],
])(
  "converts HSL(%i, %i%%, %i%%) and preserves alpha",
  (hue, saturation, lightness, red, green, blue) => {
    expect(hslaToRgba({ hue, saturation, lightness, alpha: 0.35 })).toEqual({
      red,
      green,
      blue,
      alpha: 0.35,
    });
  },
);
