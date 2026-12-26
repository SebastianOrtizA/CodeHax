# Compose rules

## Structure
- Screens are stateless: `FooScreen(state: FooUiState, onEvent: (FooEvent) -> Unit)`. A ViewModel holds a `StateFlow`.
- Running player code goes through `Hax.compile` / `Hax.execute` on a background dispatcher, never on the main thread.
- Reusable pieces live in `:core:designsystem`; editor pieces in `:core:editor`; screens in `:feature:*`.

## Styling
- Colours, sizes and durations come from `design/tokens/tokens.json`. No hex values in UI code.
- Every screen has previews for its main states.

## Text
- No user-visible string outside resources. English and Spanish, both complete.

## Accessibility checklist
- [ ] Every control has a spoken label
- [ ] Touch targets at least 48 dp
- [ ] Contrast at least 4.5:1 for text (token test)
- [ ] Pass and fail use icon and word, not only colour
- [ ] Usable at 200% text size
- [ ] Reduced motion respected
- [ ] Results are announced when they appear

## Lessons from the first screen
- Unit and screenshot tests run on desktop Java. Always finish with a run on the emulator: Android's regular expressions are stricter, and that once crashed every error message.
- Text names are shared by the whole app: two modules with the same name silently replace each other, and screenshot tests cannot see it. Prefix them with the screen (`lesson_run`).
- Check short screens (landscape, keyboard open): the code needs the height.
- Code fields need the password keyboard type, or the keyboard capitalises and corrects what players type.
