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

A desktop with windows, Unix style. **Esc** closes it.

- **Terminal** (up to 4): `help` lists the commands. There are files and folders, pipes `|`, redirections `>` and `>>`, variables, `if`, `while`, `for`, `$((...))`, `$(...)` and background jobs with `&`. **Ctrl+C** stops what is running and **Ctrl+D** ends the input.
- **Editor**: write `.sh` scripts, save them with **Ctrl+S** and run them.
- **Files** and **Processes**: browse the disk and end programs.

What you write in `/etc/rc.local` runs every time the computer is loaded. Programs only advance while their part of the world is loaded and do not survive leaving the world. The disk is saved, but it is lost if you break the computer.

### Network and redstone

| Command | What it does |
|---|---|
| `hosts` | Lists the computers on the network |
| `hostname name` | Renames the computer |
| `send host 7 hello` | Sends a message to port 7 (`all` for everybody) |
| `recv 7` | Waits for a message on port 7 (`-s` tells who sent it) |
| `redstone get back` | Reads the signal on a side |
| `redstone set back 15` | Emits a signal (0 to 15) |

The sides are `front`, `back`, `left`, `right`, `top`, `bottom` (as seen by whoever looks at the screen) and `north`, `south`, `east`, `west`.

There are three scripts in `/usr/share/examples`: `chat.sh`, `switch.sh` (a remote redstone switch) and `clock.sh` (a clock). For instance, `sh /usr/share/examples/chat.sh`.

### Limits

Each file holds 8 KB, each disk 128 files and 64 KB, and each computer 16 processes. An endless loop only slows itself down.

## Server

!!! note "Creative only"
    The server has no recipe yet.

A computer has network if one of these is true:

- You linked it with a **network card**.
- There is a server **right behind** it, on the far side of the screen.
- It is on a table, and **some table of its row has a server next to it**.

So a single server at the end of a bench connects all its computers. If a table is turned, the row ends there.

Only computers joined to the **same** server see each other. If several conditions hold, the card wins, then the server behind, then the one by the table. If you break the server, the links and the messages it was keeping are lost.

### Network card

Connects computers without cables, up to **64 blocks** away in the same dimension. Right-click a server with it so that it remembers it, then each computer. Using it again on a linked computer unlinks it; sneaking and pointing at the air makes the card forget the server.

**Recipe:** on top, gold ingot, redstone dust and gold ingot; below, 3 iron ingots.
