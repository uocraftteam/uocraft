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

Los ordenadores no guardan nada: los archivos viven en el servidor, y quienes usan el mismo servidor ven lo mismo. Tienes una cuenta automática, sin contraseña, y tu carpeta `/home/<usuario>`.

Quien coloca el servidor por primera vez lo administra: puede usar `sudo` y empieza en el grupo `profesores`. El resto empieza en `alumnos`. El administrador cambia los grupos con `sudo usermod -aG profesores ana` (añadir) y `-rG` (quitar).

- **Terminal:** `help` enseña los comandos y `man <orden>` explica cada una. `Tab` completa, las flechas repiten y puedes encadenar con `|`, `;`, `&&` y `||`. Se copia y pega con `Ctrl+Shift+C` y `Ctrl+Shift+V`.
- **Archivos:** renombra, copia, mueve y borra (pide confirmación).
- **Editor:** selección, copiar, pegar, deshacer (`Ctrl+Z`) y guardar (`Ctrl+S`). Avisa antes de perder cambios y si otra persona cambia el archivo. `/srv/compartido` es de todos.
- **Mensajes:** escribe a quien esté conectado (`write`, `wall`) o déjale correo (`mail`).
- **Entregas:** las tareas de clase (ver abajo).
- **Servidor:** quién está conectado y cuánto espacio queda.

Las ventanas se mueven, se agrandan arrastrando los lados de abajo o la esquina, se minimizan y se maximizan (también con doble clic en el título). Si apagas el ordenador y lo vuelves a encender, siguen como las dejaste mientras no salgas del mundo.

### Entregas

1. Un profesor pulsa **Nueva tarea** y escribe título, enunciado y, si quiere, el último día (un número de día del mundo).
2. Cada alumno abre la tarea, escribe el nombre de su archivo y pulsa **Entregar**. Se guarda una copia; puede volver a entregar hasta que pase el plazo o le pongan nota.
3. El profesor elige a un alumno, **abre** su entrega y la califica de 0 a 10, con un comentario.
4. El alumno ve su nota y recibe un aviso y un correo.

Cada alumno solo ve lo suyo, y nadie cambia las notas a mano, ni con `sudo`. Desde la terminal:

```
task add -d 9 "Practica 1" "Entrega un script"
submit 1 practica.sh
grade 1 ana 8,5 Muy bien
tasks 1
```

### Si rompes el servidor

El objeto recuerda su disco: al colocarlo de nuevo vuelve todo, y sigue administrándolo la misma persona. Si el objeto se destruye o desaparece, los archivos no se pueden recuperar.

Caben 64 000 caracteres en archivos (8192 por archivo) y 20 tareas. En cada mundo puede haber 256 servidores con disco.
