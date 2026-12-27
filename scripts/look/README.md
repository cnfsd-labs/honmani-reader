# Pictures of the screens, without a phone

Draws the shared screens (Books, Words, Progress, Settings …) at a phone's size on this computer, in seconds,
with the data of the test phone. The reader page and manga pages are Android views or need the phone's files:
check those on the phone.

1. `from-phone.sh` copies the test app's data (`app.honmani.reader.debug`) to `~/.cache/honmani-look`. Repeat when it is too old.
2. `look.sh <output folder> [--light] [--wide] [--large] [--build] <steps file>...`
   `--build` compiles first; `--wide` is the desktop layout, `--large` text at 200%. Every run starts from the same copied data.

Steps, one per line (`#` for a comment):

| Step | Does |
|---|---|
| `shot name` | writes `name.png` |
| `frames name 12 100` | 12 pictures, 100 ms of the app's clock apart, for animations |
| `tap Text`, `hold Text` | on the text or description, exact or contained; `Text#2` for the second |
| `tapxy 100,200`, `swipe x1,y1,x2,y2` | in pixels |
| `scroll 600` | content up by 600 dp, negative for down |
| `back`, `wait 500` | Escape or the back gesture; milliseconds |
| `texts` | lists what is on screen |
| `now` | as the first step: doesn't wait for the library to load |

Changes to the data first, by environment variable: `LOOK_SET="ui_animations=false accent=PINK"` (settings),
`LOOK_DEVICE="level_celebrated=12"` (device settings, here: a level-up at the start), `LOOK_SQL="UPDATE …"` (database).
