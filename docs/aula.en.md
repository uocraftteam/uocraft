# The classroom

![Computers on a row of tables](img/aula.png)

## Green Seminar Table

Tables placed in a row and **facing the same way** join into a bench and lose their inner legs. They are mined faster with an axe.

**Recipe** (makes 3): 1 green dye, 2 planks of any wood and 4 iron ingots.

![Table recipe: plank, green dye and plank on top; two iron ingots on each side below](img/recetas/green_seminar_table.png)

## Computer

The block is the tower. Right-click it with a peripheral to install it. An empty hand takes them out, unless it already has **all three**: then the click opens the operating system, and you have to **sneak** to take them out.

On a table, the tower stays on top until you install the monitor; then it moves below the tabletop. If you break the table, the computer drops as an item together with its peripherals.

### What the screen means

| Screen | Meaning |
|---|---|
| Black | The keyboard or the mouse is missing |
| Yellow triangle | No network |
| Blue desktop | Connected to a server |

### Recipes

**Computer:** 2 gold ingots, 1 block of redstone and 3 iron ingots.

![Computer recipe](img/recetas/computer.png)

**Keyboard:** 2 iron ingots, 1 dried kelp, 2 gold ingots and 1 redstone dust.

![Keyboard recipe](img/recetas/keyboard.png)

**Mouse:** 1 dried kelp, 1 iron ingot, 1 redstone dust and 1 gold ingot.

![Mouse recipe](img/recetas/mouse.png)

**Monitor:** 3 dried kelp, 3 iron ingots and 1 redstone dust.

![Monitor recipe](img/recetas/monitor.png)

## The operating system

A desktop with windows, Unix style. **Esc** closes it. Drag windows by their title, resize them from the edges or corners, and minimize or maximize them (also by double-clicking the title). When you open the computer again they are where you left them.

- **Terminal** (up to 4): `help` lists the commands and `man command` explains each one. There are files and folders, pipes `|`, redirections `>` and `>>`, variables, `if`, `while`, `for`, `case`, functions, `$((...))`, `$(...)` and background jobs with `&`.
- **Editor**: write `.sh` scripts with colours; a line with a syntax error is marked in red.
- **Files**: open, create, rename, copy, move and delete (asks to confirm).
- **Processes**: see and end programs.
- **Programs**: the library of the server.

| Keys | What they do |
|---|---|
| **Tab** (terminal) | Completes commands and paths; lists them if there are several |
| **Ctrl+C** / **Ctrl+D** | Stops what is running / ends the input |
| **Ctrl+L**, **Ctrl+A**, **Ctrl+E** | Clears, goes to the start or the end of the line |
| **Ctrl+Shift+C** / **Ctrl+Shift+V** | Copies what the mouse selected / pastes (terminal) |
| **Ctrl+C**, **X**, **V**, **A** (editor) | Copy, cut, paste and select all |
| **Ctrl+Z** / **Ctrl+Y** (editor) | Undo and redo |
| **Ctrl+S** / **Ctrl+R** (editor) | Save / save and run |

What you write in `/etc/rc.local` runs every time the computer is loaded. Programs only advance while their part of the world is loaded and do not survive leaving the world. A computer keeps running even if you take out its monitor, keyboard or mouse.

The disk is kept if you break the computer, in any game mode: the item remembers it and it comes back when placed. The world keeps at most 256 disks of computers and servers that are not placed.

### Writing scripts

```sh
greet() {
  local who=${1:-world}
  echo "hello $who"
}
case $(sensor weather) in
  rain|thunder) greet umbrella ;;
  *) greet ;;
esac
```

### Network, redstone and sensors

| Command | What it does |
|---|---|
| `hosts` | Lists the computers on the network |
| `hostname name` | Renames the computer |
| `send host 7 hello` | Sends a message to port 7 (`all` for everybody) |
| `recv 7` | Waits for a message on port 7 (`-s` tells who sent it) |
| `redstone get back` | Reads the signal on a side |
| `redstone set back 15` | Emits a signal (0 to 15) |
| `sensor` | Time, weather, light and how many players are within 8 blocks |
| `beep 12` | Plays a note (0 to 24), at most twice a second |

The sides are `front`, `back`, `left`, `right`, `top`, `bottom` (as seen by whoever looks at the screen) and `north`, `south`, `east`, `west`.

### Scheduled tasks

Each line of `/etc/crontab` is `every SECONDS command` or `at HH:MM command` (time of the world). What they print goes to `/tmp/cron.log`. There are 8 lines at most.

```sh
echo 'at 09:00 sh /usr/share/examples/bell.sh' > /etc/crontab
```

### Sharing programs

The computers of one server share a library: the **Programs** window or the `pkg` command.

| Command | What it does |
|---|---|
| `pkg list` | What is published |
| `pkg publish greet.sh says hello` | Publishes or updates a script, with its description |
| `pkg install greet` | Copies it to `~/bin`; then run it by typing `greet` |
| `pkg remove greet` | Removes it from the library |

Installing never runs anything. Only the computer that published a program can update or remove it. The library holds 32 programs of 4 KB, 8 per computer.

### Examples

In `/usr/share/examples`: `chat.sh`, `switch.sh` (a remote redstone switch), `clock.sh` (a clock), `bell.sh` (school bell), `night.sh` (a light that turns on at night) and `welcome.sh` (greets whoever comes close).

### Limits

Each file holds 8 KB, each disk 128 files and 64 KB, and each computer 16 processes and 32 functions. An endless loop only slows itself down.

## Server

!!! note "Creative only"
    The server has no recipe yet.

A computer has network if one of these is true:

- You linked it with a **network card**.
- There is a server **right behind** it, on the far side of the screen.
- It is on a table, and **some table of its row has a server next to it**.

So a single server at the end of a bench connects all its computers. If a table is turned, the row ends there.

Only computers joined to the **same** server see each other. If several conditions hold, the card wins, then the server behind, then the one by the table. If you break the server the links are lost, but the item keeps its programs and messages for when you place it again.

### Network card

Connects computers without cables, up to **64 blocks** away in the same dimension. Right-click a server with it so that it remembers it, then each computer. Using it again on a linked computer unlinks it; sneaking and pointing at the air makes the card forget the server.

**Recipe:** on top, gold ingot, redstone dust and gold ingot; below, 3 iron ingots.
