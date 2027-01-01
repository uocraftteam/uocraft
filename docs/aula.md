# El aula

![Ordenadores sobre una bancada de mesas](img/aula.png)

## Mesa Verde de Seminario

Las mesas que están seguidas y **miran hacia el mismo lado** se unen en una bancada y pierden las patas interiores. Se minan más rápido con hacha.

**Receta** (salen 3): 1 tinte verde, 2 tablones de cualquier madera y 4 lingotes de hierro.

![Receta de la mesa: tablón, tinte verde y tablón arriba; dos lingotes de hierro a cada lado debajo](img/recetas/green_seminar_table.png)

## Ordenador

El bloque es la torre. Haz clic derecho sobre él con un periférico para instalarlo, y con la mano vacía para quitarlo.

Con teclado, ratón y monitor puestos, el clic derecho **abre su sistema operativo**. Para quitar un periférico entonces, agáchate y haz clic con las manos vacías.

Sobre una mesa, la torre se queda encima hasta que instalas el monitor; entonces baja debajo del tablero. Si rompes la mesa, el ordenador cae como objeto junto con sus periféricos.

### Qué significa la pantalla

| Pantalla | Significado |
|---|---|
| Negra | Falta el teclado o el ratón |
| Triángulo amarillo | No hay red |
| Escritorio azul | Conectado a un servidor |

### El sistema operativo

Tiene un escritorio con ventanas: **Terminal**, **Archivos**, **Editor**, **Navegador**, **Mensajes**, **Procesos**, **Red** y **Servidor**. Las ventanas se arrastran por su barra de título y Escape cierra el ordenador. Cada ordenador tiene su propio disco y su propio nombre, que se guardan con el mundo y siguen dentro si lo rompes y lo vuelves a colocar.

### Programar

En la **Terminal** puedes abrir hasta 4 ventanas por ordenador, y cada jugador ve solo las suyas. Hay tuberías `|`, redirecciones `>` y `>>`, variables, `if`, `while`, `for`, `$((...))`, `$(...)` y tareas en segundo plano con `&`. **Ctrl+C** corta lo que se está ejecutando y **Ctrl+D** termina la entrada.

En el **Editor**, **Ctrl+S** guarda y **Ctrl+R** (o *Ejecutar*) guarda el script y lo ejecuta en una terminal nueva. **Procesos** enseña lo que está en marcha y permite terminarlo; los procesos de otra persona solo los termina quien colocó el ordenador.

Lo que dejas en marcha sigue al cerrar el ordenador, pero solo avanza mientras su zona del mundo está cargada y no sobrevive a salir del mundo. Para que algo arranque solo, escríbelo en `/etc/rc.local`: se ejecuta cada vez que el ordenador se carga.

!!! warning "Cuidado con `/etc/rc.local`"
    Se ejecuta con los permisos de quien colocó el ordenador. Si llama a otro script, guárdalo fuera de `/home/user` y `/tmp`, donde cualquiera puede cambiarlo.

En `/usr/share/examples` hay tres scripts: `chat.sh`, `switch.sh` (un interruptor de redstone a distancia) y `clock.sh` (un reloj). Por ejemplo, `sh /usr/share/examples/clock.sh`.

Cada archivo admite 4096 caracteres, cada disco 32 768 caracteres y 128 archivos y carpetas, y cada ordenador 16 procesos. Un bucle sin fin solo se ralentiza a sí mismo.

### Redstone

`redstone get back` lee la señal de un lado y `redstone set back 15` la emite, de 0 a 15. Los lados son `front`, `back`, `left`, `right`, `top` y `bottom`, vistos desde quien mira la pantalla, y también `north`, `south`, `east` y `west`.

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

Un ordenador tiene red si se cumple alguna de estas cosas:

- Hay un servidor **justo detrás** de él, al otro lado de la pantalla.
- Está sobre una mesa, y **alguna mesa de su bancada tiene un servidor al lado**.
- Un **cable de red** lo une a un servidor, directamente o pasando por su bancada.

Así, un solo servidor al final de una bancada conecta todos sus ordenadores. Si una mesa está girada, la bancada se corta ahí.

## Cable de red

Va por el suelo y se une por los seis lados a otros cables, servidores, ordenadores y mesas. Una red puede tener hasta 512 bloques entre cables, mesas y equipos; si tiene más, deja de funcionar.

**Receta** (salen 8): 3 lingotes de cobre entre 6 algas secas.

![Receta del cable de red](img/recetas/network_cable.png)

## La red local

El servidor da a cada ordenador una dirección como `10.0.0.2`. Si en una red hay dos servidores, manda uno de ellos, siempre el mismo. Solo se puede hablar con equipos que estén en una zona cargada del mundo; los demás aparecen apagados.

En la terminal, `help` muestra los comandos. Algunos:

| Comando | Para qué |
|---|---|
| `hostname secretaria` | Cambiar el nombre del equipo |
| `arp`, `nmap` | Ver los equipos de la red |
| `ping secretaria` | Comprobar que responde |
| `ssh secretaria` | Manejar ese ordenador hasta escribir `exit` |
| `ssh secretaria date` | Ejecutar allí un solo comando |
| `scp apuntes secretaria:apuntes` | Copiar un archivo a otro equipo |
| `curl http://secretaria/` | Ver su página como texto |
| `send secretaria 7 hola` | Enviar un mensaje a su puerto 7 (`all` para todos) |
| `recv 7` | Esperar un mensaje en el puerto 7 (`-s` dice quién lo envía) |

### Mensajes y correo

Con el programa **Mensajes** escribes a quien esté en un ordenador de tu red, o a todos si dejas *Para* vacío. A quien no esté puedes dejarle un **correo**: lo verá la próxima vez que use un ordenador de la red. Para tener buzón basta con haber usado uno alguna vez. En la terminal son `who`, `write`, `wall` y `mail`.

Cada buzón guarda 32 correos y está en el servidor que manda: si lo rompes, se pierden. **Servidor** enseña quién tiene cuenta, dónde está y cuánto queda libre en la red.

### Quién puede entrar

Solo quien colocó el ordenador puede entrar con `ssh` o `scp`. Para dejar entrar a alguien: `sshd allow nombre` (y `sshd deny nombre` para quitarlo). `sshd off` no deja entrar a nadie desde fuera. Quien no es el dueño solo puede escribir en `/home/user` y `/tmp`. Cualquiera que tenga el ordenador delante puede usarlo y leer sus archivos.

### Tu propia página web

Lo que escribas en `/var/www/index.html` lo ven los demás en su Navegador, en `http://nombre-de-tu-equipo/`.

```text
# Título
## Subtítulo
- Un elemento de lista
Un párrafo con un [enlace a otro equipo](secretaria/) y a [otra página tuya](/horarios).
```
