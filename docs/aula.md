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

Un escritorio con ventanas, al estilo Unix. Se cierra con **Esc**. Las ventanas se arrastran por el título, se redimensionan por los bordes o las esquinas, y se minimizan o maximizan (también con doble clic en el título). Al volver a abrir el ordenador siguen donde estaban.

- **Terminal** (hasta 4): `help` lista los comandos y `man comando` explica cada uno. Hay ficheros y carpetas, tuberías `|`, redirecciones `>` y `>>`, variables, `if`, `while`, `for`, `case`, funciones, `$((...))`, `$(...)` y tareas en segundo plano con `&`.
- **Editor**: escribe scripts `.sh` con colores, y marca en rojo la línea con un error de sintaxis.
- **Archivos**: abrir, crear, renombrar, copiar, mover y borrar (pide confirmación).
- **Procesos**: ver y terminar programas.
- **Programas**: la biblioteca del servidor.

| Teclas | Qué hacen |
|---|---|
| **Tab** (terminal) | Completa órdenes y rutas; si hay varias, las lista |
| **Ctrl+C** / **Ctrl+D** | Corta lo que se ejecuta / termina la entrada |
| **Ctrl+L**, **Ctrl+A**, **Ctrl+E** | Limpia, va al principio o al final de la línea |
| **Ctrl+Mayús+C** / **Ctrl+Mayús+V** | Copia lo seleccionado con el ratón / pega (terminal) |
| **Ctrl+C**, **X**, **V**, **A** (editor) | Copiar, cortar, pegar y seleccionar todo |
| **Ctrl+Z** / **Ctrl+Y** (editor) | Deshacer y rehacer |
| **Ctrl+S** / **Ctrl+R** (editor) | Guardar / guardar y ejecutar |

Lo que escribas en `/etc/rc.local` se ejecuta cada vez que el ordenador se carga. Los programas solo avanzan mientras su zona del mundo está cargada y no sobreviven a salir del mundo. Un ordenador sigue ejecutando aunque le quites el monitor, el teclado o el ratón.

El disco se conserva si rompes el ordenador, en cualquier modo de juego: el objeto lo recuerda y al colocarlo vuelve. El mundo guarda como mucho 256 discos de ordenadores y servidores sin colocar.

### Escribir scripts

```sh
saluda() {
  local quien=${1:-mundo}
  echo "hola $quien"
}
case $(sensor weather) in
  rain|thunder) saluda paraguas ;;
  *) saluda ;;
esac
```

### Red, redstone y sensores

| Comando | Qué hace |
|---|---|
| `hosts` | Lista los equipos de la red |
| `hostname nombre` | Cambia el nombre del equipo |
| `send equipo 7 hola` | Envía un mensaje al puerto 7 (`all` para todos) |
| `recv 7` | Espera un mensaje del puerto 7 (`-s` dice quién lo envía) |
| `redstone get back` | Lee la señal de un lado |
| `redstone set back 15` | Emite señal (0 a 15) |
| `sensor` | Hora, tiempo, luz y cuántos jugadores hay a menos de 8 bloques |
| `beep 12` | Toca una nota (0 a 24), dos veces por segundo como mucho |

Los lados son `front`, `back`, `left`, `right`, `top`, `bottom` (vistos desde quien mira la pantalla) y `north`, `south`, `east`, `west`.

### Tareas programadas

Cada línea de `/etc/crontab` es `every SEGUNDOS comando` o `at HH:MM comando` (hora del mundo). Lo que impriman va a `/tmp/cron.log`. Hay 8 líneas como máximo.

```sh
echo 'at 09:00 sh /usr/share/examples/bell.sh' > /etc/crontab
```

### Compartir programas

Los ordenadores de un mismo servidor comparten una biblioteca: ventana **Programas** o comando `pkg`.

| Comando | Qué hace |
|---|---|
| `pkg list` | Lo que hay publicado |
| `pkg publish saludo.sh saluda` | Publica o actualiza un script, con su descripción |
| `pkg install saludo` | Lo copia a `~/bin`; después se ejecuta escribiendo `saludo` |
| `pkg remove saludo` | Lo retira de la biblioteca |

Instalar no ejecuta nada. Solo el ordenador que publicó un programa puede actualizarlo o retirarlo. Caben 32 programas de 4 KB, 8 por ordenador.

### Ejemplos

En `/usr/share/examples`: `chat.sh`, `switch.sh` (interruptor de redstone a distancia), `clock.sh` (reloj), `bell.sh` (timbre de clase), `night.sh` (luz que se enciende de noche) y `welcome.sh` (saluda a quien se acerca).

### Límites

Cada fichero admite 8 KB, cada disco 128 ficheros y 64 KB, y cada ordenador 16 procesos y 32 funciones. Un bucle sin fin solo se ralentiza a sí mismo.

## Servidor

!!! note "Solo en creativo"
    El servidor todavía no tiene receta.

Un ordenador tiene red si se cumple una de estas cosas:

- Lo has enlazado con una **tarjeta de red**.
- Hay un servidor **justo detrás** de él, al otro lado de la pantalla.
- Está sobre una mesa, y **alguna mesa de su bancada tiene un servidor al lado**.

Así, un solo servidor al final de una bancada conecta todos sus ordenadores. Si una mesa está girada, la bancada se corta ahí.

Solo se ven entre sí los ordenadores unidos al **mismo** servidor. Si se dan varias condiciones, manda la tarjeta, después el servidor de detrás y por último el de la mesa. Si rompes el servidor se pierde el enlace, pero el objeto conserva sus programas y mensajes para cuando lo vuelvas a colocar.

### Tarjeta de red

Conecta ordenadores sin cables, a **64 bloques** como máximo y en la misma dimensión. Haz clic derecho con ella en un servidor para que lo recuerde, y después en cada ordenador. Usarla otra vez en un ordenador enlazado lo desenlaza; agachado y apuntando al aire, la tarjeta olvida el servidor.

**Receta:** arriba, lingote de oro, polvo de redstone y lingote de oro; debajo, 3 lingotes de hierro.
