# The classroom

![Computers on a row of tables](img/aula.png)

## Green Seminar Table

Tables placed in a row and **facing the same way** join into a bench and lose their inner legs. They are mined faster with an axe.

**Recipe** (makes 3): 1 green dye, 2 planks of any wood and 4 iron ingots.

![Table recipe: plank, green dye and plank on top; two iron ingots on each side below](img/recetas/green_seminar_table.png)

## Computer

The block is the tower. Right-click it with a peripheral to install it. While one is missing, right-clicking with an empty hand removes peripherals.

With keyboard, mouse and monitor, right-clicking **turns it on**. To take it apart, sneak and right-click with an empty hand.

On a table, the tower stays on top until you install the monitor; then it moves below the tabletop. If you break the table, the computer drops as an item together with its peripherals.

### What the screen means

| Screen | Meaning |
|---|---|
| Black | The keyboard or the mouse is missing |
| Yellow triangle | No network |
| Blue desktop | Connected to a server |

Without network, turning it on only shows the boot screen: it cannot find the system.

### Recipes

**Computer:** 2 gold ingots, 1 block of redstone and 3 iron ingots.

![Computer recipe](img/recetas/computer.png)

**Keyboard:** 2 iron ingots, 1 dried kelp, 2 gold ingots and 1 redstone dust.

![Keyboard recipe](img/recetas/keyboard.png)

**Mouse:** 1 dried kelp, 1 iron ingot, 1 redstone dust and 1 gold ingot.

![Mouse recipe](img/recetas/mouse.png)

**Monitor:** 3 dried kelp, 3 iron ingots and 1 redstone dust.

![Monitor recipe](img/recetas/monitor.png)

## Server

!!! note "Creative only"
    The server has no recipe yet.

A computer has network if one of these is true:

- There is a server **right behind** it, on the far side of the screen.
- It is on a table, and **some table of its row has a server next to it**.

So a single server at the end of a bench connects all its computers. If a table is turned, the row ends there. With several servers, the one right behind the computer wins; otherwise the whole bench uses the same one.

### The system

Computers keep nothing: the files live in the server, and everyone on the same server sees the same. You get an account automatically, with no password, and your own `/home/<user>` folder.

Whoever places the server first administers it: they may use `sudo` and start in the `profesores` (teachers) group. Everyone else starts in `alumnos` (students). The administrator changes groups with `sudo usermod -aG profesores ana` (add) and `-rG` (remove).

- **Terminal:** `help` lists the commands and `man <command>` explains each one. `Tab` completes, the arrows repeat, and you can chain with `|`, `;`, `&&` and `||`. Copy and paste with `Ctrl+Shift+C` and `Ctrl+Shift+V`.
- **Files:** rename, copy, move and delete (it asks first).
- **Editor:** selection, copy, paste, undo (`Ctrl+Z`) and save (`Ctrl+S`). It warns you before losing changes and when someone else changes the file. `/srv/compartido` belongs to everyone.
- **Messages:** write to whoever is logged in (`write`, `wall`) or leave them mail (`mail`).
- **Tasks:** the class assignments (see below).
- **Server:** who is logged in and how much space is left.

Windows can be moved, resized by dragging their sides or bottom corners, minimised and maximised (also by double-clicking the title). If you turn the computer off and on again, they are as you left them until you leave the world.

### Tasks

1. A teacher presses **New task** and writes a title, a statement and, optionally, the last day (a world day number).
2. Each student opens the task, types the name of their file and presses **Hand in**. A copy is kept; they may hand in again until the deadline passes or it is graded.
3. The teacher picks a student, **opens** the submission and grades it from 0 to 10, with a comment.
4. The student sees the grade and gets a notice and a mail.

Students only see their own work, and nobody edits grades by hand, not even with `sudo`. From the terminal:

```
task add -d 9 "Practice 1" "Hand in a script"
submit 1 practice.sh
grade 1 ana 8.5 Well done
tasks 1
```

### If you break the server

The item remembers its disk: place it again and everything is back, with the same administrator. If the item is destroyed or despawns, the files cannot be recovered.

It holds 64,000 characters of files (8192 per file) and 20 tasks. A world can have 256 servers with a disk.
