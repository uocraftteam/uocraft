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

Tien un escritoriu con ventanes: **Terminal**, **Ficheros**, **Editor**, **Navegador** y **Rede**. Les ventanes arrástrense pola barra de títulu y Escape zarra l'ordenador. Cada ordenador tien el so propiu discu y el so ñome, que se guarden col mundu y siguen dientro si lu rompes y vuelves ponelu.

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
| `scp apuntes secretaria:apuntes` | Copiar un ficheru a otru equipu |
| `curl http://secretaria/` | Ver la so páxina como testu |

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
