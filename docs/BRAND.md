# Aventura 3D: brand guidelines

How the name and the icon of Aventura 3D are drawn, colored and used: in the windows of the demos, in the documentation, and by those who write about the project.

<p align="center">
  <img src="brand/logo-light.png" alt="The Aventura 3D logo on a light background: the icon and the name" width="400">
  <img src="brand/logo-dark.png" alt="The Aventura 3D logo on a dark background" width="400">
</p>

## The idea

*Aventura* is the promise of a journey. A mountain stands by the sea under the sun, and its facets stay visible: they are the triangles that the engine draws. The scenery recalls the island of `TempleRuins` and the reliefs of `FractalLandscape`.

## The icon: two drawings

A drawing made for a large size becomes unreadable in a title bar, so the icon has two.

| Drawing | Sizes | What it shows | Source |
|---|---|---|---|
| Full | 48 pixels and above | Six facets, and the reflection of the sun on the water | [aventura-icon.svg](brand/aventura-icon.svg) |
| Simplified | Below 48 pixels | Two faces, a larger sun, no reflection | [aventura-icon-small.svg](brand/aventura-icon-small.svg) |

<p align="center">
  <img src="brand/guidelines.png" alt="The guidelines on one page: the logo, the two drawings of the icon, the rules and the colors" width="800">
</p>

The windows of the demos use the PNG files of `aventura-demos/src/main/resources/icon` (16, 24, 32, 48, 64, 128 and 256 pixels), given by the class `DemoIcon`. They are rendered from the two SVG files: change a drawing there first, then render the PNG files again.

## Colors

| Name | Color | Where |
|---|---|---|
| Upper sky | `#1F5F8F` | Top of the gradient of the sky |
| Lower sky | `#A9D3E3` | Bottom of the gradient of the sky |
| Sea | `#12405F` | The sea; the text on a light background |
| Sun | `#FFF1C2` | The sun |
| Reflection | `#FFE9A8` | The sun on the water |
| Stone 1 | `#FFF6E0` | Summit, in the light |
| Stone 2 | `#ECD8B2` | Flank, in the light |
| Stone 3 | `#D9BF94` | Foot, in the light |
| Stone 4 | `#A98562` | Ridge, in the shade |
| Stone 5 | `#8A6A50` | Flank, in the shade |
| Stone 6 | `#6F5443` | Far flank, in the shade |

The dark background of the logo is `#0A2131`, darker than the sea so that the icon stands out.

The simplified drawing uses the same sky, sea and sun, `#F3E3C3` for the face in the light and Stone 5 for the face in the shade.

## Typefaces

The name is set in [Marcellus](https://fonts.google.com/specimen/Marcellus), the texts in [IBM Plex Sans](https://fonts.google.com/specimen/IBM+Plex+Sans). Both are under the SIL Open Font License.

## Rules

Do:

- Keep a clear margin around the icon, one eighth of its side.
- Keep it at 16 pixels or more.
- Keep the rounded corners: a radius of 22 % of the side.
- Keep the sun on the left, and the light faces on the left.

Don't:

- Add a color to the mountain.
- Shrink the full drawing below 48 pixels.
- Flip, tilt or stretch the icon.
- Add an outline or a drop shadow.
- Write the name inside the icon.

## Use of the name and the logo

The [MIT License](../LICENSE.md) of Aventura covers its source code and its documentation. It does **not** cover the name "Aventura 3D", nor the logo and the icon: the files of `docs/brand` and of `aventura-demos/src/main/resources/icon`.

You may, without asking:

- use the name and the unmodified logo to refer to the project: an article, a talk, a course, a list of tools, "made with Aventura 3D";
- redistribute them, unmodified, inside unmodified copies of Aventura.

Please do not:

- use them as the name or the logo of your own product, or of a modified version of Aventura that you publish: give it its own name and its own icon;
- suggest that the project supports or endorses yours.

For any other use, open an issue on GitHub.
