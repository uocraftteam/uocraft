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

It has a desktop with windows: **Terminal**, **Files**, **Editor**, **Browser**, **Messages**, **Processes**, **Network** and **Server**. Drag the windows by their title bar; Escape closes the computer. Each computer has its own disk and name, which are saved with the world and stay inside if you break it and place it again.

### Programming

You can open up to 4 **Terminal** windows per computer, and each player only sees their own. There are pipes `|`, redirections `>` and `>>`, variables, `if`, `while`, `for`, `$((...))`, `$(...)` and background jobs with `&`. **Ctrl+C** stops what is running and **Ctrl+D** ends the input.

In the **Editor**, **Ctrl+S** saves and **Ctrl+R** (or *Run*) saves the script and runs it in a new terminal. **Processes** shows what is running and lets you end it; only the player who placed the computer can end the processes of somebody else.

What you leave running goes on when you close the computer, but it only advances while its part of the world is loaded and does not survive leaving the world. To start something on its own, write it in `/etc/rc.local`: it runs every time the computer is loaded.

!!! warning "Careful with `/etc/rc.local`"
    It runs with the permissions of the player who placed the computer. If it calls another script, keep that one outside `/home/user` and `/tmp`, where anyone can change it.

There are three scripts in `/usr/share/examples`: `chat.sh`, `switch.sh` (a remote redstone switch) and `clock.sh` (a clock). For instance, `sh /usr/share/examples/clock.sh`.

Each file holds 4096 characters, each disk 32,768 characters and 128 files and folders, and each computer 16 processes. An endless loop only slows itself down.

### Redstone

`redstone get back` reads the signal on a side and `redstone set back 15` emits it, from 0 to 15. The sides are `front`, `back`, `left`, `right`, `top` and `bottom`, as seen by whoever looks at the screen, and also `north`, `south`, `east` and `west`.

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

In the terminal, `help` lists the commands. Some of them:

| Command | What it does |
|---|---|
| `hostname office` | Renames the computer |
| `arp`, `nmap` | Lists the machines of the network |
| `ping office` | Checks that it answers |
| `ssh office` | Controls that computer until you type `exit` |
| `ssh office date` | Runs a single command there |
| `scp notes office:notes` | Copies a file to another computer |
| `curl http://office/` | Shows its page as text |
| `send office 7 hello` | Sends a message to its port 7 (`all` for everybody) |
| `recv 7` | Waits for a message on port 7 (`-s` tells who sent it) |

### Messages and mail

With the **Messages** program you write to whoever is at a computer of your network, or to everyone if you leave *To* empty. If they are away, leave them **mail**: they will see it the next time they use a computer of the network. To have a mailbox, it is enough to have used one once. In the terminal these are `who`, `write`, `wall` and `mail`.

Each mailbox holds 32 mails and lives in the server in charge: if you break it, they are lost. **Server** shows who has an account, where they are and how much room is left in the network.

### Who can log in

Only the player who placed a computer can log in with `ssh` or `scp`. To let someone in: `sshd allow name` (and `sshd deny name` to take it back). `sshd off` lets nobody in from outside. Who is not the owner can only write in `/home/user` and `/tmp`. Anyone in front of the computer can use it and read its files.

### Your own web page

What you write in `/var/www/index.html` can be read by others in their Browser, at `http://your-computer-name/`.

```text
# Title
## Subtitle
- A list item
A paragraph with a [link to another computer](office/) and to [another page of yours](/timetable).
```
