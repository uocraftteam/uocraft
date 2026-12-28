# El aula

![Ordenadores sobre una bancada de mesas](img/aula.png)

## Mesa Verde de Seminario

Las mesas que están seguidas y **miran hacia el mismo lado** se unen en una bancada y pierden las patas interiores. Se minan más rápido con hacha.

**Receta** (salen 3): 1 tinte verde, 2 tablones de cualquier madera y 4 lingotes de hierro.

![Receta de la mesa: tablón, tinte verde y tablón arriba; dos lingotes de hierro a cada lado debajo](img/recetas/green_seminar_table.png)

## Ordenador

El bloque es la torre. Haz clic derecho sobre él con un periférico para instalarlo. Mientras le falte alguno, el clic con la mano vacía quita periféricos.

Con teclado, ratón y monitor, el clic derecho **lo enciende**. Para desmontarlo, agáchate y haz clic con la mano vacía.

Sobre una mesa, la torre se queda encima hasta que instalas el monitor; entonces baja debajo del tablero. Si rompes la mesa, el ordenador cae como objeto junto con sus periféricos.

### Qué significa la pantalla

| Pantalla | Significado |
|---|---|
| Negra | Falta el teclado o el ratón |
| Triángulo amarillo | No hay red |
| Escritorio azul | Conectado a un servidor |

Sin red, al encenderlo solo verás el arranque: no encuentra el sistema.

### Recetas

**Ordenador:** 2 lingotes de oro, 1 bloque de redstone y 3 lingotes de hierro.

![Receta del ordenador](img/recetas/computer.png)

**Teclado:** 2 lingotes de hierro, 1 alga seca, 2 lingotes de oro y 1 polvo de redstone.

![Receta del teclado](img/recetas/keyboard.png)

**Ratón:** 1 alga seca, 1 lingote de hierro, 1 polvo de redstone y 1 lingote de oro.

![Receta del ratón](img/recetas/mouse.png)

**Monitor:** 3 algas secas, 3 lingotes de hierro y 1 polvo de redstone.

![Receta del monitor](img/recetas/monitor.png)

## Servidor

!!! note "Solo en creativo"
    El servidor todavía no tiene receta.

Un ordenador tiene red si se cumple una de estas dos cosas:

- Hay un servidor **justo detrás** de él, al otro lado de la pantalla.
- Está sobre una mesa, y **alguna mesa de su bancada tiene un servidor al lado**.

Así, un solo servidor al final de una bancada conecta todos sus ordenadores. Si una mesa está girada, la bancada se corta ahí. Si hay varios servidores, gana el que esté justo detrás del ordenador; si no, todos los de la bancada usan el mismo.

### El sistema

Los ordenadores no guardan nada: los archivos viven en el servidor, y quienes usan el mismo servidor ven lo mismo. Tienes una cuenta automática, sin contraseña, y tu carpeta `/home/<usuario>`. Quien coloca el servidor lo administra y puede usar `sudo`.

- **Terminal:** escribe `help` para ver los comandos. Hay tuberías (`|`) y redirecciones (`>`, `>>`).
- **Archivos** y **Editor:** el editor avisa si otra persona cambia el archivo que tienes abierto. `/srv/compartido` es de todos.
- **Mensajes:** escribe a quien esté conectado (`write`, `wall`) o déjale correo (`mail`).
- **Servidor:** quién está conectado y cuánto espacio queda.

Al romper el servidor, los archivos **viajan con él** y siguen ahí cuando lo vuelves a colocar. Caben 64 000 caracteres en total y 8192 por archivo.
