# Motion

Animation explains what changed. If it does not, leave it out.

| Moment | Duration | Feel |
|---|---|---|
| Press feedback | 100 ms | instant |
| Tab or panel change | 200 to 250 ms | ease out |
| Run button: idle, running, done | 250 ms per change | spring, little bounce |
| Test rows appearing | 220 ms each, 90 ms apart | slide up and fade |
| Failure | 300 ms | one soft horizontal shake |
| Success | 1200 ms at most | celebration, skippable by tapping |
| A locked node opens | 900 ms, after the solved one blooms | the padlock rattles and opens |
| A new act opens | 3500 ms, once per act, skippable by tapping | full screen |
| Every challenge solved | 4500 ms, skippable by tapping | full screen |
| A boss mission is solved | 2900 ms, skippable by tapping | full screen |
| A story transmission | 28 ms a letter, its scene 2400 ms, skippable by tapping | typed in a terminal |

## Rules
- Never block input while something animates.
- Animate position, scale and opacity; avoid animating layout size on every frame.
- No endless animation while the user is typing code, except the cursor.
- Reduced motion (system animator scale 0 or the app setting): no movement, only instant changes or short fades. Nothing may depend on an animation to be understood.

## In Compose
Use `animate*AsState`, `updateTransition`, `AnimatedVisibility`, `AnimatedContent`, `Animatable` and `Canvas`. No animation libraries unless the user approves one.
