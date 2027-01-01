# L'aula

![Ordenadores sobre una ringlera de meses](img/aula.png)

## Mesa Verde de Seminariu

Les meses que tán siguíes y **miren pal mesmu llau** xúnense nuna ringlera y pierden les pates interiores. Rómpense más aína col hachu.

**Receta** (salen 3): 1 tiñe verde, 2 tables de cualquier madera y 4 llingotes de fierro.

![Receta de la mesa: tabla, tiñe verde y tabla enriba; dos llingotes de fierro a cada llau debaxo](img/recetas/green_seminar_table.png)

## Ordenador

El bloque ye la torre. Fai clic derechu sobre él con un periféricu pa instalalu, y cola mano vacía pa quitalu.

Con tecláu, mur y monitor puestos, el clic derechu **abre el so sistema operativu**. Pa quitar un periféricu entós, agáchate y fai clic coles manes vacíes.

Sobre una mesa, la torre queda enriba hasta qu'instales el monitor; entós baxa debaxo del tableru. Si rompes la mesa, l'ordenador cai como oxetu, y los sos periféricos tamién.

### Qué significa la pantalla

| Pantalla | Significáu |
|---|---|
| Negra | Falta'l tecláu o'l mur |
| Triángulu mariellu | Nun hai rede |
| Escritoriu azul | Coneutáu a un sirvidor |

### El sistema operativu

Tien un escritoriu con ventanes: **Terminal**, **Ficheros**, **Editor**, **Navegador**, **Mensaxes**, **Procesos**, **Rede** y **Sirvidor**. Les ventanes arrástrense pola barra de títulu y Escape zarra l'ordenador. Cada ordenador tien el so propiu discu y el so ñome, que se guarden col mundu y siguen dientro si lu rompes y vuelves ponelu.

### Programar

Na **Terminal** pues abrir hasta 4 ventanes por ordenador, y cada xugador ve namái les suyes. Hai tuberíes `|`, redireiciones `>` y `>>`, variables, `if`, `while`, `for`, `$((...))`, `$(...)` y procesos en segundu planu con `&`. **Ctrl+C** corta lo que se ta executando y **Ctrl+D** acaba la entrada.

Nel **Editor**, **Ctrl+S** guarda y **Ctrl+R** (o *Executar*) guarda'l script y execútalu nuna terminal nueva. **Procesos** amuesa lo que ta en marcha y dexa finalo; los procesos d'otra persona namái los fina quien punxo l'ordenador.

Lo que dexes en marcha sigue al zarrar l'ordenador, pero namái avanza mientres la so zona del mundu ta cargada y nun sobrevive a salir del mundu. Pa que daqué arranque solo, escríbilo en `/etc/rc.local`: execútase cada vez que l'ordenador se carga.

!!! warning "Cuidáu con `/etc/rc.local`"
    Execútase colos permisos de quien punxo l'ordenador. Si llama a otru script, guárdalu fuera de `/home/user` y `/tmp`, onde cualquiera pue camudalu.

En `/usr/share/examples` hai trés scripts: `chat.sh`, `switch.sh` (un interruptor de redstone a distancia) y `clock.sh` (un reló). Por exemplu, `sh /usr/share/examples/clock.sh`.

Cada ficheru almite 4096 caráuteres, cada discu 32 768 caráuteres y 128 ficheros y carpetes, y cada ordenador 16 procesos. Un bucle ensin fin namái se frena a sigo mesmu.

### Redstone

`redstone get back` llee la señal d'un llau y `redstone set back 15` emítela, de 0 a 15. Los llaos son `front`, `back`, `left`, `right`, `top` y `bottom`, vistos dende quien mira la pantalla, y tamién `north`, `south`, `east` y `west`.

### Recetes

**Ordenador:** 2 llingotes d'oru, 1 bloque de redstone y 3 llingotes de fierro.

![Receta del ordenador](img/recetas/computer.png)

