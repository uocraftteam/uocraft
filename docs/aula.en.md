# The classroom

![Computers on a row of tables](img/aula.png)

## Green Seminar Table

Tables placed in a row and **facing the same way** join into a bench and lose their inner legs. They are mined faster with an axe.

**Recipe** (makes 3): 1 green dye, 2 planks of any wood and 4 iron ingots.

![Table recipe: plank, green dye and plank on top; two iron ingots on each side below](img/recetas/green_seminar_table.png)

## Computer

The block is the tower. Right-click it with a peripheral to install it, and with an empty hand to remove it.

Once it has keyboard, mouse and monitor, right-clicking **opens its operating system**. To remove a peripheral then, crouch and click with both hands empty.

On a table, the tower stays on top until you install the monitor; then it moves below the tabletop. If you break the table, the computer drops as an item together with its peripherals.

### What the screen means

| Screen | Meaning |
|---|---|
| Black | The keyboard or the mouse is missing |
| Yellow triangle | No network |
| Blue desktop | Connected to a server |

### The operating system

It has a desktop with windows: **Terminal**, **Files**, **Editor**, **Browser**, **Network** and **Chat**. Windows move by their title bar, resize by their borders, minimize to the bar below and maximize (also by double clicking the title). Escape closes the computer; when you come back, the windows are where you left them. Each computer has its own disk and name, saved with the world.

Breaking a computer or a server loses nothing: the item remembers it, in creative too. A computer placed with commands belongs to whoever uses it first.

- **Terminal:** Tab completes names, up arrow repeats commands, Ctrl+C cancels, Ctrl+L clears. Select with the mouse; Ctrl+Shift+C copies and Ctrl+Shift+V pastes.
- **Editor:** Ctrl+C, X, V and A, Ctrl+Z to undo, Ctrl+Y to redo and Ctrl+S to save. It warns you before closing without saving.
- **Files:** rename, copy, cut, paste and delete (it asks first).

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

A computer has network if any of these is true:

- There is a server **right behind** it, on the far side of the screen.
- It is on a table, and **some table of its row has a server next to it**.
- A **network cable** wires it to a server, directly or through its row of tables.

So a single server at the end of a bench connects all its computers. If a table is turned, the row ends there.

## Network Cable

It runs along the floor and joins cables, servers, computers and tables on all six sides. A network can have up to 512 blocks of cables, tables and machines; with more it stops working.

**Recipe** (makes 8): 3 copper ingots between 6 dried kelp.

![Network cable recipe](img/recetas/network_cable.png)

## The local network

The server gives each computer an address such as `10.0.0.2`. If a network has two servers, one of them is in charge, always the same one. You can only reach machines in a loaded part of the world; the others show as off.

In the terminal, `help` lists the commands and `man command` explains each one. There are the usual ones (`ls`, `grep`, `find`, `sort`, `uniq`, `cut`, `tr`...), chained with `|`, `;`, `&&` and `||`. Some network ones:

| Command | What for |
|---|---|
| `hostname office` | Rename the computer (names cannot repeat) |
| `arp`, `nmap` | See the computers of the network |
| `ping office` | Check that it answers |
| `traceroute office` | Count the cables up to it |
| `ssh office` | Control that computer until you type `exit` |
| `scp notes office:notes` | Copy a file to another computer |
| `curl http://office/` | See its page as text |
| `msg office hello` | Send it a message (`msg all ...` for everyone) |
| `mesg n` | Do not take messages |

When something travels through the network, the cables on the way spark for a moment. The **Network** window draws the server and the computers; double click one to see its web or log in.

### Chat

The **Chat** window sends messages to one computer or to all. If one arrives while the window is closed, a notice shows on the desktop. Each computer keeps its last 30 messages. They only travel through the network: a computer without cable or not loaded gets nothing.

### Who can log in

Only the player who placed a computer can log in with `ssh` or `scp`. To let someone in: `sshd allow name` (and `sshd deny name` to take it back). `sshd off` lets nobody in from outside. Who is not the owner can only write in `/home/user` and `/tmp`. Anyone in front of the computer can use it and read its files.

### Your own web page

Whatever you write in `/var/www/index.html` is seen by the others in their Browser, at `http://your-computer-name/`. The **Edit my web** button opens that file.

The Browser starts at `http://gateway/`, which lists every computer with a published web, with its title. The star saves the page in the bookmarks of your computer.

1. Click **Edit my web**, write `# Ana's notes` and save.
2. On another computer of the network, open the Browser: there is your web.

```text
# Title
## Subtitle
- A list item
A paragraph with a [link to another computer](office/) and to [another page of yours](/timetable).
```
