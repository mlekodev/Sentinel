<div align="center">

<a href="README.md"><img src="../.github/assets/logo-128.png" alt="Sentinel" width="56"></a>

# Captcha

<sub>[Docs home](README.md) · [Configuration](configuration.md) · [Verification](verification.md) · [Captcha](captcha.md) · [Network filter](network-filter.md) · [In-game detection](detection.md) · [Commands](commands.md)</sub>

</div>

---

After the limbo checks pass, the player sees a picture on a map in their hand and types the answer in chat. Spaces in the answer are ignored. With the default `captcha.mode: ALWAYS`, every join shows a captcha.

## Families

Each challenge is drawn at random from the families listed in `captcha.families`.

| Id | What the player sees | What they type |
|---|---|---|
| `glyphs` | Distorted letters and digits with a short task, for example "type only the red ones" or "type the digits, right to left". | The characters the task asks for. |
| `temporal` | An animation: each character is visible for a moment only, never more than half of them at once. Lines under each slot show how many there are. A task like the one above is added. | The characters the task asks for. |
| `counting` | Coloured shapes and two questions, for example "how many red triangles, how many blue circles". | Both numbers, for example `35`. |
| `rotation` | Six labelled pictures of one object (houses, trees or arrows). One to three stand straight; the rest are tilted to the side. | The letters of the straight pictures. |

A task is never plain "type everything left to right". The characters used avoid easily confused pairs (no `0`/`O`, `1`/`I`, `5`/`S` and similar), and all texts are written to be understood by a child.

To turn a family off, remove it from `captcha.families`.

## Why it is hard to train a solver

A model trained on captchas from one place should not work anywhere else, and not for long:

- **Random per player.** Every challenge draws its own family, task, characters, colours, layout and distortion.
- **Secret, rotating style.** The look of the characters, colours and noise comes from a secret seed. It is random, kept only in memory, and replaced every `captcha.seed-rotation-minutes` (default 60), at every restart and at the start of every attack. A set of captchas collected and labelled from your server stops matching once the seed changes. A captcha a player is already solving is not affected.
- **Different on every server.** Each server has its own seeds, so captchas collected on one server do not match another.
- **Tasks, not just text.** Reading the characters is not enough; the solver must also understand the task, count, or judge which picture stands upright.
- **Animation.** In `temporal` no single frame holds the whole answer, and each frame carries its own noise, so stacking frames also stacks the noise.

## Settings

| Option | Default | Meaning |
|---|---|---|
| `mode` | `ALWAYS` | `ALWAYS`, `SUSPICIOUS`, `ATTACK` or `NEVER`. See [configuration.md](configuration.md#captcha). |
| `attempts` | `3` | Wrong answers allowed. A new challenge is shown after each wrong answer. |
| `timeout-seconds` | `45` | Time allowed to answer. |
| `min-difficulty` | `1.0` | `1.0` always uses the hardest settings that a person can still read. |

The captcha is shown in the server language (`default-language`). Bundled languages are Polish (`pl_PL`, the default) and English (`en_US`).

---

<div align="center">

<sub>← [Verification](verification.md) · [Docs home](README.md) · [Network filter](network-filter.md) →</sub>

<sub>Need help? [Discord](https://discord.gg/getsentinel) · [getsentinel.xyz](https://getsentinel.xyz/)</sub>

</div>