**Tecláu:** 2 llingotes de fierro, 1 laminarial seco, 2 llingotes d'oru y 1 povisa de redstone.

![Receta del tecláu](img/recetas/keyboard.png)

**Mur:** 1 laminarial seco, 1 llingote de fierro, 1 povisa de redstone y 1 llingote d'oru.

![Receta del mur](img/recetas/mouse.png)

**Monitor:** 3 laminariales secos, 3 llingotes de fierro y 1 povisa de redstone.

![Receta del monitor](img/recetas/monitor.png)

## Sirvidor

!!! note "Namái en creativu"
    El sirvidor entá nun tien receta.

Un ordenador tien rede si se cumple dalguna d'estes coses:

- Hai un sirvidor **xusto detrás** d'él, al otru llau de la pantalla.
- Ta sobre una mesa, y **dalguna mesa de la so ringlera tien un sirvidor al llau**.
- Un **cable de rede** xúnelu a un sirvidor, direutamente o pasando pola so ringlera.

Asina, un solu sirvidor al cabu d'una ringlera coneuta tolos sos ordenadores. Si una mesa ta virada, la ringlera córtase ende.

## Cable de rede

Va pel suelu y xúnese polos seis llaos a otros cables, sirvidores, ordenadores y meses. Una rede pue tener hasta 512 bloques ente cables, meses y equipos; si tien más, dexa de funcionar.

**Receta** (salen 8): 3 llingotes de cobre ente 6 laminariales secos.

![Receta del cable de rede](img/recetas/network_cable.png)

## La rede llocal

El sirvidor da a cada ordenador una direición como `10.0.0.2`. Si nuna rede hai dos sirvidores, manda ún d'ellos, siempres el mesmu. Namái se pue falar con equipos que tean nuna zona cargada del mundu; los demás apaecen apagaos.

Na terminal, `help` amuesa los comandos. Dellos:

| Comandu | Pa qué |
|---|---|
| `hostname secretaria` | Camudar el ñome del equipu |
| `arp`, `nmap` | Ver los equipos de la rede |
| `ping secretaria` | Comprobar que respuende |
| `ssh secretaria` | Manexar esi ordenador hasta escribir `exit` |
| `ssh secretaria date` | Executar ellí un solu comandu |
| `scp apuntes secretaria:apuntes` | Copiar un ficheru a otru equipu |
| `curl http://secretaria/` | Ver la so páxina como testu |
| `send secretaria 7 hola` | Unviar un mensaxe al so puertu 7 (`all` pa toos) |
| `recv 7` | Esperar un mensaxe nel puertu 7 (`-s` diz quién lu unvia) |

### Mensaxes y corréu

Col programa **Mensaxes** escribes a quien tea nun ordenador de la to rede, o a toos si dexes *Pa* baleru. A quien nun tea pues dexa-y un **corréu**: va velu la próxima vegada qu'use un ordenador de la rede. Pa tener buzón abasta con usar ún dalguna vegada. Na terminal son `who`, `write`, `wall` y `mail`.

Cada buzón guarda 32 correos y ta nel sirvidor que manda: si lu rompes, piérdense. **Sirvidor** amuesa quién tien cuenta, ónde ta y cuánto queda llibre na rede.

### Quién pue entrar

Namái quien punxo l'ordenador pue entrar con `ssh` o `scp`. Pa dexar entrar a daquién: `sshd allow nome` (y `sshd deny nome` pa quita-y el permisu). `sshd off` nun dexa entrar a naide dende fuera. Quien nun ye'l dueñu namái pue escribir en `/home/user` y `/tmp`. Cualquiera que tenga l'ordenador delantre pue usalu y lleer los sos ficheros.

### La to páxina web

Lo qu'escribas en `/var/www/index.html` venlo los demás nel so Navegador, en `http://nome-del-to-equipu/`.

```text
# Títulu
## Subtítulu
- Un elementu de llista
Un párrafu con un [enllaz a otru equipu](secretaria/) y a [otra páxina to](/horarios).
```
