# L'aula

![Ordenadores sobre una ringlera de meses](img/aula.png)

## Mesa Verde de Seminariu

Les meses que tán siguíes y **miren pal mesmu llau** xúnense nuna ringlera y pierden les pates interiores. Rómpense más aína col hachu.

**Receta** (salen 3): 1 tiñe verde, 2 tables de cualquier madera y 4 llingotes de fierro.

![Receta de la mesa: tabla, tiñe verde y tabla enriba; dos llingotes de fierro a cada llau debaxo](img/recetas/green_seminar_table.png)

## Ordenador

El bloque ye la torre. Fai clic derechu sobre él con un periféricu pa instalalu. Mentanto-y falte dalgún, el clic cola mano vacía quita periféricos.

Con tecláu, mur y monitor, el clic derechu **enciéndelu**. Pa desmontalu, agáchate y fai clic cola mano vacía.

Sobre una mesa, la torre queda enriba hasta qu'instales el monitor; entós baxa debaxo del tableru. Si rompes la mesa, l'ordenador cai como oxetu, y los sos periféricos tamién.

### Qué significa la pantalla

| Pantalla | Significáu |
|---|---|
| Negra | Falta'l tecláu o'l mur |
| Triángulu mariellu | Nun hai rede |
| Escritoriu azul | Coneutáu a un sirvidor |

Ensin rede, al encendelu namái vas ver l'arranque: nun alcuentra'l sistema.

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

Un ordenador tien rede si se cumple una d'estes dos coses:

- Hai un sirvidor **xusto detrás** d'él, al otru llau de la pantalla.
- Ta sobre una mesa, y **dalguna mesa de la so ringlera tien un sirvidor al llau**.

Asina, un solu sirvidor al cabu d'una ringlera coneuta tolos sos ordenadores. Si una mesa ta virada, la ringlera córtase ende. Si hai dellos sirvidores, gana'l que tea xusto detrás del ordenador; si non, tolos de la ringlera usen el mesmu.

### El sistema

Los ordenadores nun guarden nada: los archivos viven nel sirvidor, y quien usa'l mesmu sirvidor ve lo mesmo. Tienes una cuenta automática, ensin contraseña, y la to carpeta `/home/<usuariu>`. Quien coloca'l sirvidor alminístralu y pue usar `sudo`.

- **Terminal:** escribi `help` pa ver los comandos. Hai tuberíes (`|`) y redirecciones (`>`, `>>`).
- **Archivos** y **Editor:** l'editor avisa si otra persona camuda l'archivu que tienes abiertu. `/srv/compartido` ye de toos.
- **Mensaxes:** escribi a quien tea coneutáu (`write`, `wall`) o déxa-y corréu (`mail`).
- **Sirvidor:** quién ta coneutáu y cuánto espaciu queda.

Al romper el sirvidor, los archivos **viaxen con él** y siguen ehí cuando vuelves colocalu. Caben 64 000 caráuteres en total y 8192 por archivu.
