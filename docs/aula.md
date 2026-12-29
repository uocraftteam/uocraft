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

Tiene un escritorio con ventanas: **Terminal**, **Archivos**, **Editor**, **Navegador**, **Red** y **Chat**. Las ventanas se mueven por la barra de título, se estiran por los bordes, se minimizan a la barra de abajo y se maximizan (también con doble clic en el título). Escape cierra el ordenador; al volver, las ventanas siguen donde estaban. Cada ordenador tiene su propio disco y su propio nombre, que se guardan con el mundo.

Romper un ordenador o un servidor no pierde nada: el objeto lo recuerda, también en creativo. Un ordenador colocado con comandos queda para el primero que lo use.

- **Terminal:** Tab completa nombres, flecha arriba repite órdenes, Ctrl+C cancela, Ctrl+L limpia. Se selecciona con el ratón; Ctrl+Mayús+C copia y Ctrl+Mayús+V pega.
- **Editor:** Ctrl+C, X, V y A, Ctrl+Z para deshacer, Ctrl+Y para rehacer y Ctrl+S para guardar. Avisa antes de cerrar sin guardar.
- **Archivos:** renombrar, copiar, cortar, pegar y borrar (pide confirmación).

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

En la terminal, `help` muestra los comandos y `man comando` explica cada uno. Hay los de siempre (`ls`, `grep`, `find`, `sort`, `uniq`, `cut`, `tr`...), que se encadenan con `|`, `;`, `&&` y `||`. Algunos de red:

| Comando | Para qué |
|---|---|
| `hostname secretaria` | Cambiar el nombre del equipo (no puede repetirse) |
| `arp`, `nmap` | Ver los equipos de la red |
| `ping secretaria` | Comprobar que responde |
| `traceroute secretaria` | Contar los cables que hay hasta él |
| `ssh secretaria` | Manejar ese ordenador hasta escribir `exit` |
| `scp apuntes secretaria:apuntes` | Copiar un archivo a otro equipo |
| `curl http://secretaria/` | Ver su página como texto |
| `msg secretaria hola` | Mandarle un mensaje (`msg all ...` a todos) |
| `mesg n` | No recibir mensajes |

Cuando algo viaja por la red, los cables del camino sueltan chispas un momento. La ventana **Red** dibuja el servidor y los equipos; con doble clic se ve su web o se entra en él.

### Chat

La ventana **Chat** manda mensajes a un equipo o a todos. Si llega uno con la ventana cerrada, sale un aviso en el escritorio. Cada ordenador guarda sus últimos 30 mensajes. Solo llegan por la red: a un equipo sin cable o sin cargar no le llega nada.

### Quién puede entrar

Solo quien colocó el ordenador puede entrar con `ssh` o `scp`. Para dejar entrar a alguien: `sshd allow nombre` (y `sshd deny nombre` para quitarlo). `sshd off` no deja entrar a nadie desde fuera. Quien no es el dueño solo puede escribir en `/home/user` y `/tmp`. Cualquiera que tenga el ordenador delante puede usarlo y leer sus archivos.

### Tu propia página web

Lo que escribas en `/var/www/index.html` lo ven los demás en su Navegador, en `http://nombre-de-tu-equipo/`. El botón **Editar mi web** abre ese archivo.

La portada del Navegador, `http://gateway/`, lista todos los equipos con web publicada, con su título. La estrella guarda la página en los marcadores de tu ordenador.

1. Pulsa **Editar mi web**, escribe `# Apuntes de Ana` y guarda.
2. En otro ordenador de la red, abre el Navegador: ahí está tu web.

```text
# Título
## Subtítulo
- Un elemento de lista
Un párrafo con un [enlace a otro equipo](secretaria/) y a [otra página tuya](/horarios).
```
