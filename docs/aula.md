# El aula

![Ordenadores sobre una bancada de mesas](img/aula.png)

## Mesa Verde de Seminario

Las mesas que están seguidas y **miran hacia el mismo lado** se unen en una bancada y pierden las patas interiores. Se minan más rápido con hacha.

**Receta** (salen 3): 1 tinte verde, 2 tablones de cualquier madera y 4 lingotes de hierro.

![Receta de la mesa: tablón, tinte verde y tablón arriba; dos lingotes de hierro a cada lado debajo](img/recetas/green_seminar_table.png)

## Ordenador

El bloque es la torre. Haz clic derecho sobre él con un periférico para instalarlo. Con la mano vacía los quitas, salvo que ya tenga **los tres**: entonces el clic abre el sistema operativo, y para quitarlos tienes que hacerlo **agachado**.

Sobre una mesa, la torre se queda encima hasta que instalas el monitor; entonces baja debajo del tablero. Si rompes la mesa, el ordenador cae como objeto junto con sus periféricos.

### Qué significa la pantalla

| Pantalla | Significado |
|---|---|
| Negra | Falta el teclado o el ratón |
| Triángulo amarillo | No hay red |
| Escritorio azul | Conectado a un servidor |

### Recetas

**Ordenador:** 2 lingotes de oro, 1 bloque de redstone y 3 lingotes de hierro.

![Receta del ordenador](img/recetas/computer.png)

**Teclado:** 2 lingotes de hierro, 1 alga seca, 2 lingotes de oro y 1 polvo de redstone.

![Receta del teclado](img/recetas/keyboard.png)

**Ratón:** 1 alga seca, 1 lingote de hierro, 1 polvo de redstone y 1 lingote de oro.

![Receta del ratón](img/recetas/mouse.png)

**Monitor:** 3 algas secas, 3 lingotes de hierro y 1 polvo de redstone.

![Receta del monitor](img/recetas/monitor.png)

## El sistema operativo

Un escritorio con ventanas, al estilo Unix. Se cierra con **Esc**.

- **Terminal** (hasta 4): `help` lista los comandos. Hay ficheros y carpetas, tuberías `|`, redirecciones `>` y `>>`, variables, `if`, `while`, `for`, `$((...))`, `$(...)` y tareas en segundo plano con `&`. **Ctrl+C** corta lo que se está ejecutando y **Ctrl+D** termina la entrada.
- **Editor**: escribe scripts `.sh`, guárdalos con **Ctrl+S** y ejecútalos.
- **Archivos** y **Procesos**: para moverte por el disco y terminar programas.

Lo que escribas en `/etc/rc.local` se ejecuta cada vez que el ordenador se carga. Los programas solo avanzan mientras su zona del mundo está cargada y no sobreviven a salir del mundo. El disco sí se guarda, pero se pierde si rompes el ordenador.

### Red y redstone

| Comando | Qué hace |
|---|---|
| `hosts` | Lista los equipos de la red |
| `hostname nombre` | Cambia el nombre del equipo |
| `send equipo 7 hola` | Envía un mensaje al puerto 7 (`all` para todos) |
| `recv 7` | Espera un mensaje del puerto 7 (`-s` dice quién lo envía) |
| `redstone get back` | Lee la señal de un lado |
| `redstone set back 15` | Emite señal (0 a 15) |

Los lados son `front`, `back`, `left`, `right`, `top`, `bottom` (vistos desde quien mira la pantalla) y `north`, `south`, `east`, `west`.

En `/usr/share/examples` hay tres scripts: `chat.sh`, `switch.sh` (un interruptor de redstone a distancia) y `clock.sh` (un reloj). Por ejemplo, `sh /usr/share/examples/chat.sh`.

### Límites

Cada fichero admite 8 KB, cada disco 128 ficheros y 64 KB, y cada ordenador 16 procesos. Un bucle sin fin solo se ralentiza a sí mismo.

## Servidor

!!! note "Solo en creativo"
    El servidor todavía no tiene receta.

Un ordenador tiene red si se cumple una de estas cosas:

- Lo has enlazado con una **tarjeta de red**.
- Hay un servidor **justo detrás** de él, al otro lado de la pantalla.
- Está sobre una mesa, y **alguna mesa de su bancada tiene un servidor al lado**.

Así, un solo servidor al final de una bancada conecta todos sus ordenadores. Si una mesa está girada, la bancada se corta ahí.

Solo se ven entre sí los ordenadores unidos al **mismo** servidor. Si se dan varias condiciones, manda la tarjeta, después el servidor de detrás y por último el de la mesa. Si rompes el servidor, se pierden el enlace y los mensajes que guardaba.

### Tarjeta de red

Conecta ordenadores sin cables, a **64 bloques** como máximo y en la misma dimensión. Haz clic derecho con ella en un servidor para que lo recuerde, y después en cada ordenador. Usarla otra vez en un ordenador enlazado lo desenlaza; agachado y apuntando al aire, la tarjeta olvida el servidor.

**Receta:** arriba, lingote de oro, polvo de redstone y lingote de oro; debajo, 3 lingotes de hierro.
