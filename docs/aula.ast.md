# L'aula

![Ordenadores sobre una ringlera de meses](img/aula.png)

## Mesa Verde de Seminariu

Les meses que tán siguíes y **miren pal mesmu llau** xúnense nuna ringlera y pierden les pates interiores. Rómpense más aína col hachu.

**Receta** (salen 3): 1 tiñe verde, 2 tables de cualquier madera y 4 llingotes de fierro.

![Receta de la mesa: tabla, tiñe verde y tabla enriba; dos llingotes de fierro a cada llau debaxo](img/recetas/green_seminar_table.png)

## Ordenador

El bloque ye la torre. Fai clic derechu sobre él con un periféricu pa instalalu. Cola mano vacía quítaslos, sacante que yá tenga **los trés**: entós el clic abre'l sistema operativu, y pa quitalos tienes de facelo **agacháu**.

Sobre una mesa, la torre queda enriba hasta qu'instales el monitor; entós baxa debaxo del tableru. Si rompes la mesa, l'ordenador cai como oxetu, y los sos periféricos tamién.

### Qué significa la pantalla

| Pantalla | Significáu |
|---|---|
| Negra | Falta'l tecláu o'l mur |
| Triángulu mariellu | Nun hai rede |
| Escritoriu azul | Coneutáu a un sirvidor |

### Recetes

**Ordenador:** 2 llingotes d'oru, 1 bloque de redstone y 3 llingotes de fierro.

![Receta del ordenador](img/recetas/computer.png)

**Tecláu:** 2 llingotes de fierro, 1 laminarial seco, 2 llingotes d'oru y 1 povisa de redstone.

![Receta del tecláu](img/recetas/keyboard.png)

**Mur:** 1 laminarial seco, 1 llingote de fierro, 1 povisa de redstone y 1 llingote d'oru.

![Receta del mur](img/recetas/mouse.png)

**Monitor:** 3 laminariales secos, 3 llingotes de fierro y 1 povisa de redstone.

![Receta del monitor](img/recetas/monitor.png)

## El sistema operativu

Un escritoriu con ventanes, al estilu Unix. Zárrase con **Esc**.

- **Terminal** (hasta 4): `help` amuesa los comandos. Hai ficheros y carpetes, tuberíes `|`, redireiciones `>` y `>>`, variables, `if`, `while`, `for`, `$((...))`, `$(...)` y xeres en segundu planu con `&`. **Ctrl+C** corta lo que s'ta executando y **Ctrl+D** acaba la entrada.
- **Editor**: escribi scripts `.sh`, guárdalos con **Ctrl+S** y execútalos.
- **Ficheros** y **Procesos**: pa movete pel discu y finar programes.

Lo qu'escribas en `/etc/rc.local` execútase cada vez que l'ordenador se carga. Los programes namái avancen mientres la so zona del mundu ta cargada y nun sobreviven a salir del mundu. El discu sí se guarda, pero piérdese si rompes l'ordenador.

### Rede y redstone

| Comandu | Qué fai |
|---|---|
| `hosts` | Amuesa los equipos de la rede |
| `hostname nome` | Camuda'l nome del equipu |
| `send equipu 7 hola` | Unvia un mensaxe al puertu 7 (`all` pa toos) |
| `recv 7` | Espera un mensaxe nel puertu 7 (`-s` diz quién lu unvia) |
| `redstone get back` | Llee la señal d'un llau |
| `redstone set back 15` | Emite señal (de 0 a 15) |

Los llaos son `front`, `back`, `left`, `right`, `top`, `bottom` (vistos dende quien mira la pantalla) y `north`, `south`, `east`, `west`.

En `/usr/share/examples` hai trés scripts: `chat.sh`, `switch.sh` (un interruptor de redstone a distancia) y `clock.sh` (un reló). Por exemplu, `sh /usr/share/examples/chat.sh`.

### Llendes

Cada ficheru almite 8 KB, cada discu 128 ficheros y 64 KB, y cada ordenador 16 procesos. Un bucle ensin fin namái s'ralentiza a sigo mesmu.

## Sirvidor

!!! note "Namái en creativu"
    El sirvidor entá nun tien receta.

Un ordenador tien rede si se cumple una d'estes coses:

- Coneutéstilu con una **tarxeta de rede**.
- Hai un sirvidor **xusto detrás** d'él, al otru llau de la pantalla.
- Ta sobre una mesa, y **dalguna mesa de la so ringlera tien un sirvidor al llau**.

Asina, un solu sirvidor al cabu d'una ringlera coneuta tolos sos ordenadores. Si una mesa ta virada, la ringlera córtase ende.

Namái se ven ente sí los ordenadores xuníos al **mesmu** sirvidor. Si se dan delles condiciones, manda la tarxeta, depués el sirvidor de detrás y a lo último el de la mesa. Si rompes el sirvidor, piérdense la conexón y los mensaxes que guardaba.

### Tarxeta de rede

Coneuta ordenadores ensin cables, a **64 bloques** como muncho y na mesma dimensión. Fai clic derechu con ella nun sirvidor pa que s'alcuerde d'él, y depués en cada ordenador. Usala otra vez nun ordenador coneutáu desconéutalu; agacháu y apuntando al aire, la tarxeta escaez el sirvidor.

**Receta:** enriba, llingote d'oru, povisa de redstone y llingote d'oru; debaxo, 3 llingotes de fierro.
